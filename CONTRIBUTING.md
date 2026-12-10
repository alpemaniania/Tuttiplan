# Contribuer à Tuttiplan

Merci de ton intérêt ! Tuttiplan est un agenda libre (licence AGPL-3.0) pour Android et le web.
*English speakers: issues and pull requests in English are welcome too.*

## Avant de commencer

- Lis [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (comment l'app est construite) et
  [docs/ROADMAP.md](docs/ROADMAP.md) (ce qui est prévu).
- Pour une nouvelle fonctionnalité, ouvre d'abord une *issue* pour en discuter.
- Installe l'environnement local : [docs/DEV-LOCAL.md](docs/DEV-LOCAL.md).

## Façon de travailler

1. **Une branche par sujet**, créée depuis `main` :
   `feat/…` (fonctionnalité), `fix/…` (correction), `docs/…`, `chore/…` (outillage), `ci/…`.
2. **Commits au format [Conventional Commits](https://www.conventionalcommits.org/fr/)** :
   `feat(agenda): ajoute la vue semaine`, `fix(sync): corrige le fuseau horaire des rappels`.
3. **Pull request vers `main`** : la CI doit être verte avant la fusion. `main` est protégée :
   on n'y pousse jamais directement.

## Règles de qualité

- **Tests** : toute logique métier (récurrences, fuseaux horaires, droits de partage, détection
  d'événements…) arrive avec ses tests.
- **Erreurs, hors-ligne et fuseaux horaires** sont pris en compte dès le départ, pas « plus tard ».
- **Accessibilité** : contrastes suffisants, libellés pour les lecteurs d'écran, navigation au clavier.
- **Deux langues** : tout texte visible existe en français et en anglais
  (`web/messages/*.json`, `android/src/main/res/values*/strings.xml`). Un test le vérifie côté web.

| Partie | Vérifier avant de pousser |
|---|---|
| Kotlin (core, serveur) | `./gradlew -PsansAndroid :core:test :server:test` |
| Android | `./gradlew :android:assembleFossDebug :android:lintFossDebug` |
| Web | `cd web && npm run lint && npm run check && npm test && npm run build` |

## Secrets : règle absolue

Le dépôt est **public**. Aucun mot de passe, jeton, clé ou adresse interne ne doit y entrer.

- Les secrets vont dans `.env` (jamais versionné) ; `.env.example` ne contient que des modèles.
- Vérifie avant chaque commit, ou installe la vérification automatique (une seule fois) :

```sh
scripts/verifier-secrets.sh --installer
```

La CI refait la même vérification sur chaque pull request. Si un secret est parti malgré tout :
**change-le immédiatement** (le supprimer de Git ne suffit pas, il a pu être copié).

## Vie privée

Tuttiplan traite des agendas : des données très personnelles. Toute fonctionnalité qui collecte,
stocke ou envoie une donnée doit respecter [docs/PRIVACY.md](docs/PRIVACY.md) (consentement,
minimisation, durée de conservation). En cas de doute, demande dans l'*issue*.

## Licence

En contribuant, tu acceptes que ta contribution soit publiée sous licence
[AGPL-3.0](LICENSE), comme le reste du projet.
