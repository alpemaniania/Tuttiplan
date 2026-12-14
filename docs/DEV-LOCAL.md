# Démarrer Tuttiplan en local

Ce guide lance, sur ton PC, tout ce dont l'application a besoin pour être développée et testée.
Rien n'est exposé sur le réseau : tous les services écoutent uniquement sur `127.0.0.1`.

## Prérequis

| Outil | Pour quoi | Vérifier |
|---|---|---|
| Docker Desktop | Base de données, connexion (Zitadel), notifications, e-mails | `docker info` |
| Node.js 22 ou plus | Application web, script de génération du `.env` | `node --version` |
| Java 21 *(facultatif)* | Lancer l'API Kotlin hors Docker | `java --version` |
| Android Studio *(facultatif)* | Application Android et émulateur | — |

Sans Java, l'API peut tourner dans Docker (voir plus bas).

## 1. Créer le fichier `.env`

Le fichier `.env` contient les mots de passe de **ton** environnement local. Il n'est jamais
envoyé sur GitHub (il est listé dans `.gitignore`).

```sh
node dev/generer-env.mjs
```

Le script copie `.env.example` et remplace chaque secret par une valeur aléatoire. Les deux
valeurs `a-remplir` restantes (`TUTTIPLAN_OIDC_AUDIENCE`, `GOOGLE_OAUTH_CLIENT_ID`) ne servent
pas encore : elles seront remplies aux jalons 1 et 2.

## 2. Démarrer les services

Depuis la racine du dépôt :

```sh
docker compose --env-file .env -f dev/compose.yaml up -d --wait
```

`--wait` attend que tout soit prêt. Le premier démarrage télécharge les images et prépare
Zitadel : compte 1 à 3 minutes.

| Service | Adresse | À quoi ça sert |
|---|---|---|
| Zitadel | http://localhost:8081/ui/console | Comptes et connexion. Identifiant : `admin@zitadel.localhost`, mot de passe : `ZITADEL_ADMIN_PASSWORD` dans `.env` |
| Mailpit | http://localhost:8025 | Boîte mail de test : tous les e-mails envoyés en dev arrivent ici |
| ntfy | http://localhost:8082 | Notifications push |
| PostgreSQL | `localhost:5432` | Base `tuttiplan` (identifiants dans `.env`) |
| API Tuttiplan | http://localhost:8080/health | Voir étape 3 |
| Application web | http://localhost:5173 | Voir étape 4 |

## 3. Lancer l'API (serveur Kotlin)

Avec Java 21 installé :

```sh
./gradlew -PsansAndroid :server:run
```

Sans Java, dans Docker :

```sh
docker compose --env-file .env -f dev/compose.yaml --profile serveur up -d serveur
```

Vérifier : http://localhost:8080/health doit répondre `{"statut":"ok",...}`.

## 4. Lancer l'application web

```sh
cd web
npm ci
npm run dev
```

Puis ouvrir http://localhost:5173.

## 5. Lancer l'application Android

Ouvrir le dossier du dépôt dans Android Studio, choisir la variante `fossDebug` et lancer sur
un émulateur. Depuis l'émulateur, le PC s'appelle `10.0.2.2` (et non `localhost`).

**Clé de test.** Les APK de test sont signés avec `~/.android/debug.keystore`. Si ce fichier n'existe pas, Gradle en crée une clé au hasard. Un APK compilé sur ton PC ne peut alors pas remplacer celui de la CI sur un téléphone, ni l'inverse, sans désinstaller (ce qui efface les événements).

La CI utilise une clé fixe, rangée dans le secret GitHub `ANDROID_DEBUG_KEYSTORE` (en base64). Un secret GitHub ne se relit pas : pour partager cette clé, copie le fichier `~/.android/debug.keystore` du mainteneur. Mots de passe : ceux d'Android par défaut (`android`, alias `androiddebugkey`).

Cette clé sert uniquement aux tests. La clé de publication sur le Play Store sera différente.

## Arrêter, remettre à zéro

```sh
# Arrêter (les données sont conservées)
docker compose --env-file .env -f dev/compose.yaml down

# Tout effacer (bases, comptes Zitadel...) pour repartir de zéro
docker compose --env-file .env -f dev/compose.yaml down --volumes
```

## Dépannage

| Symptôme | Cause probable | Solution |
|---|---|---|
| `required variable ... is missing` | `.env` absent ou incomplet | Étape 1 |
| `port is already allocated` | Un autre programme utilise le port | Arrêter ce programme, ou changer le port à gauche dans `dev/compose.yaml` |
| Zitadel refuse de démarrer après une modification du `.env` | La clé `ZITADEL_MASTERKEY` ne doit plus changer une fois Zitadel initialisé | Remettre l'ancienne clé, ou tout effacer (`down --volumes`) |
| Mot de passe admin Zitadel refusé | Le compte a été créé avec l'ancien `.env` | Tout effacer (`down --volumes`) et redémarrer |
| Voir ce qui se passe | — | `docker compose --env-file .env -f dev/compose.yaml logs -f zitadel-api` |
