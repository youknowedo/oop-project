<script lang="ts">
	import { resolve } from '$app/paths';
	import EventFilters from '#lib/features/events/components/EventFilters.svelte';
	import EventList from '#lib/features/events/components/EventList.svelte';
	import Icon from '#lib/components/ui/Icon.svelte';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
</script>

<svelte:head><title>Arrangörsvy — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="events-heading">
	<header>
		<div>
			<h1 class="page-title" id="events-heading">Mina event</h1>
		</div>
		<a class="button" href={resolve('/host/create')}><Icon name="plus" size={18} />Lägg upp event</a
		>
	</header>
	{#if form?.message}<p class="form-error" role="alert">{form.message}</p>{/if}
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
	.form-error {
		color: var(--danger);
		margin-bottom: 16px;
	}
	.panel {
		margin-top: 18px;
	}
</style>
