/// <reference types="@sveltejs/kit" />
/// <reference no-default-lib="true"/>
/// <reference lib="esnext" />
/// <reference lib="webworker" />

// Service worker : permet d'ouvrir l'app même hors connexion (coquille de l'application en cache).
// Les données de l'API ne sont PAS mises en cache ici : leur cache arrivera au jalon 3.
import { version } from '$app/env';
import { assets, immutable } from '$app/manifest';

const sw = self as unknown as ServiceWorkerGlobalScope;
const CACHE = `tuttiplan-${version}`;

// Les chemins du manifeste sont relatifs à la racine de l'app : on les transforme en URL complètes.
const versUrl = (chemin: string) => new URL(chemin, sw.location.href).pathname;
const ACCUEIL = versUrl('./');
const RESSOURCES = new Set([...immutable, ...assets].map(({ path }) => versUrl(path)));

sw.addEventListener('install', (event) => {
	event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll([ACCUEIL, ...RESSOURCES])));
});

sw.addEventListener('activate', (event) => {
	// Supprime les caches des anciennes versions.
	event.waitUntil(
		caches
			.keys()
			.then((cles) => Promise.all(cles.filter((c) => c !== CACHE).map((c) => caches.delete(c))))
	);
});

sw.addEventListener('fetch', (event) => {
	const requete = event.request;
	if (requete.method !== 'GET') return;
	const url = new URL(requete.url);
	if (url.origin !== sw.location.origin) return;

	// Fichiers de l'application : servis depuis le cache.
	if (RESSOURCES.has(url.pathname)) {
		event.respondWith(caches.match(url.pathname).then((r) => r ?? fetch(requete)));
		return;
	}

	// Navigation (ouverture d'une page) : réseau d'abord, sinon la coquille en cache.
	if (requete.mode === 'navigate') {
		event.respondWith(
			fetch(requete).catch(async () => (await caches.match(ACCUEIL)) ?? Response.error())
		);
	}
});
