<script lang="ts">
	import { Badge } from '#lib/components/ui/badge/index.ts';
	import { Button } from '#lib/components/ui/button/index.ts';
	import * as Card from '#lib/components/ui/card/index.ts';
	import { resolve } from '$app/paths';
	import Icon from '#lib/components/ui/Icon.svelte';
	import Countdown from '#lib/features/events/components/Countdown.svelte';
	import EventFacts from '#lib/features/events/components/EventFacts.svelte';
	import { formatDate, formatTime, registrationLabels } from '#lib/features/events/format.ts';
	import type { PageProps } from './$types';
	let { data }: PageProps = $props();
	let event = $derived(data.event);
	let cancelled = $derived(event.status === 'CANCELLED');
</script>

<svelte:head
	><title>{event.title} — commit</title><meta
		name="description"
		content={event.summary}
	/></svelte:head
>

<div class="page-container container">
	<Button variant="link" class="mb-8 h-auto px-0 text-(--ui-muted)" href={`${resolve('/')}#events`}
		><Icon name="arrow-left" size={17} />Alla event</Button
	>
	{#if event.bannerUrl}<img
			class="mb-8 aspect-3/1 w-full rounded-xl object-cover"
			src={event.bannerUrl}
			alt=""
		/>{/if}
	{#if event.status === 'PUBLISHED'}
		<Countdown
			class="mb-6 rounded-lg"
			startsAt={event.startsAt}
			endsAt={event.endsAt}
			signupDeadline={event.registrationDeadline}
		/>
	{/if}
	<div
		class="grid grid-cols-1 items-start gap-8 min-[721px]:grid-cols-[minmax(0,1fr)_330px] min-[901px]:grid-cols-[minmax(0,1fr)_360px] min-[901px]:gap-18"
	>
		<article>
			<div class="mb-5 flex items-center gap-3.5">
				<Badge variant="outline">{event.category}</Badge>
				{#if cancelled}<Badge variant="destructive">Inställt</Badge>{/if}
			</div>
			<h1 class="page-title">{event.title}</h1>
			<p class="page-intro">{event.summary}</p>
			{#if event.description.length}<div class="mt-10">
					<h2 class="mb-4 text-xl tracking-tight">Det här händer</h2>
					{#each event.description as paragraph}<p class="my-3.5 text-[15px] text-(--ui-muted)">
							{paragraph}
						</p>{/each}
				</div>{/if}
			<dl class="mt-7 grid gap-4 border-t pt-5 text-sm">
				{#each [['Arrangör', event.organizer], ['Klädsel', event.dressCode], ...(event.includesFood ? [['Mat', 'Ange matpreferenser när du anmäler dig.']] : [])] as [term, value] (term)}
					<div class="grid grid-cols-[90px_1fr] gap-5">
						<dt class="text-(--ui-muted)">{term}</dt>
						<dd class="m-0">{value}</dd>
					</div>
				{/each}
			</dl>
		</article>
		<aside aria-label="Eventinformation och anmälan">
			<Card.Root class="border-t-3 border-primary">
				<Card.Content class="p-3">
					<EventFacts {event} />
					{#if cancelled}
						<p class="mt-6 text-sm text-destructive">
							<strong>Inställt.</strong> Eventet blir inte av.
						</p>
					{:else}
						<div class="mt-6 flex flex-wrap justify-between gap-2 text-xs">
							<span class={[event.registrationStatus === 'open' && 'text-(--brand-dark)']}
								>{registrationLabels[event.registrationStatus]}</span
							>
							{#if event.registrationStatus === 'open'}<span class="text-(--ui-muted)"
									>{event.spotsLeft} platser kvar</span
								>{/if}
						</div>
						{#if data.registration}
							<Button
								class="mt-4 h-11 w-full"
								href={resolve('/events/[id]/anmalan', { id: event.id })}
								>{data.registration.status === 'ATTENDING' ? 'Du är anmäld' : 'Du står i kö'}
								<Icon name="arrow" size={18} /></Button
							>
						{:else if event.registrationStatus !== 'closed'}
							<Button
								class="mt-4 h-11 w-full"
								href={resolve('/events/[id]/anmalan', { id: event.id })}
								>{event.registrationStatus === 'full' ? 'Ställ dig i kö' : 'Anmäl dig'}
								<Icon name="arrow" size={18} /></Button
							>
						{:else}<Button class="mt-4 h-11 w-full" disabled
								>{registrationLabels[event.registrationStatus]}</Button
							>{/if}
						<p class="mt-3.5 text-[11px] text-(--ui-muted)">
							Sista anmälan: {formatDate(event.registrationDeadline)} kl. {formatTime(
								event.registrationDeadline
							)}.
						</p>
					{/if}
				</Card.Content>
			</Card.Root>
		</aside>
	</div>
</div>
