<script lang="ts">
	import { page } from '$app/state';
	import { listPath, manageList } from '#lib/features/events/manage.ts';
	import Icon from '#lib/components/ui/Icon.svelte';
	import { formatDate, formatTime } from '#lib/features/events/format.ts';
	import { canEditEvent } from '#lib/features/events/types.ts';
	import type { PageProps } from './$types';
	let { data }: PageProps = $props();
	let list = $derived(listPath(manageList(page.url)));
	let event = $derived(data.event);
	let attendees = $derived(data.signUps.attendees);
	let queue = $derived(data.signUps.queue);
	let cancelled = $derived(event.status === 'CANCELLED');
	let finished = $derived(event.status === 'FINISHED');
</script>

<svelte:head><title>Anmälda till {event.title} — commit</title></svelte:head>

<div class="page-container container">
	<a class="text-link back-link" href={`${list}#event-${event.id}`}
		><Icon name="arrow-left" size={17} />Till eventlistan</a
	>
	<header>
		<h1 class="page-title">Anmälda</h1>
		<p>
			<strong>{event.title}</strong>, {formatDate(event.startsAt)} kl. {formatTime(event.startsAt)}.
		</p>
		{#if cancelled}
			<p class="cancelled-note">
				<strong>Inställt.</strong> Listan visar vilka som var anmälda när eventet ställdes in.
			</p>
		{:else if finished}
			<p><strong>Avslutat.</strong></p>
		{/if}
	</header>

	<section class="panel" aria-labelledby="attendees-heading">
		<h2 id="attendees-heading">Deltagare</h2>
		<p class="count">{attendees.length} av {event.capacity} platser</p>
		{#if attendees.length}
			<ul>
				{#each attendees as person (person.userId)}<li>
						{person.userName} ({person.userNick})
					</li>{/each}
			</ul>
		{:else}
			<p class="empty">Inga deltagare.</p>
		{/if}
	</section>

	<section class="panel" aria-labelledby="queue-heading">
		<h2 id="queue-heading">Kö</h2>
		<p class="count">{queue.length} i kön</p>
		{#if queue.length}
			<!-- Spots only open up before the event starts. -->
			{#if canEditEvent(event)}<p class="hint">Den som står först får nästa lediga plats.</p>{/if}
			<ol>
				{#each queue as person (person.userId)}<li>{person.userName} ({person.userNick})</li>{/each}
			</ol>
		{:else}
			<p class="empty">Ingen står i kö.</p>
		{/if}
	</section>
</div>

<style>
	header,
	section {
		max-width: 620px;
	}
	header {
		margin-bottom: 28px;
	}
	header p {
		margin-bottom: 10px;
		color: var(--ui-muted);
	}
	h1 {
		margin-block: 8px 20px;
	}
	header strong {
		color: var(--ink);
	}
	header .cancelled-note,
	header .cancelled-note strong {
		color: var(--danger);
	}
	section + section {
		margin-top: 20px;
	}
	h2 {
		font-size: 21px;
		letter-spacing: -0.5px;
	}
	.count,
	.hint,
	.empty {
		color: var(--ui-muted);
		font-size: 13px;
		margin-top: 4px;
	}
	.empty {
		margin-top: 16px;
	}
	ul,
	ol {
		margin: 16px 0 0;
		padding: 0;
		font-size: 15px;
	}
	ol {
		padding-left: 1.6em;
		list-style: decimal;
	}
	li {
		padding-block: 10px;
		border-top: 1px solid var(--ui-border);
		overflow-wrap: anywhere;
	}
</style>
