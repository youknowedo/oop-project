<script lang="ts">
	import { resolve } from '$app/paths';
	import EventGrid from '#lib/features/events/components/EventGrid.svelte';
	import Icon from '#lib/components/ui/Icon.svelte';

	import type { PageProps } from './$types';

	let { data }: PageProps = $props();

	// The status above each card is looked up by event, since the grid only knows the events.
	let signUps = $derived(
		Object.fromEntries(data.upcoming.map(({ event, registration }) => [event.id, registration]))
	);
</script>

<svelte:head><title>Mina anmälningar — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="signups-heading">
	<header>
		<h1 class="page-title" id="signups-heading">Mina anmälningar</h1>
	</header>

	{#if data.upcoming.length === 0 && data.past.length === 0}
		<div class="empty-state">
			<Icon name="ticket" size={28} />
			<h2>Inga anmälningar ännu.</h2>
			<p>När du anmäler dig till ett event dyker det upp här.</p>
			<a class="button" href={`${resolve('/')}#events`}
				>Hitta event <Icon name="arrow" size={18} /></a
			>
		</div>
	{:else}
		<h2 class="section-heading">Kommande</h2>
		{#if data.upcoming.length}
			<EventGrid events={data.upcoming.map((signUp) => signUp.event)} {signUps} />
		{:else}
			<p class="panel">
				Du har inga kommande event. <a href={`${resolve('/')}#events`}>Hitta något kul</a>.
			</p>
		{/if}

		{#if data.past.length}
			<h2 class="section-heading">Tidigare</h2>
			<div class="past">
				<EventGrid events={data.past.map((signUp) => signUp.event)} />
			</div>
		{/if}
	{/if}
</section>

<style>
	header {
		margin-bottom: 32px;
	}
	.section-heading {
		margin: 0 0 16px;
		font-size: 20px;
	}
	.section-heading:not(:first-of-type) {
		margin-top: 48px;
	}
	.past {
		opacity: 0.75;
	}
	.empty-state {
		display: grid;
		justify-items: center;
		text-align: center;
		padding: 56px 24px;
		border: 1px dashed var(--ui-border);
		border-radius: var(--ui-radius);
	}
	.empty-state h2 {
		margin: 12px 0 8px;
		font-size: 20px;
	}
	.empty-state p {
		color: var(--ui-muted);
		margin-bottom: 20px;
	}
</style>
