<script lang="ts">
	import { resolve } from '$app/paths';
	import Icon from '#lib/components/ui/Icon.svelte';
	import Countdown from '#lib/features/events/components/Countdown.svelte';
	import EventFacts from '#lib/features/events/components/EventFacts.svelte';
	import { formatDate, formatTime, registrationLabels } from '#lib/features/events/format.ts';
	import type { PageProps } from './$types';
	let { data }: PageProps = $props();
	let event = $derived(data.event);
	let cancelled = $derived(event.status === 'CANCELLED');
</script>

<svelte:head
	><title>{event.title} — commit</title><meta
		name="description"
		content={event.summary}
	/></svelte:head
>

<div class="page-container container">
	<a class="text-link back-link" href={`${resolve('/')}#events`}
		><Icon name="arrow-left" size={17} />Alla event</a
	>
	{#if event.status === 'PUBLISHED'}
		<div class="countdown-slot">
			<Countdown startsAt={event.startsAt} endsAt={event.endsAt} />
		</div>
	{/if}
	<div class="detail-grid">
		<article>
			<div class="event-labels">
				<span class="pill">{event.category}</span>
				{#if cancelled}<span class="pill cancelled-pill">Inställt</span>{/if}
			</div>
			<h1 class="page-title">{event.title}</h1>
			<p class="page-intro">{event.summary}</p>
			{#if event.description.length}<div class="event-description">
					<h2>Det här händer</h2>
					{#each event.description as paragraph}<p>{paragraph}</p>{/each}
				</div>{/if}
			<dl class="extra-facts">
				<div>
					<dt>Arrangör</dt>
					<dd>{event.organizer}</dd>
				</div>
				<div>
					<dt>Klädsel</dt>
					<dd>{event.dressCode}</dd>
				</div>
				{#if event.includesFood}<div>
						<dt>Mat</dt>
						<dd>Ange matpreferenser när du anmäler dig.</dd>
					</div>{/if}
			</dl>
		</article>
		<aside class="panel signup-panel" aria-label="Eventinformation och anmälan">
			<p class="eyebrow">Bra att veta</p>
			<EventFacts {event} />
			{#if cancelled}
				<p class="cancelled-note"><strong>Inställt.</strong> Eventet blir inte av.</p>
			{:else}
				<div class="registration-status">
					<span class="status-dot" class:unavailable={event.registrationStatus !== 'open'}
					></span>{registrationLabels[
						event.registrationStatus
					]}{#if event.registrationStatus === 'open'}<span class="spots"
							>{event.spotsLeft} platser kvar</span
						>{/if}
				</div>
				{#if data.registration}
					<a class="button signup-button" href={resolve('/events/[id]/anmalan', { id: event.id })}
						>{data.registration.status === 'ATTENDING' ? 'Du är anmäld' : 'Du står i kö'}
						<Icon name="arrow" size={18} /></a
					>
				{:else if event.registrationStatus !== 'closed'}
					<a class="button signup-button" href={resolve('/events/[id]/anmalan', { id: event.id })}
						>{event.registrationStatus === 'full' ? 'Ställ dig i kö' : 'Anmäl dig'}
						<Icon name="arrow" size={18} /></a
					>
				{:else}<button class="button signup-button" disabled
						>{registrationLabels[event.registrationStatus]}</button
					>{/if}
				{#if event.status === 'PUBLISHED'}
					<Countdown
						startsAt={event.startsAt}
						endsAt={event.endsAt}
						signupDeadline={event.registrationDeadline}
					/>
				{/if}
				<p class="deadline">
					Sista anmälan: {formatDate(event.registrationDeadline)} kl. {formatTime(
						event.registrationDeadline
					)}.
				</p>
			{/if}
		</aside>
	</div>
</div>

<style>
	.countdown-slot {
		--countdown-margin: 0 0 24px;
		--countdown-radius: var(--ui-radius);
	}
	.detail-grid {
		display: grid;
		grid-template-columns: minmax(0, 1fr) 360px;
		gap: 72px;
		align-items: start;
	}
	.event-labels {
		display: flex;
		align-items: center;
		gap: 14px;
		margin-bottom: 22px;
	}
	.cancelled-pill {
		border-color: var(--danger);
		color: var(--danger);
		font-weight: 650;
	}
	.cancelled-note {
		margin-top: 23px;
		color: var(--danger);
		font-size: 14px;
	}
	.event-description {
		margin-top: 40px;
	}
	h2 {
		font-size: 21px;
		letter-spacing: -0.5px;
		margin-bottom: 18px;
	}
	.event-description p {
		color: var(--ui-muted);
		margin-block: 14px;
		font-size: 15px;
	}
	.extra-facts {
		margin: 28px 0 0;
		padding-top: 22px;
		border-top: 1px solid var(--ui-border);
		display: grid;
		gap: 16px;
		font-size: 14px;
	}
	.extra-facts div {
		display: grid;
		grid-template-columns: 90px 1fr;
		gap: 20px;
	}
	.extra-facts dt {
		color: var(--ui-muted);
	}
	.extra-facts dd {
		margin: 0;
	}
	.signup-panel {
		border-top: 3px solid var(--brand);
	}
	.signup-panel > .eyebrow {
		margin-bottom: 14px;
	}
	.registration-status {
		display: flex;
		align-items: center;
		flex-wrap: wrap;
		gap: 7px;
		margin-top: 23px;
		font-size: 12px;
	}
	.status-dot {
		width: 6px;
		height: 6px;
		background: var(--brand-dark);
		border-radius: 50%;
	}
	.status-dot.unavailable {
		background: var(--ui-muted);
	}
	.spots {
		margin-left: auto;
		color: var(--ui-muted);
	}
	.signup-button {
		width: 100%;
		margin-top: 18px;
	}
	.deadline {
		font-size: 11px;
		color: var(--ui-muted);
		margin-top: 14px;
	}
	@media (max-width: 900px) {
		.detail-grid {
			gap: 32px;
			grid-template-columns: minmax(0, 1fr) 330px;
		}
	}
	@media (max-width: 720px) {
		.detail-grid {
			grid-template-columns: 1fr;
		}
	}
</style>
