<script lang="ts">
	import { resolve } from '$app/paths';
	import Icon from '#lib/components/ui/Icon.svelte';
	import Countdown from './Countdown.svelte';
	import { formatDay, formatMonth, formatTime, formatPrice, registrationLabels } from '../format';
	import type { StudentEvent } from '../types';
	let { event }: { event: StudentEvent } = $props();
</script>

<a
	id={`event-${event.id}`}
	class="event-card"
	href={event.status === 'DRAFT'
		? resolve('/host/redigera/[id]', { id: event.id })
		: resolve('/events/[id]', { id: event.id })}
>
	{#if event.bannerUrl}<img class="banner" src={event.bannerUrl} alt="" loading="lazy" />{/if}
	{#if event.status === 'PUBLISHED'}
		<Countdown
			startsAt={event.startsAt}
			endsAt={event.endsAt}
			signupDeadline={event.registrationDeadline}
		/>
	{/if}
	<div class="card-top">
		<time class="date-stamp" datetime={event.startsAt}
			><strong>{formatDay(event.startsAt)}</strong><span>{formatMonth(event.startsAt)}</span></time
		>
		<div class="card-heading">
			<h3>{event.title}</h3>
			<p class="organizer">{event.organizer}</p>
		</div>
	</div>
	<p class="summary">{event.summary}</p>

	<div class="event-meta">
		<span><Icon name="clock" size={15} />{formatTime(event.startsAt)}</span><span
			><Icon name="pin" size={15} />{event.location}</span
		>
		<span class="category">{event.category}</span>
	</div>
	<div class="card-bottom">
		{#if event.status === 'CANCELLED'}
			<div class="availability cancelled"><span class="status-dot"></span>Inställt</div>
		{:else}
			<div class="availability" class:unavailable={event.registrationStatus !== 'open'}>
				<span class="status-dot"></span>
				{event.registrationStatus === 'open'
					? `${event.spotsLeft} platser kvar`
					: registrationLabels[event.registrationStatus]}
			</div>
		{/if}
		<span class="price">{formatPrice(event.price)} <Icon name="arrow-up-right" size={18} /></span>
	</div>
</a>

<style>
	.event-card {
		display: flex;
		flex-direction: column;
		padding: 24px;
		background: var(--surface);
		border: 1px solid var(--ui-border);
		border-radius: var(--ui-radius);
		text-decoration: none;
		overflow-wrap: anywhere;
		transition: border-color 150ms;
	}
	.event-card:hover {
		border-color: var(--ink);
	}
	.event-card:target {
		outline: 2px solid var(--brand-dark);
		outline-offset: 3px;
	}
	.banner {
		width: calc(100% + 48px);
		max-width: none;
		margin: -24px -24px 24px;
		aspect-ratio: 3 / 1;
		object-fit: cover;
		border-radius: var(--ui-radius) var(--ui-radius) 0 0;
	}
	/* A countdown under the image has no card corners to follow. */
	.banner + :global(.countdown) {
		border-radius: 0;
	}
	.card-top {
		display: flex;
		align-items: center;
		gap: 16px;
		margin-bottom: 20px;
	}
	.card-heading {
		min-width: 0;
	}
	.date-stamp {
		flex-shrink: 0;
		width: 58px;
		padding: 9px 4px 7px;
		display: grid;
		gap: 1px;
		background: var(--brand-soft);
		border: 1px solid var(--brand-border);
		border-radius: 5px;
		text-align: center;
	}
	.date-stamp strong {
		font-size: 26px;
		line-height: 1;
		letter-spacing: -1px;
		font-weight: 650;
	}
	.date-stamp span {
		font-size: 11px;
		text-transform: uppercase;
		letter-spacing: 0.08em;
	}
	h3 {
		font-size: 22px;
		line-height: 1.2;
		letter-spacing: -0.6px;
		margin-bottom: 4px;
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
	}
	.organizer {
		color: var(--ui-muted);
		font-size: 15px;
		line-height: 22px;
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
	}
	.summary {
		color: var(--ui-muted);
		font-size: 14px;
		line-height: 1.7;
		margin-bottom: 20px;
		display: -webkit-box;
		-webkit-box-orient: vertical;
		-webkit-line-clamp: 3;
		line-clamp: 3;
		overflow: hidden;
	}
	.event-meta {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 16px;
		margin-top: auto;
		color: var(--ui-muted);
		font-size: 12px;
	}
	.category {
		border: 1px solid var(--ui-border);
		border-radius: 4px;
		padding: 4px 8px;
		margin-left: auto;
	}
	.event-meta span,
	.price {
		display: inline-flex;
		align-items: center;
		gap: 6px;
	}
	.card-bottom {
		display: flex;
		justify-content: space-between;
		gap: 8px;
		align-items: center;
		padding-top: 16px;
		margin-top: 20px;
		border-top: 1px solid var(--ui-border);
		font-size: 12px;
	}
	.availability {
		display: flex;
		align-items: center;
		gap: 6px;
		color: var(--brand-dark);
	}
	.status-dot {
		width: 6px;
		height: 6px;
		border-radius: 50%;
		background: currentColor;
		flex-shrink: 0;
	}
	.unavailable {
		color: var(--ui-muted);
	}
	.cancelled {
		color: var(--danger);
		font-weight: 650;
	}
	.price {
		font-weight: 650;
		white-space: nowrap;
		gap: 12px;
	}
</style>
