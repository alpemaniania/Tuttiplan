# Tuttiplan — application web (PWA)

SvelteKit + TypeScript, construite en fichiers statiques et servie par Caddy. Les données viennent
de l'API Kotlin (`server/`).

| Commande        | Effet                                                              |
| --------------- | ------------------------------------------------------------------ |
| `npm ci`        | Installe les dépendances (versions exactes du `package-lock.json`) |
| `npm run dev`   | Serveur de développement sur http://localhost:5173                 |
| `npm run lint`  | Vérifie le format (Prettier) et le code (ESLint)                   |
| `npm run check` | Vérifie les types TypeScript et l'accessibilité des composants     |
| `npm test`      | Tests unitaires (Vitest)                                           |
| `npm run build` | Construit l'application dans `build/`                              |

Les textes sont dans `messages/fr.json` et `messages/en.json`. Un test vérifie que les deux
langues ont toujours les mêmes clés.
