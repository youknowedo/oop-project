<script lang="ts">
	import EventForm from '#lib/features/events/components/EventForm.svelte';
	import type { PageProps } from './$types';
	let { form }: PageProps = $props();
</script>

<EventForm {form} />
