<script lang="ts">
	import { page } from '$app/state';
	import type { PageProps } from './$types';
	let { form }: PageProps = $props();
	// Keep ?next= when posting to the login action.
	let next = $derived(page.url.searchParams.get('next'));
	let action = $derived(next ? `?/login&next=${encodeURIComponent(next)}` : '?/login');
</script>

<svelte:head><title>Logga in — IT event</title></svelte:head>

<div class="page-container container">
	<section class="panel">
		<p class="eyebrow">Testinloggning</p>
		<h1 class="page-title">Logga in</h1>
		<p>Inloggning med Gamma finns inte ännu. Välj en testanvändare.</p>
		{#if form?.message}<p class="form-error" role="alert">{form.message}</p>{/if}
		<form method="POST" {action}>
			<button class="button" name="userId" value="student">Logga in som student</button>
			<button class="button button-secondary" name="userId" value="organizer"
				>Logga in som arrangör</button
			>
		</form>
	</section>
</div>

<style>
	section {
		display: grid;
		gap: 18px;
		max-width: 520px;
		margin-inline: auto;
	}
	form {
		display: flex;
		flex-wrap: wrap;
		gap: 12px;
	}
	.form-error {
		color: var(--danger);
	}
</style>
