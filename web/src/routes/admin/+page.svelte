<script lang="ts">
	import { resolve } from '$app/paths';
	import EventFilters from '#lib/features/events/components/EventFilters.svelte';
	import EventList from '#lib/features/events/components/EventList.svelte';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import PageIntro from '#lib/components/layout/PageIntro.svelte';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
</script>

<svelte:head><title>Alla event — commit</title></svelte:head>

<Container as="section" page aria-labelledby="events-heading">
	<header class="mb-8">
		<PageTitle id="events-heading">Alla event</PageTitle>
		<PageIntro>Alla arrangörers event, även utkast.</PageIntro>
	</header>
	{#if form?.message}<p class="mb-4 text-(--danger)" role="alert">{form.message}</p>{/if}
	<EventFilters filters={data.filters} error={data.filterError} action={resolve('/admin')} />
	{#if !data.filterError}
		{#if data.events.length || data.searching}
			<EventList
				events={data.events}
				signUps={data.signUps}
				searching={data.searching}
				manage="admin"
				hasMore={data.hasMore}
			/>
		{:else}
			<Panel class="mt-[18px]"><p>Det finns inga event ännu.</p></Panel>
		{/if}
	{/if}
</Container>
