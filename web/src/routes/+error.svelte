<script lang="ts">
	import { page } from '$app/state';
	import { resolve } from '$app/paths';
	import Icon from '#lib/components/ui/Icon.svelte';
</script>

<svelte:head><title>{page.status} — IT event</title></svelte:head>

<div class="page-container container">
	<section class="panel error-panel">
		<p class="eyebrow">{page.status}</p>
		<h1 class="page-title">
			{page.status === 409
				? 'Eventet kan inte ändras.'
				: page.status === 403
					? 'Du har inte tillgång.'
					: page.status === 404
						? 'Här var det tomt.'
						: 'Något gick fel.'}
		</h1>
		<p>
			{page.status === 404
				? 'Sidan eller eventet du letar efter kunde inte hittas.'
				: page.status === 409 || page.status === 403
					? page.error?.message
					: 'Försök igen om en stund.'}
		</p>
		{#if page.status === 409 && page.route.id?.startsWith('/host/')}
			<a class="button" href={resolve('/host')}>Till Mina event <Icon name="arrow" size={18} /></a>
		{:else}
			<a class="button" href={resolve('/')}>Till startsidan <Icon name="arrow" size={18} /></a>
		{/if}
	</section>
</div>

<style>
	.error-panel {
		max-width: 600px;
		margin: 32px auto;
		text-align: center;
		padding-block: 48px;
	}
	.eyebrow {
		color: var(--brand-dark);
		margin-bottom: 18px;
	}
	h1 {
		margin-bottom: 20px;
	}
	p:not(.eyebrow) {
		color: var(--ui-muted);
		margin-bottom: 28px;
	}
</style>
