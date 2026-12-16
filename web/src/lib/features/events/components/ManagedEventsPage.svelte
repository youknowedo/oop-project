<script lang="ts">
	import { resolve } from '$app/paths';
	import Icon from '#lib/components/ui/Icon.svelte';
	import EventFilters from './EventFilters.svelte';
	import EventList from './EventList.svelte';
	import type { ComponentProps } from 'svelte';
	import type { ManageList } from '../manage';
	import type { Registration, StudentEvent } from '../types';

	let {
		data,
		message,
		manage,
		pageTitle,
		title,
		intro,
		createLabel,
		emptyText
	}: {
		data: {
			events: StudentEvent[];
			signUps: Record<string, Registration>;
			searching: boolean;
			hasMore: boolean;
			filters: ComponentProps<typeof EventFilters>['filters'];
			filterError: ComponentProps<typeof EventFilters>['error'];
		};
		// The error from a failed form action on the page.
		message?: string;
		manage: ManageList;
		// The title of the browser tab. The heading on the page is `title`.
		pageTitle: string;
		title: string;
		intro?: string;
		// Shows a button for creating an event.
		createLabel?: string;
		emptyText: string;
	} = $props();
</script>

<svelte:head><title>{pageTitle} — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="events-heading">
	<header>
		<div>
			<h1 class="page-title" id="events-heading">{title}</h1>
			{#if intro}<p class="page-intro">{intro}</p>{/if}
		</div>
		{#if createLabel}
			<a class="button" href={resolve('/host/create')}
				><Icon name="plus" size={18} />{createLabel}</a
			>
		{/if}
	</header>
	{#if message}<p class="form-error" role="alert">{message}</p>{/if}
	<EventFilters filters={data.filters} error={data.filterError} action={resolve(`/${manage}`)} />
	{#if !data.filterError}
		{#if data.events.length || data.searching}
			<EventList
				events={data.events}
				signUps={data.signUps}
				searching={data.searching}
				{manage}
				hasMore={data.hasMore}
			/>
		{:else}
			<p class="panel">{emptyText}</p>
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
