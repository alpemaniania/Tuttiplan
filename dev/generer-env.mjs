// Crée le fichier .env de développement à partir de .env.example,
// en remplaçant les secrets par des valeurs aléatoires.
// Usage (depuis la racine du dépôt) : node dev/generer-env.mjs
// Ne remplace JAMAIS un .env existant.

import { randomInt } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';

const CIBLE = '.env';
const MODELE = '.env.example';

if (existsSync(CIBLE)) {
	console.error(`${CIBLE} existe déjà : rien n'est modifié. Supprime-le d'abord pour le régénérer.`);
	process.exit(1);
}

const ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
const aleatoire = (taille) =>
	Array.from({ length: taille }, () => ALPHABET[randomInt(ALPHABET.length)]).join('');

const valeurs = {
	POSTGRES_PASSWORD: aleatoire(24),
	ZITADEL_DB_PASSWORD: aleatoire(24),
	ZITADEL_MASTERKEY: aleatoire(32), // exactement 32 caractères
	ZITADEL_LOGIN_COOKIE_SECRET: aleatoire(40),
	// Règle Zitadel : majuscule, minuscule, chiffre et symbole.
	ZITADEL_ADMIN_PASSWORD: `${aleatoire(16)}Aa1!`
};

let contenu = readFileSync(MODELE, 'utf-8');
for (const [cle, valeur] of Object.entries(valeurs)) {
	contenu = contenu.replace(new RegExp(`^${cle}=.*$`, 'm'), `${cle}=${valeur}`);
}
writeFileSync(CIBLE, contenu, { encoding: 'utf-8', mode: 0o600 });

console.log(`${CIBLE} créé. Mot de passe du compte admin Zitadel : voir ZITADEL_ADMIN_PASSWORD dans ${CIBLE}.`);
