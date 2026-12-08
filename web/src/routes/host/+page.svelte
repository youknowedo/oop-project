<script lang="ts">
	import { resolve } from '$app/paths';
	import EventFilters from '#lib/features/events/components/EventFilters.svelte';
	import EventList from '#lib/features/events/components/EventList.svelte';
	import Icon from '#lib/components/ui/Icon.svelte';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();
</script>

<svelte:head><title>Arrangörsvy — IT event</title></svelte:head>

<section class="page-container container" aria-labelledby="events-heading">
	<header>
		<div>
			<p class="eyebrow">Arrangörsvy</p>
			<h1 class="page-title" id="events-heading">Mina event</h1>
		</div>
		<a class="button" href={resolve('/host/skapa')}><Icon name="plus" size={18} />Lägg upp event</a>
	</header>
	<EventFilters filters={data.filters} error={data.filterError} action={resolve('/host')} />
	{#if !data.filterError}
		{#if data.events.length || data.searching}
			<EventList events={data.events} searching={data.searching} editable />
		{:else}
			<p class="panel">Här visas de event du publicerar.</p>
		{/if}
	{/if}
</section>

<style>
	header {
		display: flex;
		flex-wrap: wrap;
		justify-content: space-between;
		align-items: end;
		gap: 20px;
		margin-bottom: 32px;
	}
	.eyebrow {
		color: var(--ui-muted);
		margin-bottom: 8px;
	}
	.panel {
		margin-top: 18px;
	}
</style>
