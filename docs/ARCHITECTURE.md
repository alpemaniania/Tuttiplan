# Architecture de Tuttiplan

> **Statut : validé le 09/12/2026.** Les décisions ouvertes sont tranchées au §11.

## 1. Vue d'ensemble

```
          Téléphone Android                         Navigateur (PC, Windows…)
 ┌─────────────────────────────────┐        ┌──────────────────────────────┐
 │ App Tuttiplan (Kotlin, Compose) │        │ PWA Tuttiplan (TypeScript)   │
 │  - base locale (hors ligne)     │        │  - cache de lecture          │
 │  - détection sur l'appareil     │        │                              │
 │  - conseils                     │        │                              │
 └──────┬───────────────┬──────────┘        └───────┬──────────────┬───────┘
        │ agenda système │ HTTPS (jeton OIDC)        │ HTTPS        │ API Google
        │ (Google…)      │                           │              │ (dans le navigateur)
        ▼               ▼                           ▼              ▼
  Comptes du      ┌───────────────────────────────────────┐    Google Agenda
  téléphone       │ Serveur Tuttiplan (Kotlin, Ktor)      │
                  │  API REST · synchro · partage ·       │
                  │  relances · export ICS                │
                  └───┬───────────┬────────────┬──────────┘
                      │           │            │
                PostgreSQL     Zitadel     ntfy / Firebase · mail (SMTP)
               (données)    (comptes)     (notifications)
```

**Rôle de chaque brique :**

| Brique | Rôle |
|---|---|
| **App Android** | Application principale. Fonctionne hors ligne, détecte les événements et calcule les conseils sur l'appareil |
| **PWA web** | Même agenda dans un navigateur, installable comme une app sous Windows |
| **Serveur Tuttiplan** | Stocke l'agenda perso Tuttiplan et les plannings partagés, synchronise les appareils, envoie les notifications et les relances |
| **PostgreSQL** | Base de données du serveur |
| **Zitadel** | Gère les comptes : mot de passe, Google, Microsoft, passkeys, double authentification. Le serveur Tuttiplan ne voit jamais un mot de passe |
| **ntfy / Firebase** | Notifications push vers les téléphones. ntfy pour la version libre, Firebase pour la version Play Store |
| **SMTP (Brevo)** | Mails : invitations, changements d'événements, relances |

**Principe de stockage (option « C ») :**
- les agendas Google restent chez Google, et le serveur ne les voit jamais ;
- l'**agenda perso Tuttiplan** et les **plannings partagés** vivent sur le serveur.

Chaque agenda a un **fournisseur** (voir §4). Passer plus tard à une synchro côté serveur (option « B ») reviendrait à ajouter un fournisseur, sans changer le reste.

## 2. Organisation du dépôt

```
tuttiplan/
├── core/        Bibliothèque Kotlin commune : modèle, récurrences, fuseaux, conflits,
│                détection (règles), conseils. Utilisée par l'app ET par le serveur.
├── android/     Application Android (Jetpack Compose). Variantes : foss et play.
├── server/      API Ktor + PostgreSQL.
├── web/         PWA TypeScript.
├── infra/       terraform/, ansible/, Makefile (voir INFRA.md).
├── dev/         docker compose de développement (PostgreSQL, Zitadel, ntfy, Mailpit).
└── docs/
```

**Pourquoi un module `core` commun ?**
- La logique sensible (récurrences, fuseaux horaires, détection, conseils) est écrite et **testée une seule fois**, puis utilisée par l'app et par le serveur.
- L'app Android et le serveur tournent tous les deux sur la JVM : un simple module Kotlin JVM suffit, sans Kotlin Multiplatform.
- Si iOS arrive un jour, on transformera `core` en module multiplateforme.

**La PWA web ne recalcule pas les récurrences.**
- Pour les agendas du serveur, le serveur renvoie les occurrences déjà calculées.
- Pour Google, l'API renvoie directement chaque occurrence.

Il n'existe donc qu'**une seule implémentation** des règles de récurrence : pas de risque que le web et l'app affichent des dates différentes.

## 3. Choix techniques

| Domaine | Choix | Raison |
|---|---|---|
| Langage app + serveur | Kotlin | Un seul langage pour l'app, le serveur et `core` |
| Interface Android | Jetpack Compose, Material 3 | Moderne et accessible. Suit le thème clair/sombre et les couleurs dynamiques du téléphone |
| Base locale Android | Room 3 (SQLite) | Standard Android, adapté au hors ligne. Schéma de chaque version committé dans `android/schemas/` |
| Navigation Android | Navigation 3 | La pile d'écrans est une simple liste, restaurée si Android arrête l'app |
| Dépendances Android | Conteneur « fait main » (`Conteneur`) | Pas de bibliothèque d'injection : tout est créé à un seul endroit, remplaçable dans les tests |
| Tests Android | Robolectric + tests d'écran Compose | Base et écrans testés sur l'ordinateur et dans la CI, sans émulateur |
| Tâches de fond Android | WorkManager | Synchro, même après un redémarrage |
| Rappels Android | AlarmManager (alarme exacte, permission `USE_EXACT_ALARM`) | Notification à la minute près, même téléphone en veille ; WorkManager ne garantit pas l'heure |
| Serveur | Ktor | Léger, en Kotlin |
| Accès base serveur | Exposed + Flyway | Requêtes en Kotlin + migrations versionnées |
| Base serveur | PostgreSQL | Fiable, bien outillé pour les sauvegardes |
| Récurrences, ICS | ical4j (derrière un adaptateur dans `core`) | Bibliothèque libre et éprouvée (norme RFC 5545), déjà utilisée sur Android par DAVx⁵ et ICSx⁵. Le reste du code ne dépend que du modèle de `core` : la bibliothèque reste remplaçable |
| Fuseaux horaires | java.time + base IANA | Gère les changements d'heure |
| Web | TypeScript + **SvelteKit** | Moins de code que React, plus simple à apprendre et à relire, très bonnes performances |
| Comptes | Zitadel (OIDC) | Toutes les méthodes de connexion sans les coder soi-même |
| Push | ntfy (libre) / Firebase (Play) | Choix fait selon la variante de l'app |
| Mail | SMTP (Brevo en production, Mailpit en dev) | Pas de serveur mail maison, qui finirait en spam |
| Déploiement | Image Docker publiée sur ghcr.io | Voir INFRA.md |

## 4. Fournisseurs d'agendas

Chaque agenda est lié à un **fournisseur**, qui sait lister, créer, modifier et synchroniser ses événements. Le reste de l'app ne sait pas d'où viennent les événements.

| Fournisseur | Où est la donnée | Qui synchronise | Jalon |
|---|---|---|---|
| `TUTTIPLAN` | Serveur Tuttiplan | App et web, via l'API | MVP |
| `ANDROID_SYSTEME` | Agendas du téléphone (Google, Samsung…) | Android lui-même | MVP |
| `GOOGLE_WEB` | Google Agenda | Le navigateur, via l'API Google | MVP |
| `ICS_IMPORT` | Copie dans un agenda Tuttiplan | Import ponctuel d'un fichier | MVP |
| `ICS_ABONNEMENT` | URL externe, en lecture seule | Le serveur, périodiquement | Plus tard |
| `OUTLOOK`, `CALDAV` | Microsoft 365, serveurs CalDAV | À définir | Plus tard |

### Comment accéder à Google sur Android ? (décidé : option a)

- **(a) Par l'agenda système d'Android** (recommandé). Le téléphone synchronise déjà Google Agenda tout seul. L'app lit et écrit dans cet agenda avec les permissions Android « Agenda ».
  - Fonctionne **hors ligne** et ne demande **aucune autorisation Google** ni vérification de l'app par Google côté Android.
  - Prend en charge **gratuitement** tous les comptes présents sur le téléphone : Samsung, Outlook via l'app Microsoft, CalDAV via DAVx⁵.
  - Limite : on dépend de la synchro d'Android, en général rapide.
- **(b) Par l'API Google Agenda**, directement depuis l'app. Plus de contrôle, mais il faut gérer l'autorisation Google, le hors ligne et la synchro soi-même, sans rien gagner pour les autres comptes.

Le web, lui, n'a pas le choix : il passe par l'API Google, dans le navigateur.

## 5. Modèle de données

Toutes les entités ont un identifiant **UUID** créé par l'appareil. Une création hors ligne a donc déjà son identifiant définitif, sans attendre le serveur.

### 5.1 Utilisateur et appareil

| Entité | Champs principaux | Stocké |
|---|---|---|
| **Utilisateur** | id, sujet Zitadel, nom affiché, email, langue, fuseau par défaut, âge ≥ 15 confirmé le, créé le | Serveur |
| **Appareil** | id, utilisateur, plateforme (android-foss, android-play, web), adresse push (sujet ntfy ou jeton Firebase), dernière activité | Serveur |
| **Préférences** | thème (système / clair / sombre), sources de détection activées, apps autorisées, seuils des conseils | Appareil (synchronisées plus tard) |

### 5.2 Calendrier et événement

| Entité | Champs principaux |
|---|---|
| **Calendrier** | id, propriétaire, fournisseur, id externe, nom, couleur, fuseau par défaut, type (`PERSO` ou `PARTAGE`), politique de relance, curseur de synchro |
| **Événement** | id, calendrier, uid iCal, titre, description, lieu, début, fin, journée entière, statut (`CONFIRMÉ`, `PROVISOIRE`, `ANNULÉ`), récurrence, catégorie (travail, musique, sport, perso…), rappels (jusqu'à 5, ex. 30 min avant), origine (manuelle, suggestion, import), version, supprimé (marqueur), modifié le, modifié par |

**Comment sont stockés le début et la fin :**
- on garde **l'heure locale + le fuseau IANA** (ex. `2027-03-12T20:30` + `Europe/Paris`), et pas seulement l'heure UTC ;
- c'est indispensable pour les récurrences : « tous les mardis à 19 h » doit rester à 19 h après le passage à l'heure d'été ;
- un instant UTC est calculé à côté, pour trier et chercher rapidement ;
- les événements « journée entière » n'ont qu'une date, sans heure ni fuseau.

**Rappels :**
- un rappel est un délai avant le début de chaque occurrence (bloc `VALARM` des fichiers ICS) ;
- proposé par défaut à la création : 30 min avant, ou 9 h la veille pour une journée entière ;
- sur Android, une seule alarme est programmée : celle du prochain rappel. Quand elle sonne, l'app affiche ce qui est échu et programme la suivante (au plus tard une semaine après, pour recalculer). Une série sans fin ne crée donc jamais des milliers d'alarmes ;
- l'alarme est reprogrammée après un redémarrage du téléphone, une mise à jour de l'app, un changement d'heure ou de fuseau, et à chaque événement modifié ;
- un rappel manqué (téléphone éteint) est affiché au redémarrage s'il date de moins de 24 h et que l'événement n'est pas fini ;
- l'autorisation d'afficher des notifications est demandée au premier événement enregistré avec un rappel, une seule fois ; ensuite, un bandeau dans l'agenda propose de l'activer.

### 5.3 Récurrence (norme RFC 5545)

| Champ | Exemple |
|---|---|
| `rrule` | `FREQ=WEEKLY;BYDAY=TU` (tous les mardis), `FREQ=MONTHLY;BYDAY=1MO` (1er lundi du mois) |
| `exdates` | Occurrences supprimées, ex. pas de répétition le mardi 24 décembre |
| `rdates` | Occurrences ajoutées hors de la règle |

- **Exception** : une occurrence modifiée (autre heure, autre lieu) est un événement à part, rattaché à la série et à la date d'origine de l'occurrence.
- **Expansion** : les occurrences sont calculées à la demande pour une période affichée, et jamais toutes stockées. Une série « sans fin » ne pose donc aucun problème.

**Modifier ou supprimer une occurrence** : l'app demande « cette occurrence / celle-ci et les suivantes / toute la série ».

| Choix | Ce qui est enregistré |
|---|---|
| Cette occurrence | Une exception (modification) ou une date exclue (suppression) |
| Celle-ci et les suivantes | La série est arrêtée juste avant (`UNTIL`) ; une nouvelle série (nouvel uid) reprend à cette date |
| Toute la série | La série elle-même ; ses exceptions suivent |

- L'occurrence affichée reçoit exactement ce qui a été saisi ; les autres ne reçoivent que les champs changés (une occurrence déplacée auparavant garde son horaire).
- Un changement d'horaire est reporté en heure locale sur toute la portée, avec les dates exclues et la fin de la règle.
- Si la règle de répétition change, les exceptions de la portée sont oubliées ; sans répétition, seule l'occurrence modifiée reste.

### 5.4 Partage

| Entité | Champs principaux |
|---|---|
| **Membre** | calendrier, utilisateur (ou email s'il n'a pas encore de compte), rôle, statut (`INVITÉ`, `ACTIF`), invité le |
| **Lien d'invité** | calendrier ou événement, empreinte du jeton (le jeton lui-même n'est jamais stocké), expiration, révoqué |
| **Lien d'abonnement iCal** | calendrier, empreinte du jeton secret, révoqué |

**Rôles :**

| Rôle | Voir | Répondre | Créer et modifier | Supprimer, inviter, gérer |
|---|---|---|---|---|
| Propriétaire | ✔ | ✔ | ✔ | ✔ |
| Éditeur | ✔ | ✔ | ✔ | ✘ |
| Membre | ✔ | ✔ | ✘ | ✘ |
| Invité (par lien, sans compte) | l'événement seulement | ✔ | ✘ | ✘ |

Les droits sont **toujours vérifiés par le serveur**. L'app se contente de masquer les boutons inutiles.

### 5.5 Présence et relances

| Entité | Champs principaux |
|---|---|
| **Réponse** | événement, date de l'occurrence (pour les séries), membre ou invité, réponse (`PRÉSENT`, `ABSENT`, `PEUT-ÊTRE`), commentaire, répondu le |
| **Politique de relance** | au niveau du calendrier, modifiable par événement : liste de délais (ex. J-7, J-1, ou aucun), date limite de réponse |
| **Notification sortante** | destinataire, canal (push, mail), type, contenu, statut, tentatives, envoyer après |

Les notifications passent par une **boîte d'envoi** dans la base, aussi appelée « outbox ». L'événement modifié et la notification sont enregistrés **dans la même transaction**. Un processus séparé envoie ensuite, et réessaie en cas d'échec. Rien n'est donc perdu si le service de mail est indisponible.

### 5.6 Suggestions et conseils (sur l'appareil uniquement)

| Entité | Champs | Stocké |
|---|---|---|
| **Suggestion** | id, source (app, partage, presse-papiers, mail transféré), champs extraits (titre, début, fin, lieu, catégorie), confiance, créée le, **expire le (7 jours max)**, état | Appareil seulement |
| **Règle d'exclusion** | app source, type de suggestion (« ne plus me proposer ça ») | Appareil seulement |
| **Conseil** | Calculé à la volée, jamais stocké | — |

## 6. Flux de synchronisation

### 6.1 App Android ↔ serveur (agenda perso et plannings partagés)

L'app est **« locale d'abord »**. Elle lit et écrit toujours dans sa base locale, puis synchronise en arrière-plan.

1. Chaque modification locale est enregistrée dans la base **et** dans une file « à envoyer ».
2. Au retour du réseau, WorkManager envoie la file au serveur avec la **version** connue de chaque élément.
3. Le serveur applique ce qui est cohérent, puis renvoie tout ce qui a changé depuis le dernier **curseur** de l'appareil.
4. En cas de **conflit** (même élément modifié sur deux appareils) :
   - les deux versions sont fusionnées **champ par champ** ;
   - si le même champ a changé des deux côtés, **la modification la plus récente gagne** ;
   - si un champ important (date, heure, lieu) a été écrasé, l'utilisateur en est **prévenu** et peut rétablir l'autre valeur.
5. Les suppressions sont des **marqueurs**, gardés 30 jours puis purgés, pour que les appareils hors ligne les reçoivent aussi.

### 6.2 Web ↔ serveur

Le web est en ligne : il lit et écrit directement dans l'API. Un cache garde la dernière vue pour un affichage instantané et pour consulter hors connexion, en lecture seule.

### 6.3 Google

- **Android** : par l'agenda système (§4). Aucun jeton Google n'est géré par Tuttiplan.
- **Web** : connexion Google **dans le navigateur**, avec la bibliothèque officielle Google Identity Services.
  - Permissions limitées : lister les agendas et lire/écrire les événements.
  - Le jeton dure une heure, reste dans le navigateur, et **n'est jamais envoyé au serveur Tuttiplan**.

### 6.4 ICS

| Action | Comment |
|---|---|
| Import | Le fichier est lu par le serveur (ical4j), ou par l'app hors ligne, puis copié dans un agenda Tuttiplan au choix |
| Export | Un agenda est téléchargé en `.ics` |
| Abonnement | Chaque planning partagé a une URL secrète et révocable (`webcal://…`). Google Agenda, Outlook ou l'iPhone s'y abonnent et se mettent à jour seuls |

### 6.5 Notifications d'un planning partagé

```
Modification (app ou web) ──► Serveur : le changement touche-t-il la date, l'heure,
                                         le lieu ou le statut ?
                                  │ non → rien n'est envoyé
                                  ▼ oui
                    Boîte d'envoi (même transaction)
                                  │
                    Processus d'envoi ─► push (ntfy / Firebase) aux membres qui ont l'app
                                       └► mail (SMTP) avec un lien « présent / absent »
```

**Relances** : une tâche planifiée tourne toutes les heures. Elle relance les membres sans réponse selon la politique de relance (J-7 et J-1 par défaut), sans jamais relancer deux fois pour le même délai.

## 7. Détection intelligente (jalon 7)

Tout se passe **sur le téléphone**. Le détecteur est écrit dans `core` et fonctionne **par règles**, sans IA ni service extérieur.

```
Sources (chacune activée séparément par l'utilisateur)
 - notifications des apps cochées (NotificationListenerService)
 - « Partager vers Tuttiplan » (texte, lien, mail)
 - presse-papiers, lu seulement quand l'app est ouverte
          │  texte en mémoire, jamais écrit sur le disque
          ▼
 Détecteur (core) : normalisation → dates et heures (FR, EN, formats relatifs
 « demain », « samedi prochain ») → lieu → mots-clés (concert, match, billet,
 rendez-vous…) → score de confiance
          │  texte oublié ; seuls les champs extraits restent
          ▼
 Suggestion (base locale, 7 jours max) → notification discrète « Ajouter au planning »
          → fiche pré-remplie → l'utilisateur valide, corrige ou ignore
```

- Le détecteur est une **interface**. Une autre méthode (une IA locale ou en ligne) pourra s'y brancher plus tard, toujours désactivée par défaut.
- **Adresse de transfert** (jalon 8) : un mail transféré à une adresse dédiée est analysé par le **même** détecteur côté serveur, puis supprimé. Cela demande que le serveur reçoive des mails d'Internet, donc une version publique (voir ROADMAP).

## 8. Conseils (jalon 9)

Des règles dans `core`, calculées **sur l'appareil**, à partir des agendas affichés :

| Conseil | Règle de départ (seuils réglables) |
|---|---|
| Semaine surchargée | Plus de N heures d'événements, ou moins de M soirées libres |
| Récupération sportive | Deux séances de sport à moins de X heures d'écart |
| Trajet serré | Écart entre deux événements à des lieux différents inférieur à une marge (30 min par défaut, réglable). Plus tard, en option : un vrai calcul de trajet par un service de cartes **auto-hébergé** (OpenStreetMap), pour qu'aucun lieu ne parte chez un tiers |
| Créneaux libres | Proposer des créneaux pour une activité donnée (durée, jours, heures préférées) |
| Conflit | Deux événements qui se chevauchent |

## 9. Sécurité

- **Connexion** : OIDC avec PKCE, la méthode standard et sûre pour les apps mobiles et web. Le serveur vérifie la signature des jetons émis par Zitadel.
- **Droits** : chaque requête est contrôlée par le serveur (§5.4).
- **Jetons de lien** (invités, abonnements) : longs et aléatoires. Seule leur empreinte est stockée, et ils sont révocables.
- **Protection contre les abus** : limitation du nombre de requêtes, en particulier sur les liens publics.
- **Transport et stockage** : HTTPS partout, base et sauvegardes chiffrées sur disque (voir PRIVACY.md et INFRA.md).
- **Secrets** : uniquement dans des variables d'environnement, des fichiers non versionnés, Ansible Vault ou GitHub Secrets. Un scan automatique (gitleaks) bloque tout secret en CI.

## 10. Transverse

- **Erreurs** : jamais d'écran vide. Chaque erreur réseau affiche un message clair et une action (« réessayer »), et les données locales restent visibles.
- **Hors ligne** : l'app Android fonctionne entièrement sans réseau. Un indicateur discret montre les modifications en attente d'envoi.
- **Fuseaux horaires** : chaque événement garde son fuseau d'origine. L'affichage se fait dans le fuseau de l'appareil, avec mention du fuseau d'origine s'il diffère.
- **Langues** : français et anglais dès le départ. Aucun texte en dur : tout passe par des fichiers de traduction. Dates et premier jour de la semaine suivent la langue et le pays.
- **Accessibilité** :
  - descriptions pour TalkBack et les lecteurs d'écran ;
  - contrastes WCAG AA ;
  - texte agrandi jusqu'à 200 % ;
  - zones tactiles d'au moins 48 dp ;
  - navigation complète au clavier sur le web.
- **Tests** : `core` est couvert par des tests unitaires (récurrences, changements d'heure, détection, conseils, conflits). Le serveur a des tests d'API sur une vraie PostgreSQL. L'interface a des tests de navigation essentiels.

## 11. Décisions prises (09/12/2026)

1. Google sur Android : **par l'agenda système d'Android** (§4).
2. Framework web : **SvelteKit** (§3).
3. Conseil « trajet serré » : **simple marge réglable**, sans service tiers. Calcul de trajet auto-hébergé envisagé plus tard (§8).
4. Rappels Android (11/12/2026) : **alarme exacte avec `USE_EXACT_ALARM`** (accordée aux agendas, à déclarer dans la console Play) ; autorisation des notifications **demandée au premier rappel** (§5.2).
