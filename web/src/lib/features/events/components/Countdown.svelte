<!--
@component
The event list measures cards by the "countdown" class.
-->

<script module lang="ts">
	import { createSubscriber } from 'svelte/reactivity';

	/**
	 * One timer for all countdowns on the page. It only runs while some countdown is shown.
	 */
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
	import { cn } from '#lib/utils.ts';
	let {
		startsAt,
		endsAt,
		signupOpens,
		signupDeadline,
		class: className
	}: {
		startsAt: string;
		endsAt: string;
		signupOpens: string | null;
		signupDeadline: string;
		class?: string;
	} = $props();

	let now = $derived(currentTime());

	let startTime = $derived(Date.parse(startsAt));
	let endTime = $derived(Date.parse(endsAt));

	let opensTime = $derived(signupOpens ? Date.parse(signupOpens) : null);

	let deadline = $derived(Date.parse(signupDeadline));
	/** A deadline at the start would only repeat the start countdown. */
	let showDeadline = $derived(
		deadline < startTime && now < deadline && deadline - now <= 24 * 60 * 60_000
	);

	/** Rounded up, so it never says zero minutes before the time is reached. */
	function timeLeft(until: number) {
		const total = Math.ceil((until - now) / 60_000);
		const days = Math.floor(total / (24 * 60));
		const hours = Math.floor(total / 60) % 24;
		const minutes = total % 60;
		return `${days > 0 ? `${days} d ` : ''}${hours > 0 ? `${hours} h ` : ''}${minutes} min`;
	}

	let label = $derived.by(() => {
		if (opensTime !== null && now < opensTime) {
			return opensTime - now <= 24 * 60 * 60_000
				? `Anmälan öppnar om ${timeLeft(opensTime)}`
				: undefined;
		}
		if (showDeadline) return `Anmälan stänger om ${timeLeft(deadline)}`;
		if (now >= startTime && now < endTime) return 'Eventet pågår!';
		if (now < startTime && startTime - now <= 24 * 60 * 60_000) {
			return `Startar om ${timeLeft(startTime)}`;
		}
	});
</script>

{#if label}
	<div
		class={cn(
			'countdown border-b border-(--brand-border) bg-(--brand-soft) px-6 py-2 text-center text-[13px] font-semibold text-(--brand-dark)',
			className
		)}
	>
		{label}
	</div>
{/if}
