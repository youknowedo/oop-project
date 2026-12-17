<script lang="ts">
	import * as Card from '#lib/components/ui/card/index.ts';
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import Clock from '@lucide/svelte/icons/clock';
	import MapPin from '@lucide/svelte/icons/map-pin';
	import Ticket from '@lucide/svelte/icons/ticket';
	import Countdown from './Countdown.svelte';
	import {
		formatDay,
		formatMonth,
		formatTime,
		formatPriceRange,
		registrationLabels
	} from '../format';
	import { currentPath, withNext } from '#lib/return-path.ts';
	import type { StudentEvent } from '../types';
	import { fromQuery, type ManageList } from '../manage';
	/** list is where the edit page of a draft leads back to. */
	let { event, list = 'host' }: { event: StudentEvent; list?: ManageList } = $props();
</script>

<a
	id={`event-${event.id}`}
	class="block min-w-0 rounded-xl no-underline target:outline-2 target:outline-offset-3 target:outline-(--brand-dark)"
	href={event.status === 'DRAFT'
		? withNext(
				resolve('/host/edit/[id]', { id: event.id }) + fromQuery(list),
				currentPath(page.url)
			)
		: resolve('/events/[id]', { id: event.id })}
>
	<Card.Root class="h-full gap-0 py-0 wrap-anywhere transition-shadow hover:ring-foreground">
		{#if event.status === 'PUBLISHED'}
			<Countdown
				startsAt={event.startsAt}
				endsAt={event.endsAt}
				signupOpens={event.registrationOpens}
				signupDeadline={event.registrationDeadline}
			/>
		{/if}
		{#if event.bannerUrl}<img
				class="aspect-3/1 w-full border-b object-cover"
				src={event.bannerUrl}
				alt=""
				loading="lazy"
			/>{:else}<div
				class="flex aspect-3/1 w-full items-center justify-center border-b bg-muted text-muted-foreground"
				aria-hidden="true"
			>
				<Ticket size={40} />
			</div>{/if}
		<Card.Content class="flex flex-1 flex-col p-6">
			<div class="mb-5 flex items-center gap-4">
				<time
					class="grid w-[58px] shrink-0 gap-px rounded-md border border-(--brand-border) bg-(--brand-soft) px-1 pt-2 pb-1.5 text-center"
					datetime={event.startsAt}
				>
					<strong class="text-[26px] leading-none font-semibold tracking-tight"
						>{formatDay(event.startsAt)}</strong
					>
					<span class="text-[11px] tracking-widest uppercase">{formatMonth(event.startsAt)}</span>
				</time>
				<div class="min-w-0 flex-1">
					<h3 class="mb-1 truncate text-[22px] leading-tight tracking-tight">{event.title}</h3>
					<p class="truncate text-[15px] leading-[22px] text-(--ui-muted)">{event.organizer}</p>
				</div>
			</div>
			<p class="mb-5 line-clamp-3 text-sm text-(--ui-muted)">{event.summary}</p>

			<div class="mt-auto flex flex-wrap items-center gap-4 text-xs text-(--ui-muted)">
				<span class="inline-flex items-center gap-1.5"
					><Clock size={15} />{formatTime(event.startsAt)}</span
				>
				<span class="inline-flex items-center gap-1.5"><MapPin size={15} />{event.location}</span>
				<span class="font-semibold whitespace-nowrap text-(--ink)"
					>{formatPriceRange(event.price, event.ticketOptions)}</span
				>
				{#if event.status === 'CANCELLED'}
					<span class="ml-auto font-semibold text-destructive">Inställt</span>
				{:else if event.registrationStatus !== 'upcoming'}
					<span
						class={[
							'ml-auto whitespace-nowrap',
							event.registrationStatus === 'open' && 'text-(--brand-dark)'
						]}
					>
						{event.registrationStatus === 'open' && event.capacity !== null
							? `${event.spotsLeft}/${event.capacity} platser`
							: registrationLabels[event.registrationStatus]}
					</span>
				{/if}
			</div>
		</Card.Content>
	</Card.Root>
</a>
