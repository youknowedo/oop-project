<!--
@component
The tags and the menu sit over the card's top corners, below its countdown banner. The menu cannot be inside the card's link.
-->

<script lang="ts">
	import { page } from '$app/state';
	import Check from '@lucide/svelte/icons/check';
	import Clock from '@lucide/svelte/icons/clock';
	import EllipsisVertical from '@lucide/svelte/icons/ellipsis-vertical';
	import { resolve } from '$app/paths';
	import { buttonVariants } from '#lib/components/ui/button/index.ts';
	import * as DropdownMenu from '#lib/components/ui/dropdown-menu/index.ts';
	import { cn } from '#lib/utils.ts';
	import { canEditEvent, canManageEvent, type Registration, type StudentEvent } from '../types';
	import { fromQuery, type ManageList } from '../manage';
	import { alignBanners } from '../align-banners.ts';
	import { currentPath, withNext } from '#lib/return-path.ts';
	import EventCard from './EventCard.svelte';

	/**
	 * The grid of event cards that every list of events uses: the home page, the organizer's
	 * events, all events for admins and a student's sign-ups.
	 */
	let {
		events,
		manage,
		signUps = {}
	}: {
		events: StudentEvent[];
		/**
		 * Says which list this is, for where the pages that change an event lead back to. The
		 * action menu is shown on every event the user can change, in any list.
		 */
		manage?: ManageList;
		/** The user's own sign-ups by event id. They become tags on the cards. */
		signUps?: Record<string, Registration>;
	} = $props();

	const user = $derived(page.data.user);
	const here = $derived(currentPath(page.url));

	const tag =
		'inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[13px] font-semibold';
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
			<EllipsisVertical size={18} />
		</DropdownMenu.Trigger>
		<DropdownMenu.Content align="end" class="min-w-56">
			{#if canEditEvent(event)}
				<DropdownMenu.Item>
					{#snippet child({ props })}
						<a
							{...props}
							href={withNext(resolve('/host/edit/[id]', { id: event.id }) + fromQuery(list), here)}
							>Redigera</a
						>
					{/snippet}
				</DropdownMenu.Item>
			{/if}
			{#if event.status === 'PUBLISHED' && event.registrationStatus !== 'closed'}
				<form
					method="POST"
					action={withNext(`${resolve(`/${manage ?? 'host'}`)}?/closeSignUp`, here)}
				>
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
					<a
						{...props}
						href={withNext(
							resolve('/host/organizers/[id]', { id: event.id }) + fromQuery(list),
							here
						)}>Arrangörer</a
					>
				{/snippet}
			</DropdownMenu.Item>
			{#if canEditEvent(event)}
				<DropdownMenu.Separator />
				<DropdownMenu.Item variant="destructive">
					{#snippet child({ props })}
						<a
							{...props}
							href={withNext(
								resolve('/host/confirm/[id]', { id: event.id }) + fromQuery(list),
								here
							)}>{event.status === 'DRAFT' ? 'Ta bort utkast' : 'Ställ in'}</a
						>
					{/snippet}
				</DropdownMenu.Item>
			{/if}
		</DropdownMenu.Content>
	</DropdownMenu.Root>
{/snippet}

<div class="grid grid-cols-1 gap-5 lg:grid-cols-2 xl:grid-cols-3" {@attach alignBanners()}>
	{#each events as event (event.id)}
		{@const signUp = signUps[event.id]}
		<div class="relative grid min-w-0 grid-rows-[1fr]">
			<EventCard {event} list={manage} />
			<div
				class="pointer-events-none absolute top-[calc(var(--banner,0px)+--spacing(2))] left-2 z-10 flex flex-wrap gap-2"
			>
				{#if signUp?.status === 'ATTENDING'}
					<span class={cn(tag, brandTag)}><Check size={16} />Du har en plats</span>
				{:else if signUp?.status === 'QUEUED'}
					<span class={cn(tag, quietTag)}
						><Clock size={16} />I kön · plats {signUp.queuePosition}</span
					>
				{/if}
				{#if event.status === 'DRAFT'}<span class={cn(tag, quietTag)}>Utkast</span>{/if}
			</div>
			{#if canManageEvent(event, user)}
				{@render actions(event, manage ?? (user?.role === 'ADMIN' ? 'admin' : 'host'))}
			{/if}
		</div>
	{/each}
</div>
