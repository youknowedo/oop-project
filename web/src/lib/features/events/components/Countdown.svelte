<script module lang="ts">
	import { createSubscriber } from 'svelte/reactivity';

	// One timer for all countdowns on the page. It only runs while some countdown is shown.
	const subscribe = createSubscriber((update) => {
		const interval = setInterval(update, 1000);
		return () => clearInterval(interval);
	});

	function currentTime() {
		subscribe();
		return Date.now();
	}
</script>

<script lang="ts">
	let {
		startsAt,
		endsAt
	}: {
		startsAt: string;
		endsAt: string;
	} = $props();

	let now = $derived(currentTime());

	let startTime = $derived(Date.parse(startsAt));
	let endTime = $derived(Date.parse(endsAt));

	// Rounded up, so it never says zero minutes before the event has started.
	let remainingMinutes = $derived(Math.ceil((startTime - now) / 60_000));
	let hours = $derived(Math.floor(remainingMinutes / 60));
	let minutes = $derived(remainingMinutes % 60);
</script>

{#if now >= startTime && now < endTime}
	<div class="countdown">Eventet pågår!</div>
{:else if now < startTime && remainingMinutes <= 24 * 60}
	<div class="countdown">
		Startar om {hours > 0 ? `${hours} h ` : ''}{minutes} min
	</div>
{/if}

<style>
	/* A strip over the card's full width. The negative margins undo the card's 24px padding. */
	.countdown {
		margin: 0 -24px 20px;
		padding: 8px 24px;
		background: var(--brand-soft);
		border-block: 1px solid var(--brand-border);
		color: var(--brand-dark);
		font-size: 13px;
		font-weight: 650;
		text-align: center;
	}
</style>
