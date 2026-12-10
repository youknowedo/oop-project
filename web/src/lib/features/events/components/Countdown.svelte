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
	/* A strip over a card's full width: the negative margins undo the card's 24px padding. Other
	   places set the two variables. */
	.countdown {
		margin: var(--countdown-margin, -24px -24px 24px);
		padding: 8px 24px;
		/* One less than the card's radius, so the corners follow the inside of its border. */
		border-radius: var(
			--countdown-radius,
			calc(var(--ui-radius) - 1px) calc(var(--ui-radius) - 1px) 0 0
		);
		background: var(--brand-soft);
		border-bottom: 1px solid var(--brand-border);
		color: var(--brand-dark);
		font-size: 13px;
		font-weight: 650;
		text-align: center;
	}
</style>
