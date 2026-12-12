<script lang="ts">
	import { resolve } from '$app/paths';
	import EventFilters from '#lib/features/events/components/EventFilters.svelte';
	import EventList from '#lib/features/events/components/EventList.svelte';
	import Icon from '#lib/components/ui/Icon.svelte';
	import type { PageProps } from './$types';
	let { data }: PageProps = $props();
	let canManageEvents = $derived(data.user?.role === 'ORGANIZER' || data.user?.role === 'ADMIN');
</script>

<svelte:head>
	<title>commit — Lite mer studentliv</title>
	<meta
		name="description"
		content="Hitta sittningar, häng och andra event för IT på Chalmers. Upptäck event och anmäl dig."
	/>
</svelte:head>

<div class="container">
	<section
		class="grid grid-cols-[1.2fr_1fr] items-center gap-12 pt-[78px] pb-[74px] max-[900px]:gap-[30px] max-[900px]:py-[60px] max-[720px]:grid-cols-1 max-[720px]:gap-6 max-[720px]:pt-11 max-[720px]:pb-[38px]"
		aria-labelledby="hero-heading"
	>
		<div>
			<h1
				id="hero-heading"
				class="text-[clamp(42px,5.5vw,68px)] leading-[1.07] font-bold tracking-[-0.055em] max-[720px]:text-[52px] max-[440px]:text-[44px]"
			>
				Mindre FOMO.<br />Mer
				<span
					class="relative z-0 whitespace-nowrap after:absolute after:-right-0.5 after:bottom-[3px] after:left-0 after:-z-1 after:h-2.5 after:-rotate-1 after:rounded-[40%_60%_30%_60%] after:bg-(--brand) after:content-['']"
					>studentliv.</span
				>
			</h1>
			<p
				class="mt-[25px] text-base text-(--ui-muted) max-[900px]:text-[15px] max-[720px]:max-w-[380px]"
			>
				Sittningar, spontant häng och allt däremellan.<br class="max-[900px]:hidden" /> Hitta ditt nästa
				event — vi ses där.
			</p>
			<div class="mt-7 flex flex-wrap gap-3">
				{#if canManageEvents}
					<a class="button" href={resolve('/host/skapa')}>
						<Icon name="plus" size={18} /> Lägg upp event
					</a>
					<a class="button button-secondary" href={resolve('/host')}>Mina event</a>
				{/if}
				<a class="button" class:button-secondary={canManageEvents} href="#events">
					Hitta ditt nästa event <Icon name="arrow" size={18} />
				</a>
			</div>
		</div>
		<div
			class="relative w-full max-w-[390px] justify-self-center px-2.5 pt-6 pb-12 max-[720px]:mt-[22px] max-[720px]:mb-[30px] max-[720px]:max-w-[300px] max-[720px]:pb-9"
			aria-hidden="true"
		>
			<svg
				class="absolute -top-5 -right-3 z-10 rotate-12 max-[440px]:right-0"
				width="64"
				height="64"
				viewBox="0 0 64 64"
				fill="var(--color-amber-400)"
				stroke="currentColor"
				stroke-width="2"
				><path
					d="m32 3 3 20 19-10-14 17 20 5-21 3 10 19-17-15-7 19-1-22-20 7 17-14L5 20l22 6Z"
				/></svg
			>
			<div
				class="selection-contrast flex -rotate-5 rounded-[7px] border-[1.5px] border-(--ink) bg-(--brand) shadow-[8px_8px_0_var(--ink)]"
			>
				<div class="flex-1 p-7 max-[900px]:p-[22px]">
					<span class="text-[9px] font-semibold tracking-[0.12em] uppercase">Din biljett till</span>
					<strong
						class="mt-7 mb-[30px] block text-[33px] leading-[1.15] font-semibold tracking-[-0.04em] max-[900px]:text-[27px] max-[720px]:my-5 max-[720px]:text-[28px]"
						>livet efter<br />föreläsningen.</strong
					>
					<span class="flex items-center justify-between gap-2.5 text-[8px] tracking-[0.12em]"
						>GÖTEBORG, SVERIGE <Icon name="arrow-up-right" size={24} /></span
					>
				</div>
				<div
					class="flex w-[55px] flex-col items-center justify-between border-l-[1.5px] border-dashed border-(--ink) px-3.5 py-5 text-[9px] tracking-[0.15em] max-[900px]:w-11 max-[900px]:px-2.5"
				>
					<span class="[writing-mode:vertical-rl]">PLATS FÖR DIG</span>
					<span class="font-bold [writing-mode:vertical-rl]">IT / 001</span>
				</div>
			</div>
			<div
				class="absolute right-2 -bottom-2 flex -rotate-5 items-end gap-1.5 font-[Georgia,serif] text-[19px] italic"
			>
				<svg
					width="46"
					height="41"
					viewBox="0 0 46 41"
					fill="none"
					stroke="currentColor"
					stroke-width="1.5"><path d="M40 35C17 35 5 18 13 5m-8 5 8-5 5 8" /></svg
				><span>Ses i Hubben?</span>
			</div>
		</div>
	</section>

	<section class="events-section" id="events" aria-labelledby="events-heading">
		<div class="section-heading">
			<div>
				<h2 id="events-heading">På gång på IT<span>.</span></h2>
			</div>
		</div>
		<EventFilters
			filters={data.filters}
			error={data.filterError}
			action={`${resolve('/')}#events`}
		/>
		{#if !data.filterError}
			<EventList events={data.events} searching={data.searching} hasMore={data.hasMore} />
		{/if}
	</section>
</div>

<style>
	.events-section {
		padding-block: 34px 64px;
		border-top: 1px solid var(--ui-border);
		scroll-margin-top: 8px;
	}
	.section-heading {
		display: flex;
		justify-content: space-between;
		align-items: flex-end;
		gap: 20px;
		margin-bottom: 28px;
	}
	h2 {
		font-size: 32px;
		font-weight: 650;
		letter-spacing: -0.04em;
		line-height: 1.2;
	}
	.section-heading h2 span {
		color: var(--brand-dark);
	}
	@media (max-width: 440px) {
		.section-heading {
			align-items: flex-start;
			flex-direction: column;
			gap: 14px;
		}
		h2 {
			font-size: 29px;
		}
	}
</style>
