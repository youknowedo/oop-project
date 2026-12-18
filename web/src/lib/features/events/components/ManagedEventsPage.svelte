<script lang="ts">
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import Plus from '@lucide/svelte/icons/plus';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import PageIntro from '#lib/components/layout/PageIntro.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import EventFilters from './EventFilters.svelte';
	import EventList from './EventList.svelte';
	import { currentPath, withNext } from '#lib/return-path.ts';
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
		/** The error from a failed form action on the page. */
		message?: string;
		manage: ManageList;
		/** The title of the browser tab. The heading on the page is `title`. */
		pageTitle: string;
		title: string;
		intro?: string;
		/** Shows a button for creating an event. */
		createLabel?: string;
		emptyText: string;
	} = $props();
</script>

<svelte:head><title>{pageTitle} — commit</title></svelte:head>

<Container as="section" page aria-labelledby="events-heading">
	<header class="mb-8 flex flex-wrap items-end justify-between gap-5">
		<div>
			<PageTitle id="events-heading">{title}</PageTitle>
			{#if intro}<PageIntro>{intro}</PageIntro>{/if}
		</div>
		{#if createLabel}
			<Button class="h-11 px-5" href={withNext(resolve('/host/create'), currentPath(page.url))}
				><Plus size={18} />{createLabel}</Button
			>
		{/if}
	</header>
	{#if message}<p class="mb-4 text-(--danger)" role="alert">{message}</p>{/if}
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
			<Panel class="mt-[18px]"><p>{emptyText}</p></Panel>
		{/if}
	{/if}
</Container>
