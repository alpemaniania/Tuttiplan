<script lang="ts">
	import { m } from '#lib/paraglide/messages.js';
</script>

<svelte:head>
	<title>{m.titre_page()}</title>
</svelte:head>

<main>
	<h1>{m.accueil_titre({ nom: 'Tuttiplan' })}</h1>
	<p>{m.accueil_sous_titre()}</p>
</main>

<style>
	main {
		min-height: 100dvh;
		display: grid;
		place-content: center;
		text-align: center;
		padding: 1.5rem;
	}

	h1 {
		margin: 0;
		font-size: clamp(1.75rem, 5vw, 2.5rem);
	}

	p {
		margin: 0.5rem 0 0;
		color: var(--texte-secondaire);
	}
</style>
