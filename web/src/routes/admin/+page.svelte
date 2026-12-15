<script lang="ts">
	import { resolve } from '$app/paths';
	import EventFilters from '#lib/features/events/components/EventFilters.svelte';
	import EventList from '#lib/features/events/components/EventList.svelte';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
</script>

<svelte:head><title>Alla event — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="events-heading">
	<header>
		<h1 class="page-title" id="events-heading">Alla event</h1>
		<p class="page-intro">Alla arrangörers event, även utkast.</p>
	</header>
	{#if form?.message}<p class="form-error" role="alert">{form.message}</p>{/if}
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
			<p class="panel">Det finns inga event ännu.</p>
		{/if}
	{/if}
</section>

<style>
	header {
		margin-bottom: 32px;
	}
	.form-error {
		color: var(--danger);
		margin-bottom: 16px;
	}
	.panel {
		margin-top: 18px;
	}
</style>
