<script lang="ts">
	import { resolve } from '$app/paths';
	import EventGrid from '#lib/features/events/components/EventGrid.svelte';
	import ArrowRight from '@lucide/svelte/icons/arrow-right';
	import Ticket from '@lucide/svelte/icons/ticket';

	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();

	/**
	 * The status above each card is looked up by event, since the grid only knows the events.
	 */
	let signUps = $derived(
		Object.fromEntries(data.upcoming.map(({ event, registration }) => [event.id, registration]))
	);
</script>

<svelte:head><title>Mina anmälningar — commit</title></svelte:head>

<Container as="section" page aria-labelledby="signups-heading">
	<header class="mb-8">
		<PageTitle id="signups-heading">Mina anmälningar</PageTitle>
	</header>

	{#if data.upcoming.length === 0 && data.past.length === 0}
		<div
			class="grid justify-items-center rounded-[8px] border border-dashed border-(--ui-border) px-6 py-14 text-center"
		>
			<Ticket size={28} />
			<h2 class="mt-3 mb-2 text-[20px]">Inga anmälningar ännu.</h2>
			<p class="mb-5 text-(--ui-muted)">När du anmäler dig till ett event dyker det upp här.</p>
			<Button class="h-11 px-5" href={`${resolve('/')}#events`}
				>Hitta event <ArrowRight size={18} /></Button
			>
		</div>
	{:else}
		<h2 class="mb-4 text-[20px]">Kommande</h2>
		{#if data.upcoming.length}
			<EventGrid events={data.upcoming.map((signUp) => signUp.event)} {signUps} />
		{:else}
			<Panel>
				<p>Du har inga kommande event. <a href={`${resolve('/')}#events`}>Hitta något kul</a>.</p>
			</Panel>
		{/if}

		{#if data.past.length}
			<h2 class="mt-12 mb-4 text-[20px]">Tidigare</h2>
			<div class="opacity-75">
				<EventGrid events={data.past.map((signUp) => signUp.event)} />
			</div>
		{/if}
	{/if}
</Container>
