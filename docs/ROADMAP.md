# Feuille de route de Tuttiplan

> **Statut : validé le 09/12/2026.** Le projet n'a pas d'échéance. Chaque jalon est **livrable
> et testable seul**. Avant chaque jalon, le plan détaillé est présenté et validé. Après chaque
> jalon, un bilan dit ce qui a été fait, comment le tester et ce qui reste.

## Vue d'ensemble

| Jalon | Contenu | Version |
|---|---|---|
| 0 | Fondations : dépôt, CI, environnement de développement | — |
| 1 | Cœur métier : modèle, récurrences, fuseaux, conflits | — |
| 2 | App Android : agenda local hors ligne | — |
| 3 | Comptes, serveur, synchro app ↔ web, PWA | — |
| 4 | Infrastructure de test (staging) sur le lab | — |
| 5 | Google Agenda et ICS | **v0.1 = MVP** |
| 6 | Plannings partagés | v0.2 |
| 7 | Détection intelligente | v0.3 |
| 8 | Conseils personnalisés | v0.4 |
| 9 | Ouverture publique | **v1.0** |
| 10 | Adresse de transfert des mails | v1.1 |

Chaque fonctionnalité est développée sur une branche `feat/…` ou `fix/…`, puis fusionnée dans
`main` par pull request, une fois la CI au vert.

---

## Jalon 0 : Fondations

**Objectif :** un projet vide mais qui compile, se teste et se vérifie tout seul.

- Squelette des modules `core`, `android` (variantes `foss` et `play`), `server` et `web`.
- `dev/docker-compose.yml` : PostgreSQL, Zitadel, ntfy et Mailpit (un faux serveur mail qui capture les mails pour les lire).
- **CI GitHub Actions** à chaque push :
  - compilation Android (les deux variantes), du serveur et du web ;
  - tests ;
  - analyse du style ;
  - **scan de secrets (gitleaks)**.
- Fichiers `CONTRIBUTING.md` (branches, Conventional Commits) et modèles d'issues.

**Comment tester :**
- la CI est verte sur une pull request ;
- `docker compose up` lance l'environnement de développement ;
- l'app « Bonjour » s'ouvre sur l'émulateur et le web sur `localhost`.

## Jalon 1 : Cœur métier (`core`)

**Objectif :** toute la logique de dates, sans interface, prouvée par des tests.

- Modèle de données (ARCHITECTURE §5).
- Récurrences RRULE : expansion sur une période, exceptions, dates exclues et ajoutées.
- Fuseaux horaires et changements d'heure.
- Détection des chevauchements entre événements.
- Lecture et écriture ICS.

**Comment tester :** `./gradlew :core:test`. Les tests couvrent notamment :
- « tous les mardis à 19 h » qui reste à 19 h après le passage à l'heure d'été ;
- « 1er lundi du mois » ;
- le 29 février ;
- une série sans fin ;
- une occurrence modifiée ou supprimée ;
- un aller-retour ICS sans perte (le fichier relu redonne exactement les mêmes événements).

## Jalon 2 : App Android, agenda local

**Objectif :** un agenda utilisable au quotidien, sans compte ni réseau.

- Vues jour, semaine, mois et liste. Création, modification et suppression d'événements, y compris récurrents (« cette occurrence / toutes les suivantes / toute la série »).
- Plusieurs agendas locaux, avec couleur et catégorie.
- Thème : celui du téléphone par défaut, modifiable. Couleurs dynamiques sur Android 12 et plus.
- Français et anglais, accessibilité (TalkBack, texte agrandi).
- Rappels par notification.

**Comment tester :**
- installer l'APK de la CI ([pas à pas](INSTALLER-ANDROID.md)) ;
- créer une répétition « tous les mardis » ;
- passer en mode avion : tout fonctionne ;
- passer le téléphone en anglais : l'app suit ;
- activer TalkBack : chaque élément est annoncé.

## Jalon 3 : Comptes, serveur et synchro

**Objectif :** le même agenda perso sur le téléphone et sur le web.

- Connexion avec Zitadel :
  - email et mot de passe ;
  - Google, Microsoft ;
  - passkeys ;
  - double authentification ;
  - âge minimum de 15 ans à l'inscription.
- API du serveur et stockage de l'agenda perso Tuttiplan.
- Synchro de l'app hors ligne, avec gestion des conflits (ARCHITECTURE §6.1).
- PWA web : vues jour, semaine et mois, création et modification, installable sous Windows.
- Paramètres du compte : **export complet** (ICS + JSON) et **suppression du compte**.

**Comment tester :**
- créer un événement hors ligne sur le téléphone, rallumer le réseau : il apparaît sur le web ;
- modifier le même événement des deux côtés : la fusion fonctionne, et l'avertissement apparaît si un champ important a été écrasé ;
- supprimer le compte : toutes ses données disparaissent du serveur.

## Jalon 4 : Infrastructure de test (staging)

**Objectif :** le serveur tourne sur le lab, reconstructible de zéro par des commandes. Détails dans [INFRA.md](INFRA.md).

- **Terraform** : les VM `srv-ha-*` sur Proxmox, avec un jeton aux droits minimaux. **Chaque `plan` est montré et validé avant tout `apply`.**
- **Réseau** :
  - VLAN isolés ;
  - pfSense en entrée et VyOS derrière ;
  - une DMZ avec le reverse proxy Caddy et des certificats HTTPS.
- **Ansible** :
  - mises à jour ;
  - utilisateur de déploiement ;
  - SSH par clé uniquement ;
  - pare-feu local ;
  - Docker ;
  - Zabbix ;
  - sauvegardes.
- **Déploiement tiré** : chaque fusion dans `main` publie une image, que `srv-ha-staging` installe seul, avec un retour arrière automatique si le healthcheck échoue.
- **Sauvegardes** :
  - export de la base chaque nuit ;
  - sauvegarde Proxmox chaque semaine ;
  - **test de restauration automatique chaque semaine par n8n** ;
  - archive mensuelle.
- Les VM de test Linux (émulateur Android) et Windows 11.

**Comment tester :**
- `make infra-up` puis `make deploy` : l'app répond sur `https://staging.tuttiplan.mit3l.com` ;
- fusionner une PR : la nouvelle version est en ligne en quelques minutes ;
- couper la base : Zabbix alerte ;
- le test de restauration du dimanche envoie un rapport sur Discord.

## Jalon 5 : Google Agenda et ICS → **v0.1 (MVP)**

**Objectif :** tous ses agendas au même endroit.

- **Android** : lecture et écriture des agendas du téléphone (Google et autres comptes), par l'agenda système d'Android (ARCHITECTURE §4).
- **Web** : connexion Google dans le navigateur, affichage et modification.
- Import et export ICS.
- Chaque source demande l'accord explicite de l'utilisateur, qui peut le retirer à tout moment.

**Comment tester :**
- un événement créé dans Google Agenda apparaît dans Tuttiplan, et inversement ;
- importer un fichier `.ics` de billetterie ;
- retirer l'accès Google : les événements Google disparaissent de l'app.

## Jalon 6 : Plannings partagés → v0.2

**Objectif :** le planning de ton groupe de musique.

- Créer un planning partagé et inviter des membres par mail. Rôles propriétaire, éditeur, membre et invité.
- Notifications **push et mail**, seulement si la date, l'heure, le lieu ou le statut changent.
- Confirmation **présent / absent / peut-être**, avec commentaire, depuis l'app ou depuis un **lien web sans compte**.
- Date limite de réponse. Relances paramétrables (J-7 et J-1 par défaut).
- Lien d'abonnement iCal révocable (pour l'iPhone, Outlook…).
- Suppression d'un compte propriétaire : avertissement, puis mail aux membres avec un export ICS joint.

**Comment tester :**
- créer un concert ;
- l'invité sans compte répond depuis son mail ;
- changer l'heure : tout le monde est prévenu ;
- changer seulement la description : personne n'est dérangé ;
- vérifier dans Mailpit (dev) ou Brevo (staging) les mails de relance.

## Jalon 7 : Détection intelligente → v0.3

**Objectif :** « Ajouter au planning » en un geste.

- Lecture des notifications des **apps cochées** (avec l'accès explicite d'Android).
- « Partager vers Tuttiplan » depuis n'importe quelle app.
- Presse-papiers lu à l'ouverture de l'app.
- Détecteur par règles en français et en anglais : dates relatives, heures, lieux, mots-clés.
- Suggestion : notification, fiche pré-remplie, « Ne plus me proposer ça pour cette app ». Les suggestions sont oubliées après 7 jours.

**Comment tester :**
- un **jeu de plus de 100 messages réels anonymisés**, en tests automatiques, avec un taux de détection mesuré ;
- en vrai : recevoir un SMS « Répèt samedi 14h au local », appuyer sur la suggestion, valider.

## Jalon 8 : Conseils personnalisés → v0.4

- Semaine surchargée, récupération sportive, trajets serrés, créneaux libres, conflits (ARCHITECTURE §8).
- Seuils réglables, et chaque type de conseil peut être désactivé.

**Comment tester :** des tests de `core` sur des semaines types, puis une vraie semaine chargée qui produit les bons conseils.

## Jalon 9 : Ouverture publique → **v1.0**

- **Production publique** : sur un petit serveur loué, ou sur le DL380 si l'école accepte l'exposition. Mêmes Terraform et Ansible que le staging.
- Domaine définitif, politique de confidentialité en ligne, mentions légales.
- **Vérification de l'app par Google** : nécessaire au-delà de 100 utilisateurs Google.
- Publication sur **F-Droid** et **GitHub Releases** (variante `foss`), puis sur le **Play Store** (variante `play`, avec la déclaration d'accès aux notifications).
- Rapports de plantage désactivés par défaut (GlitchTip). Page de dons (GitHub Sponsors ou Ko-fi).

## Jalon 10 : Adresse de transfert des mails → v1.1

Elle demande la v1.0, car le serveur doit recevoir des mails depuis Internet.

- Une adresse personnelle de transfert par utilisateur.
- Le mail est analysé par le détecteur de `core`, la suggestion est envoyée à l'app, puis **le mail est supprimé**.

## Plus tard

Sans ordre fixé :
- Outlook / Microsoft 365 et CalDAV en direct ;
- chiffrement de bout en bout de l'agenda perso, en option ;
- iOS ;
- détection par IA, en option et désactivée par défaut ;
- widgets Android ;
- d'autres langues (via Weblate).
