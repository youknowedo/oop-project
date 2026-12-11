<script lang="ts">
	import { resolve } from '$app/paths';
	import EventList from '#lib/features/events/components/EventList.svelte';
	import Icon from '#lib/components/ui/Icon.svelte';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
</script>

<svelte:head><title>Arrangörsvy — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="events-heading">
	<header>
		<div>
			<p class="eyebrow">Arrangörsvy</p>
			<h1 class="page-title" id="events-heading">Mina event</h1>
		</div>
		<a class="button" href={resolve('/host/skapa')}><Icon name="plus" size={18} />Lägg upp event</a>
	</header>
	{#if form?.message}<p class="form-error" role="alert">{form.message}</p>{/if}
	{#if data.events.length}
		<EventList events={data.events} editable />
	{:else}
		<p class="panel">Här visas de event du publicerar.</p>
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
	.eyebrow {
		color: var(--ui-muted);
		margin-bottom: 8px;
	}
</style>
