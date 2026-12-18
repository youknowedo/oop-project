<script lang="ts">
	import * as Card from '#lib/components/ui/card/index.ts';
	import Calendar from '@lucide/svelte/icons/calendar';
	import Search from '@lucide/svelte/icons/search';
	import { resolve } from '$app/paths';
	import EventGrid from './EventGrid.svelte';
	import { page } from '$app/state';
	import { Button } from '#lib/components/ui/button/index.ts';
	import type { Registration, StudentEvent } from '../types';
	import type { ManageList } from '../manage';

	let {
		events,
		signUps = {},
		hasMore,
		manage,
		searching = false
	}: {
		events: StudentEvent[];
		/** The user's own sign-ups by event id, for the tags on the cards. */
		signUps?: Record<string, Registration>;
		hasMore: boolean;
		/** Adds the buttons for changing the events, and says which list this is. */
		manage?: ManageList;
		searching?: boolean;
	} = $props();

	/**
	 * The first page comes with the page itself. Both start over when a new search arrives.
	 */
	let shown = $derived(events);
	let more = $derived(hasMore);
	let loading = $state(false);
	let failed = $state(false);

	/**
	 * Events that were added since can push one that is already shown onto the next page.
	 *
	 * The answer belongs to an old search if a new one has arrived meanwhile.
	 */
	async function loadMore() {
		const search = events;
		const params = new URLSearchParams(page.url.search);
		params.set('offset', String(shown.length));
		if (manage) params.set(manage, 'true');
		loading = true;
		failed = false;
		try {
			const response = await fetch(`${resolve('/event-pages')}?${params}`);
			if (!response.ok) throw new Error(`Loading events failed: ${response.status}`);
			const next: { events: StudentEvent[]; hasMore: boolean } = await response.json();
			if (search !== events) return;
			const ids = new Set(shown.map((event) => event.id));
			shown = [...shown, ...next.events.filter((event) => !ids.has(event.id))];
			more = next.hasMore;
		} catch {
			failed = true;
		} finally {
			loading = false;
		}
	}
</script>

{#if shown.length}
	<EventGrid events={shown} {manage} {signUps} />
{:else}
	<Card.Root class="border border-dashed bg-transparent ring-0">
		<Card.Content class="grid justify-items-center gap-2 px-6 py-10 text-center">
			{#if searching}<Search size={28} />{:else}<Calendar size={28} />{/if}
			<h3 class="text-base">
				{searching ? 'Inga event matchar din sökning.' : 'Lite tomt här just nu.'}
			</h3>
			<p class="text-(--ui-muted)">
				{searching ? 'Prova en annan sökning eller rensa filtren.' : 'Det finns inga event ännu.'}
			</p>
		</Card.Content>
	</Card.Root>
{/if}
{#if more}
	<div class="mt-6 grid justify-items-center gap-2">
		<Button variant="outline" size="lg" class="h-11 px-5" disabled={loading} onclick={loadMore}>
			{loading ? 'Laddar…' : 'Ladda fler'}
		</Button>
		{#if failed}<p role="alert">Kunde inte ladda fler event. Försök igen.</p>{/if}
	</div>
{/if}
<p class="mt-5 text-xs text-(--ui-muted)" aria-live="polite">
	Visar {shown.length} event
</p>
