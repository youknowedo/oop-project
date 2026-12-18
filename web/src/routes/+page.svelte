<script lang="ts">
	import { resolve } from '$app/paths';
	import EventFilters from '#lib/features/events/components/EventFilters.svelte';
	import EventList from '#lib/features/events/components/EventList.svelte';
	import ArrowRight from '@lucide/svelte/icons/arrow-right';
	import ArrowUpRight from '@lucide/svelte/icons/arrow-up-right';
	import Container from '#lib/components/layout/Container.svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import type { PageProps } from './$types';
	let { data }: PageProps = $props();
</script>

<svelte:head>
	<title>commit — Lite mer studentliv</title>
	<meta
		name="description"
		content="Hitta sittningar, häng och andra event för IT på Chalmers. Upptäck event och anmäl dig."
	/>
</svelte:head>

<Container>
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
			<Button class="mt-7 h-11 gap-3 px-5" href="#events"
				>Hitta ditt nästa event <ArrowRight size={18} /></Button
			>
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
				class="flex -rotate-5 rounded-[7px] border-[1.5px] border-(--ink) bg-(--brand) shadow-[8px_8px_0_var(--ink)]"
			>
				<div class="flex-1 p-7 max-[900px]:p-[22px]">
					<span class="text-[9px] font-semibold tracking-[0.12em] uppercase">Din biljett till</span>
					<strong
						class="mt-7 mb-[30px] block text-[33px] leading-[1.15] font-semibold tracking-[-0.04em] max-[900px]:text-[27px] max-[720px]:my-5 max-[720px]:text-[28px]"
						>livet efter<br />föreläsningen.</strong
					>
					<span class="flex items-center justify-between gap-2.5 text-[8px] tracking-[0.12em]"
						>GÖTEBORG, SVERIGE <ArrowUpRight size={24} /></span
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

	<section
		class="scroll-mt-2 border-t border-(--ui-border) pt-[34px] pb-16"
		id="events"
		aria-labelledby="events-heading"
	>
		<div
			class="mb-7 flex items-end justify-between gap-5 max-[440px]:flex-col max-[440px]:items-start max-[440px]:gap-3.5"
		>
			<div>
				<h2
					id="events-heading"
					class="text-[32px] leading-[1.2] font-[650] tracking-[-0.04em] max-[440px]:text-[29px]"
				>
					På gång på IT<span class="text-(--brand-dark)">.</span>
				</h2>
			</div>
		</div>
		<EventFilters
			filters={data.filters}
			error={data.filterError}
			action={`${resolve('/')}#events`}
		/>
		{#if !data.filterError}
			<EventList
				events={data.events}
				signUps={data.signUps}
				searching={data.searching}
				hasMore={data.hasMore}
			/>
		{/if}
	</section>
</Container>
