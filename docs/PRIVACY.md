# Vie privée et données personnelles

> **Statut : validé le 09/12/2026.** Ce document décrit les règles que le code de Tuttiplan
> doit respecter. Une version destinée au public sera publiée avant l'ouverture (jalon 9), avec
> l'identité du responsable de traitement et une adresse de contact.

## En résumé

- Tes agendas **Google restent chez Google** : le serveur Tuttiplan ne les voit jamais.
- La **détection d'événements se fait sur ton téléphone**. Le texte analysé n'est jamais stocké ni envoyé.
- **Aucune mesure d'audience**, aucune publicité, aucune revente.
- Tu peux **exporter** toutes tes données et **supprimer ton compte** à tout moment, depuis l'app.

## 1. Quelles données, pourquoi, où et combien de temps

| Donnée | Pourquoi | Où | Durée de conservation |
|---|---|---|---|
| Compte : email, nom affiché, méthode de connexion, passkeys, 2FA | Te connecter | Zitadel (serveur Tuttiplan) | Jusqu'à la suppression du compte |
| Confirmation « 15 ans ou plus » et sa date | Respecter l'âge minimum | Serveur | Jusqu'à la suppression du compte |
| Agenda perso Tuttiplan : événements, lieux, notes, récurrences | Le service lui-même, et la synchro entre tes appareils | Serveur + base locale de tes appareils | Jusqu'à ce que tu les supprimes, ou ton compte |
| Plannings partagés : événements, membres, rôles, réponses de présence, commentaires | Le partage avec ton groupe | Serveur + appareils des membres | Jusqu'à la suppression du planning ou du compte propriétaire |
| Email des invités sans compte | Leur envoyer l'invitation et les relances | Serveur | Jusqu'à leur retrait du planning ou la suppression du planning |
| Adresse push de tes appareils (sujet ntfy ou jeton Firebase) | T'envoyer des notifications | Serveur | Jusqu'à la déconnexion de l'appareil |
| Agendas du téléphone (Google, Samsung…) | Les afficher et les modifier dans Tuttiplan | **Ton téléphone seulement** (agenda système d'Android) | Gérés par Android et le fournisseur |
| Agendas Google sur le web | Les afficher dans le navigateur | **Ton navigateur seulement**. Le jeton Google dure une heure et n'est jamais envoyé au serveur | Durée de la session |
| Texte des notifications, du presse-papiers ou partagé | Détecter un événement | **Mémoire du téléphone**, effacé aussitôt après l'analyse | Quelques millisecondes |
| Suggestions : date, heure, lieu, titre extraits | Te proposer « Ajouter au planning » | Ton téléphone seulement | **7 jours au plus** |
| Préférences : thème, agendas affichés, sources activées, apps autorisées | Respecter tes choix | Ton téléphone | Jusqu'à la désinstallation |
| Rapports de plantage (**seulement si tu les actives**) | Corriger les bugs | Serveur GlitchTip hébergé par le projet | 90 jours |
| Journaux techniques : adresse IP, date, requête | Sécurité, diagnostic | Serveur | 30 jours |
| Mails transférés à l'adresse de transfert (jalon 10) | Détecter un événement | Serveur, le temps de l'analyse | **Supprimés aussitôt après** |

## 2. Ce que Tuttiplan ne fait jamais

- Lire tes SMS ou ta boîte Gmail. Tuttiplan ne voit que les **notifications des apps que tu as cochées**, et ce que tu choisis de partager avec lui.
- Lire le presse-papiers quand l'app est fermée.
- Envoyer le contenu de tes notifications ou de tes agendas à un service d'IA ou à un tiers.
- Mesurer ton usage, te profiler, afficher de la publicité ou vendre des données.
- Ajouter un événement à ton planning sans ta validation.

## 3. Consentements

- Chaque source se **demande séparément**, au moment où tu l'actives : agendas du téléphone, Google sur le web, notifications (app par app), presse-papiers, adresse de transfert, rapports de plantage.
- Chaque accès se **retire** à tout moment dans les réglages. L'effet est immédiat, et les données issues de cette source disparaissent de l'app.
- Les rapports de plantage sont **désactivés par défaut**.

## 4. Services tiers

| Service | Rôle | Données transmises | Quand |
|---|---|---|---|
| Google | Synchro de tes agendas Google | Directement entre ton appareil et Google, sans passer par Tuttiplan | Si tu l'actives |
| Brevo (ou un autre relais SMTP) | Envoi des mails de partage et de relance | Adresse du destinataire, contenu du mail | Plannings partagés |
| Firebase Cloud Messaging (Google) | Notifications push | Un identifiant d'appareil et un message court, **sans le détail de l'événement** : l'app récupère le contenu ensuite auprès du serveur | **Version Play Store seulement**. La version libre utilise ntfy, hébergé par le projet |
| Cloudflare | Noms de domaine (DNS) | Aucune donnée d'utilisateur | — |

## 5. Sécurité

- **Transport** : HTTPS partout.
- **Stockage** : base de données et sauvegardes chiffrées sur disque. Le chiffrement de bout en bout de l'agenda perso est prévu en option plus tard.
- **Connexion** : gérée par Zitadel. Tuttiplan ne voit jamais ton mot de passe. Passkeys et double authentification disponibles.
- **Liens d'invitation et d'abonnement** : longs, aléatoires et révocables. Le serveur n'en garde qu'une empreinte, pas le lien lui-même.
- **Sauvegardes** : conservées au plus 2 mois, puis détruites.
- **Sur ton téléphone** : l'agenda et tes préférences sont dans des fichiers privés à l'app. Ils ne sont **jamais** copiés dans la sauvegarde cloud de Google. Ils peuvent seulement être transférés directement vers ton nouveau téléphone (câble ou Wi-Fi, Android 12 et plus).
- **Accès administrateur** : par clé SSH, à travers deux pare-feu. Toute opération est journalisée.

## 6. Tes droits

| Droit (RGPD) | Comment l'exercer |
|---|---|
| Accès et portabilité | Réglages → Compte → **Exporter mes données**. Tu obtiens un fichier ICS (tes agendas) et un fichier JSON (tout le reste) |
| Rectification | Directement dans l'app |
| Effacement | Réglages → Compte → **Supprimer mon compte** |
| Retrait du consentement | Réglages → Sources (§3) |
| Réclamation | Auprès de la CNIL (cnil.fr) |

**Ce qui se passe à la suppression du compte :**
1. Un écran récapitule ce qui va disparaître, dont les **plannings partagés dont tu es propriétaire**.
2. Après ta confirmation, toutes tes données sont **supprimées immédiatement** du serveur, plannings partagés compris.
3. Les membres de ces plannings reçoivent un mail les prévenant, avec un **export ICS** pour ne pas perdre les dates.
4. Ton compte disparaît de Zitadel.
5. Les copies présentes dans les sauvegardes disparaissent **au plus tard au bout de 2 mois**, quand ces sauvegardes expirent. Elles ne sont jamais restaurées pour un usage normal.

## 7. Mineurs

Tuttiplan est réservé aux personnes de **15 ans et plus**. En France, c'est l'âge à partir duquel on peut consentir seul au traitement de ses données par ce type de service. L'âge est confirmé à l'inscription.

## 8. Hébergement

Pendant le développement, le serveur de test est hébergé **en France**, sur une machine du responsable du projet. Le lieu d'hébergement de la version publique sera indiqué ici avant l'ouverture. Il restera dans l'Union européenne.
