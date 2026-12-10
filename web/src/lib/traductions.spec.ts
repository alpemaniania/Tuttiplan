import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';

// Garde-fou : chaque texte doit exister dans toutes les langues, avec les mêmes variables.
const LANGUES = ['fr', 'en'] as const;

function lire(langue: string): Record<string, string> {
	const contenu = JSON.parse(readFileSync(`messages/${langue}.json`, 'utf-8')) as Record<
		string,
		string
	>;
	// « $schema » est une métadonnée du fichier, pas un texte à traduire.
	return Object.fromEntries(Object.entries(contenu).filter(([cle]) => cle !== '$schema'));
}

const messages = Object.fromEntries(LANGUES.map((l) => [l, lire(l)]));
const variables = (texte: string) => [...texte.matchAll(/\{(\w+)\}/g)].map((v) => v[1]).sort();

describe('traductions', () => {
	it('toutes les langues ont exactement les mêmes clés', () => {
		const reference = Object.keys(messages.fr).sort();
		for (const langue of LANGUES) {
			expect(Object.keys(messages[langue]).sort(), `langue ${langue}`).toEqual(reference);
		}
	});

	it('aucun texte n’est vide', () => {
		for (const langue of LANGUES) {
			for (const [cle, texte] of Object.entries(messages[langue])) {
				expect(texte.trim(), `${langue}.${cle}`).not.toBe('');
			}
		}
	});

	it('les variables {…} sont les mêmes dans chaque langue', () => {
		for (const [cle, texte] of Object.entries(messages.fr)) {
			for (const langue of LANGUES) {
				expect(variables(messages[langue][cle]), `${langue}.${cle}`).toEqual(variables(texte));
			}
		}
	});
});
