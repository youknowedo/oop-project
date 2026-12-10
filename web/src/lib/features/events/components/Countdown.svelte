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
	import type { Snippet } from 'svelte';

	let {
		startsAt,
		endsAt,
		fallback
	}: {
		startsAt: string;
		endsAt: string;
		// Shown when there is no countdown: more than 24 hours before the event, or after it.
		fallback: Snippet;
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
{:else}
	{@render fallback()}
{/if}

<style>
	.countdown {
		display: flex;
		align-items: center;
		gap: 6px;
		font-weight: 650;
		color: var(--brand-dark);
	}
	.countdown::before {
		content: '';
		width: 6px;
		height: 6px;
		border-radius: 50%;
		background: currentColor;
		flex-shrink: 0;
	}
</style>
