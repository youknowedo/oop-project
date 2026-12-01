<script lang="ts">
	import Icon from '#lib/components/ui/Icon.svelte';
	import { resolve } from '$app/paths';
	import EventCard from './EventCard.svelte';
	import { canEditEvent, type StudentEvent } from '../types';
	let {
		events,
		editable = false,
		totalEvents
	}: { events: StudentEvent[]; editable?: boolean; totalEvents?: number } = $props();
</script>

<p class="result-count" aria-live="polite">
	Visar {events.length}{totalEvents !== undefined ? ` av ${totalEvents}` : ''} event
</p>
{#if events.length}
	<div class="event-grid">
		{#each events as event (event.id)}
			{#if editable}
				<div class="editable-card">
					<EventCard {event} />
					{#if canEditEvent(event)}
						<a
							class="button button-secondary"
							href={resolve('/host/redigera/[slug]', { slug: event.slug })}
							>Redigera<span class="sr-only"> {event.title}</span></a
						>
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
{:else}
	<div class="empty-state">
		<Icon name="search" size={28} />
		<h3>Inga event hittades</h3>
		<p>Prova en annan sökning eller ändra filtren.</p>
	</div>
{/if}

<style>
	.result-count {
		color: var(--ui-muted);
		font-size: 12px;
		margin: 18px 0 16px;
	}
	.event-grid {
		display: grid;
		grid-template-columns: repeat(3, minmax(0, 1fr));
		gap: 20px;
	}
	.editable-card {
		display: grid;
		grid-template-rows: 1fr auto;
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
	}
	@media (max-width: 980px) {
		.event-grid {
			grid-template-columns: repeat(2, minmax(0, 1fr));
		}
	}
	@media (max-width: 560px) {
		.event-grid {
			grid-template-columns: 1fr;
		}
	}
</style>
