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
		endsAt,
		signupDeadline
	}: {
		startsAt: string;
		endsAt: string;
		signupDeadline: string;
	} = $props();

	let now = $derived(currentTime());

	let startTime = $derived(Date.parse(startsAt));
	let endTime = $derived(Date.parse(endsAt));

	let deadline = $derived(Date.parse(signupDeadline));
	// A deadline at the start would only repeat the start countdown.
	let showDeadline = $derived(
		deadline < startTime && now < deadline && deadline - now <= 24 * 60 * 60_000
	);

	// Rounded up, so it never says zero minutes before the time is reached.
	function timeLeft(until: number) {
		const total = Math.ceil((until - now) / 60_000);
		const days = Math.floor(total / (24 * 60));
		const hours = Math.floor(total / 60) % 24;
		const minutes = total % 60;
		return `${days > 0 ? `${days} d ` : ''}${hours > 0 ? `${hours} h ` : ''}${minutes} min`;
	}
</script>

{#if showDeadline}
	<div class="countdown">Anmälan stänger om {timeLeft(deadline)}</div>
{:else if now >= startTime && now < endTime}
	<div class="countdown">Eventet pågår!</div>
{:else if now < startTime && startTime - now <= 24 * 60 * 60_000}
	<div class="countdown">Startar om {timeLeft(startTime)}</div>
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
