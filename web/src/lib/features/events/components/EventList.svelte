<script lang="ts">
	import Icon from '#lib/components/ui/Icon.svelte';
	import { resolve } from '$app/paths';
	import EventCard from './EventCard.svelte';
	import { canEditEvent, type StudentEvent } from '../types';

	let {
		events,
		editable = false,
		searching = false
	}: { events: StudentEvent[]; editable?: boolean; searching?: boolean } = $props();

	// Cards in a row are equally tall, but a card without a countdown banner must not grow into the
	// banner's height. CSS cannot tell which cards share a row, so that is measured here.
	function skipBannerHeight(grid: HTMLElement) {
		function align() {
			const cards = [...grid.children] as HTMLElement[];
			for (const card of cards) card.style.marginTop = '';

			const bannerHeights = new Map<number, number>();
			for (const card of cards) {
				const banner = card.querySelector<HTMLElement>('.countdown');
				if (banner) bannerHeights.set(card.offsetTop, banner.offsetHeight);
			}

			// Read every position before changing any, since a margin moves the rows below.
			const margins = cards.map((card) =>
				card.querySelector('.countdown') ? 0 : (bannerHeights.get(card.offsetTop) ?? 0)
			);
			cards.forEach((card, i) => {
				if (margins[i]) card.style.marginTop = `${margins[i]}px`;
			});
		}

		// Runs again when the window is resized, and when cards or banners come and go.
		const resizes = new ResizeObserver(align);
		resizes.observe(grid);
		const changes = new MutationObserver(align);
		changes.observe(grid, { childList: true, subtree: true });

		return () => {
			resizes.disconnect();
			changes.disconnect();
		};
	}

	type EventComparator = (a: StudentEvent, b: StudentEvent) => number;
	const nameCollator = new Intl.Collator('sv-SE', { sensitivity: 'base' });
	const compareByOrder = {
		'start-asc': (a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt),
		'start-desc': (a, b) => Date.parse(b.startsAt) - Date.parse(a.startsAt),
		'name-asc': (a, b) => nameCollator.compare(a.title, b.title),
		'name-desc': (a, b) => nameCollator.compare(b.title, a.title),
		'price-asc': (a, b) => a.price - b.price,
		'price-desc': (a, b) => b.price - a.price
	} satisfies Record<string, EventComparator>;

	let sortOrder = $state<keyof typeof compareByOrder>('start-asc');
	let sortedEvents = $derived(events.toSorted(compareByOrder[sortOrder]));
</script>

{#if events.length}
	<label class="sort-order">
		Sortera efter
		<select bind:value={sortOrder}>
			<option value="start-asc">Starttid, tidigast först</option>
			<option value="start-desc">Starttid, senast först</option>
			<option value="name-asc">Namn, A–Ö</option>
			<option value="name-desc">Namn, Ö–A</option>
			<option value="price-asc">Pris, lägst först</option>
			<option value="price-desc">Pris, högst först</option>
		</select>
	</label>
	<div class="event-grid" {@attach skipBannerHeight}>
		{#each sortedEvents as event (event.id)}
			{#if editable}
				<div class="editable-card">
					<EventCard {event} />
					<!-- Nobody can sign up for a draft. -->
					{#if event.status !== 'DRAFT'}
						<a
							class="button button-secondary"
							href={resolve('/host/anmalda/[id]', { id: event.id })}
							>Visa anmälda<span class="sr-only"> till {event.title}</span></a
						>
					{/if}
					{#if event.status === 'PUBLISHED' && event.registrationStatus !== 'closed'}
						<form class="card-actions" method="POST" action="?/closeSignUp">
							<input type="hidden" name="id" value={event.id} />
							<button class="button button-secondary"
								>Stäng anmälan<span class="sr-only"> till {event.title}</span></button
							>
						</form>
					{/if}
					{#if canEditEvent(event)}
						<div class="card-actions">
							<a
								class="button button-secondary"
								href={resolve('/host/redigera/[id]', { id: event.id })}
								>Redigera<span class="sr-only"> {event.title}</span></a
							>
							<a
								class="button button-secondary"
								href={resolve('/host/bekrafta/[id]', { id: event.id })}
								>{event.status === 'DRAFT' ? 'Ta bort utkast' : 'Ställ in'}<span class="sr-only">
									{event.title}</span
								></a
							>
						</div>
					{:else}
						<button class="button button-secondary" disabled>
							{event.status === 'CANCELLED'
								? 'Inställt'
								: event.status === 'FINISHED'
									? 'Avslutat'
									: 'Påbörjat'} · Redigering låst
						</button>
					{/if}
				</div>
			{:else}
				<EventCard {event} />
			{/if}
		{/each}
	</div>
{:else if searching}
	<div class="empty-state">
		<Icon name="search" size={28} />
		<h3>Inga event matchar din sökning.</h3>
		<p>Prova en annan sökning eller rensa filtren.</p>
	</div>
{:else}
	<div class="empty-state">
		<Icon name="calendar" size={28} />
		<h3>Lite tomt här just nu.</h3>
		<p>Det finns inga event ännu.</p>
	</div>
{/if}
<p class="result-count" aria-live="polite">
	Visar {events.length} event
</p>

<style>
	.result-count {
		color: var(--ui-muted);
		font-size: 12px;
		margin-top: 20px;
	}
	.sort-order {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 8px;
		margin-bottom: 16px;
		color: var(--ui-muted);
		font-size: 13px;
	}
	.sort-order select {
		min-height: 46px;
		padding: 10px 12px;
		border: 1px solid var(--ui-border);
		border-radius: 5px;
		background: var(--surface);
		color: var(--ink);
	}
	.event-grid {
		display: grid;
		grid-template-columns: repeat(3, minmax(0, 1fr));
		gap: 20px;
	}
	.editable-card {
		display: grid;
		/* The card fills the height that its buttons leave over. */
		grid-template-rows: 1fr;
		grid-auto-rows: auto;
		gap: 8px;
	}
	.card-actions {
		display: grid;
		grid-auto-flow: column;
		grid-auto-columns: 1fr;
		gap: 8px;
	}
	.empty-state {
		display: grid;
		justify-items: center;
		text-align: center;
		padding: 56px 24px;
		border: 1px dashed var(--ui-border);
		border-radius: var(--ui-radius);
	}
	.empty-state h3 {
		margin: 12px 0 8px;
	}
	.empty-state p {
		color: var(--ui-muted);
		margin-bottom: 20px;
	}
	@media (max-width: 980px) {
		.event-grid {
			grid-template-columns: repeat(2, minmax(0, 1fr));
		}
	}
	@media (max-width: 720px) {
		.event-grid {
			grid-template-columns: minmax(0, 1fr);
		}
	}
</style>
