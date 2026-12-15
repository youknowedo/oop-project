<script lang="ts">
	import Icon from '#lib/components/ui/Icon.svelte';
	import { resolve } from '$app/paths';
	import { buttonVariants } from '#lib/components/ui/button/index.ts';
	import * as DropdownMenu from '#lib/components/ui/dropdown-menu/index.ts';
	import { cn } from '#lib/utils.ts';
	import { canEditEvent, type Registration, type StudentEvent } from '../types';
	import { fromQuery, type ManageList } from '../manage';
	import { alignBanners } from '../align-banners.ts';
	import EventCard from './EventCard.svelte';

	// The grid of event cards that every list of events uses: the home page, the organizer's
	// events, all events for admins and a student's sign-ups.
	let {
		events,
		manage,
		signUps = {}
	}: {
		events: StudentEvent[];
		// Adds the buttons for changing the events, and says which list this is.
		manage?: ManageList;
		// The user's own sign-ups by event id. They become tags above the cards.
		signUps?: Record<string, Registration>;
	} = $props();

	const tag =
		'mb-2 inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[13px] font-semibold';
	const brandTag = 'border-(--brand-border) bg-(--brand-soft) text-(--brand-dark)';
	const quietTag = 'border-(--ui-border) bg-(--ui-background) text-(--ui-muted)';
</script>

{#snippet actions(event: StudentEvent, list: ManageList)}
	<DropdownMenu.Root>
		<DropdownMenu.Trigger
			class={cn(
				buttonVariants({ variant: 'outline', size: 'icon' }),
				'absolute top-[calc(var(--banner,0px)+--spacing(2))] right-2 z-10 bg-card'
			)}
			aria-label={`Åtgärder för ${event.title}`}
		>
			<Icon name="ellipsis-vertical" size={18} />
		</DropdownMenu.Trigger>
		<DropdownMenu.Content align="end" class="min-w-56">
			{#if canEditEvent(event)}
				<DropdownMenu.Item>
					{#snippet child({ props })}
						<a {...props} href={resolve('/host/redigera/[id]', { id: event.id }) + fromQuery(list)}
							>Redigera</a
						>
					{/snippet}
				</DropdownMenu.Item>
			{/if}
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
			<DropdownMenu.Item>
				{#snippet child({ props })}
					<a {...props} href={resolve('/host/arrangorer/[id]', { id: event.id }) + fromQuery(list)}
						>Arrangörer</a
					>
				{/snippet}
			</DropdownMenu.Item>
			{#if canEditEvent(event)}
				<DropdownMenu.Separator />
				<DropdownMenu.Item variant="destructive">
					{#snippet child({ props })}
						<a {...props} href={resolve('/host/bekrafta/[id]', { id: event.id }) + fromQuery(list)}
							>{event.status === 'DRAFT' ? 'Ta bort utkast' : 'Ställ in'}</a
						>
					{/snippet}
				</DropdownMenu.Item>
			{/if}
		</DropdownMenu.Content>
	</DropdownMenu.Root>
{/snippet}

<!-- Every item spans two rows of the grid, one for the tags and one for the card. The rows are shared
	with the other items in the row (subgrid), so a tag on one card keeps the cards side by side. -->
<div
	class="grid grid-cols-1 gap-x-5 lg:grid-cols-2 xl:grid-cols-3"
	{@attach alignBanners('.card-slot')}
>
	{#each events as event (event.id)}
		{@const signUp = signUps[event.id]}
		<div class="row-span-2 mb-5 grid min-w-0 grid-rows-subgrid">
			<div class="flex flex-wrap gap-x-2">
				{#if signUp?.status === 'ATTENDING'}
					<span class={cn(tag, brandTag)}><Icon name="check" size={16} />Du har en plats</span>
				{:else if signUp?.status === 'QUEUED'}
					<span class={cn(tag, quietTag)}
						><Icon name="clock" size={16} />I kön · plats {signUp.queuePosition}</span
					>
				{/if}
				{#if event.status === 'DRAFT'}<span class={cn(tag, quietTag)}>Utkast</span>{/if}
			</div>
			<!-- The menu sits over the card's top right corner. It cannot be inside the card's link. -->
			<div class="card-slot relative grid min-w-0 grid-rows-[1fr]">
				<EventCard {event} list={manage} />
				{#if manage}{@render actions(event, manage)}{/if}
			</div>
		</div>
	{/each}
</div>
