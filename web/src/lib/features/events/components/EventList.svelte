<script lang="ts">
	import * as Card from '#lib/components/ui/card/index.ts';
	import Icon from '#lib/components/ui/Icon.svelte';
	import { resolve } from '$app/paths';
	import EventCard from './EventCard.svelte';
	import { page } from '$app/state';
	import { Button, buttonVariants } from '#lib/components/ui/button/index.ts';
	import * as DropdownMenu from '#lib/components/ui/dropdown-menu/index.ts';
	import { cn } from '#lib/utils.ts';
	import { canEditEvent, type StudentEvent } from '../types';
	import { fromQuery, type ManageList } from '../manage';

	let {
		events,
		hasMore,
		manage,
		searching = false
	}: {
		events: StudentEvent[];
		hasMore: boolean;
		// Adds the buttons for changing the events, and says which list this is.
		manage?: ManageList;
		searching?: boolean;
	} = $props();

	// The first page comes with the page itself. Both start over when a new search arrives.
	let shown = $derived(events);
	let more = $derived(hasMore);
	let loading = $state(false);
	let failed = $state(false);

	async function loadMore() {
		const search = events;
		const params = new URLSearchParams(page.url.search);
		params.set('offset', String(shown.length));
		if (manage) params.set(manage, 'true');
		loading = true;
		failed = false;
		try {
			const response = await fetch(`${resolve('/event-pages')}?${params}`);
			if (!response.ok) throw new Error(`Loading events failed: ${response.status}`);
			const next: { events: StudentEvent[]; hasMore: boolean } = await response.json();
			// The answer belongs to an old search if a new one has arrived meanwhile.
			if (search !== events) return;
			// Events that were added since can push one that is already shown onto the next page.
			const ids = new Set(shown.map((event) => event.id));
			shown = [...shown, ...next.events.filter((event) => !ids.has(event.id))];
			more = next.hasMore;
		} catch {
			failed = true;
		} finally {
			loading = false;
		}
	}

	// Cards in a row are equally tall, but a card without a countdown banner must not grow into the
	// banner's height. CSS cannot tell which cards share a row, so that is measured here.
	function skipBannerHeight(grid: HTMLElement) {
		function align() {
			const cards = [...grid.children] as HTMLElement[];
			for (const card of cards) card.style.marginTop = '';

			const bannerHeights = new Map<number, number>();
			for (const card of cards) {
				const banner = card.querySelector<HTMLElement>('.countdown');
				if (banner) bannerHeights.set(card.offsetTop, banner.offsetHeight);
			}

			// Read every position before changing any, since a margin moves the rows below.
			const margins = cards.map((card) =>
				card.querySelector('.countdown') ? 0 : (bannerHeights.get(card.offsetTop) ?? 0)
			);
			cards.forEach((card, i) => {
				if (margins[i]) card.style.marginTop = `${margins[i]}px`;
			});
		}

		// Runs again when the window is resized, and when cards or banners come and go.
		const resizes = new ResizeObserver(align);
		resizes.observe(grid);
		const changes = new MutationObserver(align);
		changes.observe(grid, { childList: true, subtree: true });

		return () => {
			resizes.disconnect();
			changes.disconnect();
		};
	}
</script>

{#if shown.length}
	<div
		class="grid grid-cols-1 gap-5 min-[721px]:grid-cols-2 min-[981px]:grid-cols-3"
		{@attach skipBannerHeight}
	>
		{#each shown as event (event.id)}
			{#if manage}
				<!-- The menu sits over the card's top right corner. It cannot be inside the card's link. -->
				<div class="relative grid min-w-0 grid-rows-[1fr]">
					<EventCard {event} list={manage} />
					<DropdownMenu.Root>
						<DropdownMenu.Trigger
							class={cn(
								buttonVariants({ variant: 'outline', size: 'icon' }),
								'absolute top-2 right-2 z-10 bg-card'
							)}
							aria-label={`Åtgärder för ${event.title}`}
						>
							<Icon name="ellipsis-vertical" size={18} />
						</DropdownMenu.Trigger>
						<DropdownMenu.Content align="end" class="min-w-56">
							<!-- Nobody can sign up for a draft. -->
							{#if event.status !== 'DRAFT'}
								<DropdownMenu.Item>
									{#snippet child({ props })}
										<a
											{...props}
											href={resolve('/host/anmalda/[id]', { id: event.id }) + fromQuery(manage)}
											>Visa anmälda</a
										>
									{/snippet}
								</DropdownMenu.Item>
							{/if}
							<DropdownMenu.Item>
								{#snippet child({ props })}
									<a
										{...props}
										href={resolve('/host/arrangorer/[id]', { id: event.id }) + fromQuery(manage)}
										>Arrangörer</a
									>
								{/snippet}
							</DropdownMenu.Item>
							{#if event.status === 'PUBLISHED' && event.registrationStatus !== 'closed'}
								<form method="POST" action="?/closeSignUp">
									<input type="hidden" name="id" value={event.id} />
									<DropdownMenu.Item class="w-full">
										{#snippet child({ props })}
											<button {...props} type="submit">Stäng anmälan</button>
										{/snippet}
									</DropdownMenu.Item>
								</form>
							{/if}
							{#if canEditEvent(event)}
								<DropdownMenu.Item>
									{#snippet child({ props })}
										<a
											{...props}
											href={resolve('/host/redigera/[id]', { id: event.id }) + fromQuery(manage)}
											>Redigera</a
										>
									{/snippet}
								</DropdownMenu.Item>
								<DropdownMenu.Item>
									{#snippet child({ props })}
										<a
											{...props}
											href={resolve('/host/bekrafta/[id]', { id: event.id }) + fromQuery(manage)}
											>{event.status === 'DRAFT' ? 'Ta bort utkast' : 'Ställ in'}</a
										>
									{/snippet}
								</DropdownMenu.Item>
							{/if}
						</DropdownMenu.Content>
					</DropdownMenu.Root>
				</div>
			{:else}
				<EventCard {event} />
			{/if}
		{/each}
	</div>
{:else}
	<Card.Root class="border border-dashed bg-transparent ring-0">
		<Card.Content class="grid justify-items-center gap-2 px-6 py-10 text-center">
			<Icon name={searching ? 'search' : 'calendar'} size={28} />
			<h3 class="text-base">
				{searching ? 'Inga event matchar din sökning.' : 'Lite tomt här just nu.'}
			</h3>
			<p class="text-(--ui-muted)">
				{searching ? 'Prova en annan sökning eller rensa filtren.' : 'Det finns inga event ännu.'}
			</p>
		</Card.Content>
	</Card.Root>
{/if}
{#if more}
	<div class="mt-6 grid justify-items-center gap-2">
		<Button variant="outline" size="lg" class="h-11 px-5" disabled={loading} onclick={loadMore}>
			{loading ? 'Laddar…' : 'Ladda fler'}
		</Button>
		{#if failed}<p role="alert">Kunde inte ladda fler event. Försök igen.</p>{/if}
	</div>
{/if}
<p class="mt-5 text-xs text-(--ui-muted)" aria-live="polite">
	Visar {shown.length} event
</p>
