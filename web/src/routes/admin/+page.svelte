<script lang="ts">
	import ManagedEventsPage from '#lib/features/events/components/ManagedEventsPage.svelte';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
</script>

<ManagedEventsPage
	{data}
	message={form?.message}
	manage="admin"
	pageTitle="Alla event"
	title="Alla event"
	intro="Alla arrangörers event, även utkast."
	emptyText="Det finns inga event ännu."
/>
