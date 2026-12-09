# Infrastructure de test (staging)

> **Statut : proposition à valider.** Rien n'est créé sur Proxmox avant la validation de ce
> document et, ensuite, de **chaque `terraform plan`**. Aucun `destroy` sans confirmation explicite.
>
> Les adresses du réseau de l'hébergeur (IP d'entrée, passerelle, DNS, adresse de Proxmox) ne
> figurent pas ici. Elles sont notées `<IP_WAN>`, `<PASSERELLE>`, etc. et vivent uniquement dans
> des fichiers non versionnés (`terraform.tfvars`, Ansible Vault).

## 1. Principes

- **Tout est décrit en code** : Terraform crée les machines, Ansible les configure, et un `Makefile` enchaîne le tout. On peut **tout reconstruire de zéro** (§12).
- **Droits minimaux** : Terraform se connecte à Proxmox avec un **jeton d'API** limité au pool du projet, jamais avec un mot de passe.
- **Aucun secret dans Git** : voir §14.
- **Défense en profondeur** :
  - deux pare-feu de technologies différentes ;
  - une DMZ ;
  - des VLAN isolés ;
  - SSH par clé uniquement, via un bastion (une machine d'administration par laquelle passent toutes les connexions SSH) ;
  - un pare-feu local sur chaque VM.
- **Rien n'entre pour déployer** : le serveur va lui-même chercher les nouvelles versions (§9).

## 2. Schéma réseau

```
                Réseau de l'hébergeur (école)
                         │ <IP_WAN> : seule adresse utilisée sur ce réseau
                ┌────────┴─────────┐
                │  srv-ha-fw-ext   │  pfSense : NAT, VPN WireGuard d'administration,
                │  (pfSense)       │  filtrage d'entrée (443 vers le proxy, 51820 VPN)
                └────────┬─────────┘
   VLAN 110 DMZ  ────────┼──────────────────────── 172.20.10.0/24
                         │            ┌──────────────┐
                         │            │ srv-ha-proxy │ Caddy : HTTPS, seule machine
                         │            │  .10         │ joignable depuis l'extérieur
                         │            └──────────────┘
                ┌────────┴─────────┐
                │  srv-ha-fw-int   │  VyOS : filtrage entre zones
                │  (VyOS)  .2      │
                └─┬──────┬──────┬──┘
  VLAN 120 APP    │      │      │   172.20.20.0/24   srv-ha-staging .10
  VLAN 130 ADMIN ─┘      │      │   172.20.30.0/24   srv-ha-admin .10, srv-ha-zabbix .11
  VLAN 140 TEST  ────────┘      │   172.20.40.0/24   srv-ha-test-lin .10, srv-ha-test-win .11
  VLAN 150 RESTAURATION         │   172.20.50.0/24   aucune passerelle : tests de restauration
                                     (VPN d'administration : 172.20.99.0/24, sur pfSense)
```

- Les VLAN passent par `vmbr3`, un switch virtuel **sans carte réseau physique**. Ils n'existent qu'à l'intérieur du serveur Proxmox, qui n'a lui-même **aucune adresse** dessus.
- Dans chaque VLAN, la passerelle est VyOS (`.1`). Dans la DMZ : pfSense est en `.1` et VyOS en `.2`. VyOS envoie le trafic sortant vers pfSense, qui fait le NAT.

## 3. Machines

Pool Proxmox `TUTTIPLAN`, étiquette `agenda`, stockage `DS-PVE-VM01-SSD`.

| VMID | Nom | Système | Rôle | Réseau | vCPU / RAM / disque |
|---|---|---|---|---|---|
| 300 | srv-ha-fw-ext | pfSense CE | Pare-feu d'entrée, NAT, VPN | WAN + DMZ | 2 / 4 Go / 32 Go |
| 301 | srv-ha-fw-int | VyOS Stream | Pare-feu interne, routage entre VLAN | DMZ + APP + ADMIN + TEST | 2 / 4 Go / 32 Go |
| 302 | srv-ha-proxy | Debian 13 | Caddy (reverse proxy HTTPS) | DMZ | 2 / 2 Go / 20 Go |
| 303 | srv-ha-admin | Debian 13 | Bastion SSH, Terraform, Ansible, exports de la base | ADMIN | 2 / 4 Go / 40 Go |
| 304 | srv-ha-staging | Debian 13 | Docker : API, PostgreSQL, Zitadel, ntfy, GlitchTip, web | APP | 4 / 16 Go / 100 Go |
| 305 | srv-ha-zabbix | Debian 13 | Supervision Zabbix | ADMIN | 2 / 4 Go / 50 Go |
| 306 | srv-ha-test-lin | Debian 13 + bureau | Navigateurs, émulateur Android | TEST | 4 / 16 Go / 80 Go |
| 307 | srv-ha-test-win | Windows 11 (évaluation) | Test de la PWA sous Edge et Chrome | TEST | 4 / 8 Go / 80 Go |
| 319 | (temporaire) | — | Copie restaurée pendant le test hebdomadaire | RESTAURATION | — |

Les ressources sont augmentables à tout moment, en modifiant les variables Terraform.

## 4. Matrice des flux

Tout ce qui n'est pas listé est **refusé**.

| Source | Destination | Port | Pourquoi |
|---|---|---|---|
| Réseau de l'hébergeur | pfSense `<IP_WAN>` | 443/tcp | Accès au site (NAT vers le proxy) |
| Réseau de l'hébergeur | pfSense `<IP_WAN>` | 51820/udp | VPN WireGuard d'administration |
| Proxy (DMZ) | staging (APP) | 8080, 8081, 8082/tcp | API, Zitadel, ntfy |
| VPN d'administration | admin (ADMIN) | 22/tcp | SSH vers le bastion |
| admin (ADMIN) | toutes les VM | 22/tcp | Ansible, SSH |
| admin (ADMIN) | Proxmox | 8006/tcp | Terraform |
| admin (ADMIN) | staging (APP) | 22/tcp | Récupération des exports de la base |
| zabbix (ADMIN) | toutes les VM | 10050/tcp | Agent Zabbix |
| zabbix (ADMIN) | VyOS, pfSense | 161/udp | SNMP |
| VLAN TEST | pfSense `<IP_WAN>` | 443/tcp | Tester l'app « comme un vrai utilisateur », via l'entrée publique |
| staging, admin, proxy | Internet | 443/tcp | Images Docker (ghcr.io), mises à jour, certificats, Brevo (587/tcp) |
| Toutes les VM | Résolveur DNS | 53 | Résolution de noms |
| n8n (réseau de l'hébergeur) | Proxmox | 8006/tcp | Test de restauration (§11) |

## 5. Accès administrateur

| Situation | Chemin |
|---|---|
| Sur place | PC → VPN WireGuard (pfSense) → `srv-ha-admin` en SSH → autres VM |
| À distance | Console web de Proxmox via le portail de l'hébergeur (accès de secours). Le VPN n'est pas joignable depuis Internet tant que l'hébergeur n'a pas ouvert d'accès |

- **SSH par clé uniquement** : mot de passe refusé, `root` interdit en SSH.
- Le mot de passe du compte d'administration sert à la console et à `sudo`.

## 6. Prérequis Proxmox (faits une seule fois par l'administrateur)

Ces étapes demandent des droits que le jeton Terraform **n'a volontairement pas**. Elles se font une fois, à la main, avec les commandes fournies au jalon 4.

1. **Pool** `TUTTIPLAN`.
2. **VLAN** : des VNet `dmz` (110), `app` (120), `admin` (130), `test` (140) et `restau` (150) dans la zone SDN de type VLAN `INTERNE`, qui repose sur `vmbr3`.
3. **Templates** :
   - un template cloud-init Debian 13 avec l'agent QEMU déjà installé ;
   - les ISO de pfSense CE, de VyOS Stream et de Windows 11 (évaluation), dans le stockage ISO.
4. **Utilisateur et rôle dédiés** :
   - utilisateur `terraform@pve`, sans mot de passe utilisable ;
   - jeton `terraform@pve!tuttiplan` **à privilèges séparés** : le jeton n'a que les droits qu'on lui donne explicitement ;
   - rôle `Tuttiplan-Terraform` :
     ```
     VM.Allocate VM.Clone VM.Audit VM.PowerMgmt VM.GuestAgent.Audit
     VM.Config.CDROM VM.Config.CPU VM.Config.Cloudinit VM.Config.Disk
     VM.Config.HWType VM.Config.Memory VM.Config.Network VM.Config.Options
     Datastore.AllocateSpace Datastore.Audit SDN.Use Pool.Audit
     ```
   - ce rôle est donné **uniquement** sur :
     - `/pool/TUTTIPLAN` ;
     - les deux stockages utilisés (VM et ISO) ;
     - la zone SDN `INTERNE` ;
     - en plus, `Sys.Audit` sur le nœud, en lecture seule, nécessaire au fournisseur Terraform.

   Le jeton ne peut donc ni toucher aux autres VM, ni modifier le réseau, ni gérer les utilisateurs. La liste exacte sera confirmée par un test au jalon 4 : on retirera tout droit inutile.
5. Un **second jeton**, `n8n@pve!sauvegardes`, pour le test de restauration (§11). Ses droits sont limités au pool et au stockage de sauvegarde.

## 7. Terraform

```
infra/terraform/
├── modules/
│   ├── vm-cloudinit/     VM Debian depuis le template (CPU, RAM, disque, VLAN, IP, clé SSH)
│   └── vm-iso/           VM installée depuis une ISO (pfSense, VyOS, Windows)
├── envs/
│   └── staging/          main.tf, variables.tf, terraform.tfvars.example
└── README.md
```

- **Fournisseur** : `bpg/proxmox`. Le jeton est lu dans la variable d'environnement `PROXMOX_VE_API_TOKEN`, jamais écrit dans un fichier versionné.
- **Pas d'accès SSH à Proxmox** : on n'utilise que les champs cloud-init de l'API (utilisateur, clé, IP, DNS). Les logiciels de base sont déjà dans le template.
- **Environnements** : `staging` pour l'instant. Un dossier `envs/<nom>` par environnement, mêmes modules, variables différentes.
- **State** (le fichier où Terraform note ce qu'il a créé) : il reste sur le disque de `srv-ha-admin`. Il n'est **jamais versionné**, mais il est sauvegardé avec la VM. Le tout premier lancement se fait depuis le PC de l'administrateur, sur place, puis le state est déplacé sur `srv-ha-admin` (§12).
- **Pare-feu** : Terraform crée leurs VM, mais l'installation de pfSense depuis l'ISO est **guidée et manuelle** (quelques écrans documentés). Pour VyOS, deux options seront comparées au jalon 4 :
  - construire une image compatible cloud-init avec l'outil officiel `vyos-build` ;
  - installer depuis l'ISO, puis configurer avec Ansible.

## 8. Ansible

```
infra/ansible/
├── inventaires/staging/      hôtes et variables (adresses en variables du coffre)
├── group_vars/all/vault.yml  coffre chiffré (Ansible Vault)
├── roles/
│   ├── base                  mises à jour automatiques de sécurité, heure, compte d'administration
│   ├── ssh                   clé uniquement, root interdit, algorithmes modernes
│   ├── parefeu-local         nftables : tout fermé sauf les flux du §4
│   ├── docker                Docker et Docker Compose (dépôt officiel)
│   ├── caddy                 reverse proxy + certificats Let's Encrypt (DNS Cloudflare)
│   ├── tuttiplan             docker compose de l'app + service de déploiement (§9)
│   ├── zabbix-serveur, zabbix-agent
│   ├── sauvegardes           exports PostgreSQL, rotation
│   ├── vyos, pfsense         configuration des pare-feu
│   └── poste-test            bureau, navigateurs, émulateur Android
└── site.yml
```

**Commandes** (`Makefile` à la racine de `infra/`) :

| Commande | Effet |
|---|---|
| `make infra-plan` | `terraform plan` : montre ce qui **serait** créé, modifié ou supprimé, sans rien toucher |
| `make infra-up` | `terraform apply` d'un plan **déjà relu et validé**, puis `ansible-playbook site.yml` |
| `make configure` | Ansible seul : reconfigure sans recréer |
| `make deploy` | Force le déploiement de la dernière image sur `staging` |
| `make backup-now` | Export immédiat de la base |
| `make infra-destroy` | `terraform destroy`, **avec une confirmation obligatoire** (taper le nom de l'environnement) |

## 9. Déploiement continu (« tiré »)

```
Fusion dans main ──► GitHub Actions (runners de GitHub) : tests, puis construction des images
                     ghcr.io/alpemaniania/tuttiplan-server et tuttiplan-web, avec l'étiquette « staging »
                                    │  (rien n'entre dans le lab)
srv-ha-staging : toutes les 2 min, le service « tuttiplan-maj » vérifie l'empreinte de l'image
                 « staging » ─► nouvelle version ? téléchargement ─► redémarrage
                 ─► vérification de /health pendant 2 min ─► en cas d'échec, retour à la version précédente
                 ─► alerte Zabbix
```

- **Pourquoi pas un runner GitHub auto-hébergé ?** Sur un dépôt public, une pull request venue d'un inconnu pourrait exécuter du code dans le lab. Ici, aucune connexion n'entre : le lab ne fait que sortir chercher des images publiques.
- **Attention aux migrations de la base** : revenir à l'image précédente ne défait pas une migration. Chaque migration doit donc rester **compatible avec la version précédente du code**. On ajoute d'abord, on ne supprime qu'à la version suivante.
- **Risque à tester en premier** : le pare-feu de l'hébergeur inspecte certaines connexions HTTPS. Il faut vérifier dès le jalon 4 que `ghcr.io` reste joignable.

## 10. Nom de domaine et HTTPS

Adresses : `staging.tuttiplan.mit3l.com` (app et API), `auth.tuttiplan.mit3l.com` (Zitadel) et `push.tuttiplan.mit3l.com` (ntfy).

Le serveur n'est pas joignable depuis Internet. Let's Encrypt ne peut donc pas vérifier le domaine en visitant le site. Il le vérifie par le **DNS** : Caddy crée un enregistrement temporaire chez Cloudflare.

**Pas à pas Cloudflare** (une seule fois) :

1. **Enregistrement DNS** :
   1. Va sur `dash.cloudflare.com`, ouvre la zone `mit3l.com`, puis **DNS → Records → Add record**.
   2. Remplis : Type `A`, Name `*.tuttiplan`, IPv4 `<IP_WAN>`.
   3. Mets **Proxy status** sur **DNS only** (nuage gris) : Cloudflare ne peut pas joindre une adresse privée.
   4. Enregistre.
2. **Jeton d'API** pour Caddy :
   1. Va dans **My Profile → API Tokens → Create Token**, et choisis le modèle **Edit zone DNS**.
   2. Dans **Zone Resources**, mets `Include – Specific zone – mit3l.com`.
   3. Crée le jeton. Il n'est **affiché qu'une fois** : copie-le directement dans le coffre Ansible (`vault_cloudflare_api_token`), jamais ailleurs.
3. Caddy est construit avec le module `caddy-dns/cloudflare`. Il obtient et renouvelle seul les certificats.

## 11. Sauvegardes et test de restauration

Toutes les sauvegardes restent sur le serveur Proxmox, dans le stockage `DS-PVE-BACKUP01`.

| Quand | Quoi | Conservation |
|---|---|---|
| Chaque nuit, 2 h | `pg_dumpall` sur staging (app + Zitadel), récupéré par `srv-ha-admin` en lecture seule | 7 jours |
| Chaque dimanche, 3 h | Sauvegarde Proxmox de **toutes les VM du pool** (snapshot, compression zstd) | Voir la règle ci-dessous |
| Chaque dimanche, 6 h | **Test de restauration par n8n** | — |
| 1er dimanche du mois | La même sauvegarde est gardée comme **archive mensuelle**, avec les configurations exportées de pfSense, de VyOS et de Caddy | 2 mois |

**Règle de conservation Proxmox** : `keep-weekly=4, keep-monthly=2`.
- Proxmox garde la dernière sauvegarde de chacune des 4 dernières semaines, et la dernière de chacun des 2 derniers mois.
- Tout le reste est supprimé automatiquement, donc rien n'a plus d'environ **2 mois**.

**Test de restauration automatique (n8n, chaque dimanche) :**
1. Restaure la dernière sauvegarde de `srv-ha-staging` en VM 319.
2. Branche sa carte réseau sur le VLAN `RESTAURATION`, sans passerelle ni accès à l'extérieur.
3. La démarre, puis, via l'agent QEMU :
   - vérifie que `/health` répond ;
   - vérifie que PostgreSQL contient des données récentes.
4. Supprime la VM 319.
5. Envoie le compte rendu (réussite ou échec, durée) sur Discord.

Le workflow réutilise les briques du TP n8n (`pve-wait-task`, `notify`).

## 12. Reconstruire tout de zéro

1. **Prérequis Proxmox** (§6) : pool, VNet, templates, utilisateurs, jetons.
2. **Sur le PC d'administration, sur place** :
   1. `git clone` du dépôt ;
   2. créer `infra/terraform/envs/staging/terraform.tfvars` à partir du `.example` ;
   3. exporter `PROXMOX_VE_API_TOKEN` ;
   4. lancer `make infra-plan`, **relire le plan**, puis `make infra-up`.
3. **Installation guidée de pfSense** (et de VyOS selon l'option retenue), console Proxmox.
4. `make configure` : Ansible configure les pare-feu, le proxy, Zabbix et staging.
5. **DNS Cloudflare** (§10), si ce n'est pas déjà fait.
6. **Déplacer le state Terraform** sur `srv-ha-admin`. Désormais, Terraform et Ansible se lancent depuis cette machine.
7. **Restaurer les données**, si on reconstruit après une perte (§13).
8. **Vérifier** :
   - `https://staging.tuttiplan.mit3l.com/health` répond ;
   - Zabbix est vert ;
   - le prochain test de restauration réussit.

## 13. Restaurer

| Cas | Procédure |
|---|---|
| **Une VM est cassée** | Proxmox → VM → Backup → choisir la sauvegarde → **Restore**, au même VMID. Ou `qmrestore`. Puis `make configure` pour réappliquer la configuration actuelle |
| **La base est corrompue, la VM va bien** | Arrêter l'API, recharger le dernier `pg_dumpall` (`psql -f`), redémarrer l'API, puis vérifier `/health` |
| **Tout est perdu, Proxmox compris** | Réinstaller Proxmox, recréer le stockage de sauvegarde, refaire le §12, puis restaurer les VM depuis `DS-PVE-BACKUP01` |

**Limite assumée** : il n'y a pas de copie hors du serveur. Si le serveur ou ses disques de sauvegarde sont perdus, les données du staging le sont aussi. C'est acceptable pour un environnement de test, mais ce ne le sera pas pour la production publique (jalon 9).

## 14. Secrets

| Secret | Où il vit |
|---|---|
| Jetons Proxmox (`terraform`, `n8n`) | Variable d'environnement sur la machine qui lance Terraform. Credential chiffré dans n8n |
| Comptes et mots de passe des VM, pare-feu, Zabbix | Ansible Vault (`group_vars/all/vault.yml`, chiffré). Le mot de passe du coffre est hors du dépôt |
| Jeton API Cloudflare | Ansible Vault |
| Identifiants SMTP, clé maîtresse Zitadel, mot de passe PostgreSQL | Ansible Vault, puis fichier `.env` sur staging (permissions 600) |
| Clés SSH privées | PC d'administration et `srv-ha-admin` uniquement |
| Variables Terraform (IP, passerelle…) | `terraform.tfvars`, non versionné. Un `terraform.tfvars.example` est fourni |
| CI GitHub | `GITHUB_TOKEN`, fourni automatiquement pour publier les images. Plus tard, la clé de signature Android dans les **GitHub Secrets** |

Le `.gitignore` bloque `.env`, `*.tfvars`, `*.tfstate*`, `.terraform/` et les clés privées. La CI lance **gitleaks** à chaque push pour bloquer tout secret oublié.

## 15. Points ouverts (tranchés au jalon 4)

- VyOS : image cloud-init construite par nous, ou installation depuis l'ISO puis Ansible (§7).
- Vérifier que `ghcr.io` et Let's Encrypt traversent le pare-feu de l'hébergeur (§9).
- Signaler l'adresse `<IP_WAN>` au service informatique de l'hébergeur pour éviter un conflit d'adresse.
