<script lang="ts">
	import { resolve } from '$app/paths';
	import EventFilters from '#lib/features/events/components/EventFilters.svelte';
	import EventList from '#lib/features/events/components/EventList.svelte';
	import Plus from '@lucide/svelte/icons/plus';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
</script>

<svelte:head><title>Arrangörsvy — commit</title></svelte:head>

<Container as="section" page aria-labelledby="events-heading">
	<header class="mb-8 flex flex-wrap items-end justify-between gap-5">
		<div>
			<PageTitle id="events-heading">Mina event</PageTitle>
		</div>
		<Button class="h-11 px-5" href={resolve('/host/create')}
			><Plus size={18} />Lägg upp event</Button
		>
	</header>
	{#if form?.message}<p class="mb-4 text-(--danger)" role="alert">{form.message}</p>{/if}
	<EventFilters filters={data.filters} error={data.filterError} action={resolve('/host')} />
	{#if !data.filterError}
		{#if data.events.length || data.searching}
			<EventList
				events={data.events}
				signUps={data.signUps}
				searching={data.searching}
				manage="host"
				hasMore={data.hasMore}
			/>
		{:else}
			<Panel class="mt-[18px]"><p>Här visas de event du publicerar.</p></Panel>
		{/if}
	{/if}
</Container>
