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
</script>

<p class="result-count" aria-live="polite">
	Visar {events.length} event
</p>
{#if events.length}
	<div class="event-grid">
		{#each events as event (event.id)}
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
	@media (max-width: 560px) {
		.event-grid {
			grid-template-columns: 1fr;
		}
	}
</style>
