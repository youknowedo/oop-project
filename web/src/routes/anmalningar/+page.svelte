<script lang="ts">
	import { resolve } from '$app/paths';
	import EventCard from '#lib/features/events/components/EventCard.svelte';
	import Icon from '#lib/components/ui/Icon.svelte';
	import { alignBanners } from '#lib/features/events/align-banners.ts';
	import type { MySignUp } from '#lib/features/events/types.ts';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();

	function statusLabel({ registration }: MySignUp) {
		return registration.status === 'ATTENDING'
			? 'Du har en plats'
			: `I kön · plats ${registration.queuePosition}`;
	}
</script>

<svelte:head><title>Mina anmälningar — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="signups-heading">
	<header>
		<h1 class="page-title" id="signups-heading">Mina anmälningar</h1>
	</header>

	{#if data.upcoming.length === 0 && data.past.length === 0}
		<div class="empty-state">
			<Icon name="ticket" size={28} />
			<h2>Inga anmälningar ännu.</h2>
			<p>När du anmäler dig till ett event dyker det upp här.</p>
			<a class="button" href={`${resolve('/')}#events`}
				>Hitta event <Icon name="arrow" size={18} /></a
			>
		</div>
	{:else}
		<h2 class="section-heading">Kommande</h2>
		{#if data.upcoming.length}
			<div class="signup-grid" {@attach alignBanners('a')}>
				{#each data.upcoming as signUp (signUp.event.id)}
					<div class="signup">
						<p class="signup-status" class:queued={signUp.registration.status === 'QUEUED'}>
							<Icon name={signUp.registration.status === 'QUEUED' ? 'clock' : 'check'} size={16} />
							{statusLabel(signUp)}
						</p>
						<EventCard event={signUp.event} />
					</div>
				{/each}
			</div>
		{:else}
			<p class="panel">
				Du har inga kommande event. <a href={`${resolve('/')}#events`}>Hitta något kul</a>.
			</p>
		{/if}

		{#if data.past.length}
			<h2 class="section-heading">Tidigare</h2>
			<div class="signup-grid past" {@attach alignBanners('a')}>
				{#each data.past as signUp (signUp.event.id)}
					<EventCard event={signUp.event} />
				{/each}
			</div>
		{/if}
	{/if}
</section>

<style>
	header {
		margin-bottom: 32px;
	}
	.section-heading {
		margin: 0 0 16px;
		font-size: 20px;
	}
	.section-heading:not(:first-of-type) {
		margin-top: 48px;
	}
	.signup-grid {
		display: grid;
		grid-template-columns: repeat(3, minmax(0, 1fr));
		gap: 20px;
	}
	.signup {
		display: grid;
		grid-template-rows: auto 1fr;
		gap: 8px;
	}
	.signup-status {
		display: inline-flex;
		align-items: center;
		gap: 6px;
		justify-self: start;
		margin: 0;
		padding: 5px 10px;
		border: 1px solid var(--brand-border);
		border-radius: 999px;
		background: var(--brand-soft);
		color: var(--brand-dark);
		font-size: 13px;
		font-weight: 600;
	}
	.signup-status.queued {
		border-color: var(--ui-border);
		background: var(--ui-background);
		color: var(--ui-muted);
	}
	.past {
		opacity: 0.75;
	}
	.empty-state {
		display: grid;
		justify-items: center;
		text-align: center;
		padding: 56px 24px;
		border: 1px dashed var(--ui-border);
		border-radius: var(--ui-radius);
	}
	.empty-state h2 {
		margin: 12px 0 8px;
		font-size: 20px;
	}
	.empty-state p {
		color: var(--ui-muted);
		margin-bottom: 20px;
	}
	@media (max-width: 980px) {
		.signup-grid {
			grid-template-columns: repeat(2, minmax(0, 1fr));
		}
	}
	@media (max-width: 560px) {
		.signup-grid {
			grid-template-columns: 1fr;
		}
	}
</style>
