<script lang="ts">
	import ManagedEventsPage from '#lib/features/events/components/ManagedEventsPage.svelte';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
</script>

<ManagedEventsPage
	{data}
	message={form?.message}
	manage="host"
	pageTitle="Arrangörsvy"
	title="Mina event"
	createLabel="Lägg upp event"
	emptyText="Här visas de event du publicerar."
/>
