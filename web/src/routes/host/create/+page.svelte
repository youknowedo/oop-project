<script lang="ts">
	import EventForm from '#lib/features/events/components/EventForm.svelte';
	import type { PageProps } from './$types';
	let { form, data }: PageProps = $props();
</script>

<EventForm {form} groups={data.groups} anyOrganizer={data.anyOrganizer} />
