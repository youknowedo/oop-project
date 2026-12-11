<script lang="ts">
	import Icon from '#lib/components/ui/Icon.svelte';
	import { resolve } from '$app/paths';
	import EventCard from './EventCard.svelte';
	import { canEditEvent, eventCategories, type EventCategory, type StudentEvent } from '../types';
	let { events, editable = false }: { events: StudentEvent[]; editable?: boolean } = $props();
	let category = $state<EventCategory | 'Alla'>('Alla');
	let search = $state('');
	const categories = ['Alla', ...eventCategories] as const;
	let filteredEvents = $derived(
		events.filter((event) => {
			const matchesCategory = category === 'Alla' || event.category === category;
			const query = search.trim().toLocaleLowerCase('sv-SE');
			const matchesSearch = `${event.title} ${event.summary} ${event.location} ${event.category}`
				.toLocaleLowerCase('sv-SE')
				.includes(query);
			return matchesCategory && matchesSearch;
		})
	);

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
</script>

<div class="filter-bar">
	<div class="filters" role="group" aria-label="Filtrera efter typ av event">
		{#each categories as item}<button
				class:active={category === item}
				aria-pressed={category === item}
				onclick={() => (category = item)}>{item}</button
			>{/each}
	</div>
	<div class="search-field">
		<Icon name="search" size={18} /><label class="sr-only" for="event-search">Sök event</label
		><input id="event-search" type="search" placeholder="Sök event…" bind:value={search} />
	</div>
</div>
{#if filteredEvents.length}
	<div class="event-grid" {@attach skipBannerHeight}>
		{#each filteredEvents as event (event.id)}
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
{:else if events.length === 0}
	<div class="empty-state">
		<Icon name="calendar" size={28} />
		<h3>Lite tomt här just nu.</h3>
		<p>Det finns inga event ännu.</p>
	</div>
{:else}
	<div class="empty-state">
		<Icon name="search" size={28} />
		<h3>Lite tomt här just nu.</h3>
		<p>Prova en annan sökning eller visa alla event.</p>
		<button
			class="button button-secondary"
			onclick={() => {
				category = 'Alla';
				search = '';
			}}>Rensa filter</button
		>
	</div>
{/if}
<p class="result-count" aria-live="polite">
	Visar {filteredEvents.length} av {events.length} event
</p>

<style>
	.filter-bar {
		display: flex;
		justify-content: space-between;
		align-items: center;
		gap: 20px;
		margin-bottom: 24px;
	}
	.filters {
		display: flex;
		flex-wrap: wrap;
		gap: 6px;
	}
	.filters button {
		border: 1px solid transparent;
		border-radius: 5px;
		padding: 9px 15px;
		background: transparent;
		font-size: 13px;
		color: var(--ui-muted);
		cursor: pointer;
	}
	.filters button:hover {
		color: var(--ink);
		background: var(--surface);
	}
	.filters button.active {
		color: var(--ink);
		background: var(--surface);
		border-color: var(--ink);
	}
	.search-field {
		display: flex;
		align-items: center;
		gap: 9px;
		padding: 0 13px;
		background: var(--surface);
		border: 1px solid var(--ui-border);
		border-radius: 5px;
		color: var(--ui-muted);
	}
	.search-field input {
		width: 175px;
		padding: 10px 0;
		background: transparent;
		border: 0;
		border-radius: 0;
		font-size: 13px;
	}
	.search-field:focus-within {
		outline: 2px solid var(--brand-dark);
		outline-offset: 2px;
	}
	.search-field input:focus-visible {
		outline: none;
	}
	.result-count {
		color: var(--ui-muted);
		font-size: 12px;
		margin-top: 20px;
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
		.filter-bar {
			align-items: stretch;
			flex-direction: column;
			gap: 14px;
		}
		.search-field input {
			width: 100%;
		}
	}
	@media (max-width: 560px) {
		.filters {
			gap: 3px;
		}
		.filters button {
			padding-inline: 12px;
		}
	}
</style>
