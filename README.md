# Tuttiplan

> *Tutti* : en musique, le moment où tout l'orchestre joue ensemble.

**Tuttiplan** est un agenda libre qui réunit la vie perso et la vie pro (travail, concerts,
répétitions, sport, rendez-vous) et qui permet de tenir des **plannings partagés** avec
d'autres personnes, par exemple un groupe de musique.

**État du projet : conception terminée, développement à venir.** Aucune version utilisable
n'existe encore.

## Fonctionnalités prévues

| Fonctionnalité | Description | Jalon |
|---|---|---|
| Agenda multi-calendriers | Vues jour, semaine et mois. Agenda perso synchronisé entre le téléphone et le web, Google Agenda, import et export ICS | MVP |
| Événements récurrents | Règles iCalendar (RRULE) : tous les mardis, 1er lundi du mois… avec les fuseaux horaires | MVP |
| Plannings partagés | Rôles, invitations, confirmation de présence, relances paramétrables, notifications par push et par mail, lien d'abonnement iCal | 6 |
| Détection intelligente | Repère un événement dans une notification, un texte partagé ou le presse-papiers et propose « Ajouter au planning ». **Tout est analysé sur l'appareil** | 7 |
| Conseils | Semaine surchargée, récupération après le sport, trajets serrés, créneaux libres | 9 |
| Outlook, CalDAV | Autres fournisseurs d'agendas | Plus tard |

## Plateformes

- **Android** : application native (Kotlin, Jetpack Compose), en deux versions :
  - une version **libre** (GitHub, F-Droid), dont les notifications passent par ntfy ;
  - une version **Play Store**, dont les notifications passent par Firebase.
- **Web** : application web installable (PWA), qui s'utilise aussi comme une app sous Windows, macOS et Linux.
- iOS : plus tard.

## Principes

- **Vie privée d'abord.**
  - Les agendas Google sont synchronisés directement par l'appareil : le serveur Tuttiplan ne les voit jamais.
  - La détection se fait sur l'appareil, et le texte analysé n'est jamais stocké.
  - Aucune mesure d'audience.

  Voir [PRIVACY.md](docs/PRIVACY.md).
- **Fonctionne hors ligne** sur Android.
- **Accessible** (lecteurs d'écran, contrastes, texte agrandi) et **traduit** (français et anglais).
- **Auto-hébergeable** : tout le serveur tourne dans Docker, et l'infrastructure de référence est décrite en code.

## Documentation

| Document | Contenu |
|---|---|
| [ARCHITECTURE.md](docs/ARCHITECTURE.md) | Modules, flux de synchronisation, modèle de données |
| [ROADMAP.md](docs/ROADMAP.md) | MVP et jalons, chacun livrable et testable |
| [INSTALLER-ANDROID.md](docs/INSTALLER-ANDROID.md) | Installer l'app sur un téléphone Android, pas à pas |
| [PRIVACY.md](docs/PRIVACY.md) | Données traitées, raisons, emplacement, suppression |
| [INFRA.md](docs/INFRA.md) | Infrastructure de test : réseau, machines, sauvegardes, reconstruction |

## Licence

[GNU AGPL-3.0](LICENSE). Tu peux utiliser, modifier et redistribuer Tuttiplan. Toute version
modifiée, **y compris hébergée en ligne**, doit rester libre sous la même licence.
