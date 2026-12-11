<script lang="ts">
	import { page } from '$app/state';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	// Keep ?next= when posting to the login action.
	let next = $derived(page.url.searchParams.get('next'));
	let action = $derived(next ? `?/login&next=${encodeURIComponent(next)}` : '?/login');
</script>

<svelte:head><title>Logga in — commit</title></svelte:head>

<div class="page-container container">
	<section class="panel">
		<h1 class="page-title">Logga in</h1>
		{#if data.gammaFailed}
			<p class="form-error" role="alert">Inloggningen med Gamma gick inte. Försök igen.</p>
		{/if}
		{#if data.gammaUrl}
			<a class="button" href={data.gammaUrl}>Logga in med Gamma</a>
		{:else}
			<p>Inloggning med Gamma är inte påslagen på servern.</p>
		{/if}
		{#if data.devLogin}
			{#if form?.message}<p class="form-error" role="alert">{form.message}</p>{/if}
			<form method="POST" {action}>
				<button class="button button-secondary" name="userId" value="student"
					>Logga in som student</button
				>
				<button class="button button-secondary" name="userId" value="organizer"
					>Logga in som arrangör</button
				>
				<button class="button button-secondary" name="userId" value="admin"
					>Logga in som admin</button
				>
			</form>
		{/if}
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
	.button {
		justify-self: start;
	}
	.form-error {
		color: var(--danger);
	}
</style>
