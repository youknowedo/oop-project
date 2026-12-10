<script lang="ts">
	import { onMount } from 'svelte';

	let {
		startsAt,
		endsAt,
		signupDeadline
	}: {
		startsAt: string;
		endsAt: string;
		signupDeadline: string;
	} = $props();

	let now = $state(Date.now());

	onMount(() => {
		const interval = setInterval(() => {
			now = Date.now();
		}, 1000);

		return () => clearInterval(interval);
	});

	let startTime = $derived(Date.parse(startsAt));
	let endTime = $derived(Date.parse(endsAt));

	let deadline = $derived(Date.parse(signupDeadline));
	// A deadline at the start would only repeat the start countdown.
	let showDeadline = $derived(deadline < startTime && now < deadline);

	function timeLeft(until: number) {
		const ms = Math.max(0, until - now);
		const days = Math.floor(ms / 86400000);
		const hours = Math.floor((ms / 3600000) % 24);
		const minutes = Math.floor((ms / 60000) % 60);
		const seconds = Math.floor((ms / 1000) % 60);
		return `${days}d ${hours}h ${minutes}m ${seconds}s`;
	}
</script>

<div class="countdown">
	{#if showDeadline}
		<div>Anmälan stänger om: {timeLeft(deadline)}</div>
	{/if}
	{#if now < startTime}
		<span>
			Startar om: {timeLeft(startTime)}
		</span>
	{:else if now < endTime}
		<span> Eventent pågår!</span>
	{:else}
		<span> Eventet har avslutats</span>
	{/if}
</div>

<style>
	.countdown {
		font-size: 15px;
		font-weight: 600;
		color: var(--brand-dark);
		margin-block: 12px;
	}
</style>
