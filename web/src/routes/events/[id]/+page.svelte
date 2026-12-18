<script lang="ts">
	import * as Table from '#lib/components/ui/table/index.ts';
	import { Badge } from '#lib/components/ui/badge/index.ts';
	import { Button, buttonVariants } from '#lib/components/ui/button/index.ts';
	import { Toggle, toggleVariants } from '#lib/components/ui/toggle/index.ts';
	import * as DropdownMenu from '#lib/components/ui/dropdown-menu/index.ts';
	import { cn } from '#lib/utils.ts';
	import { enhance } from '$app/forms';
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import ParticipantTable from '#lib/features/events/components/ParticipantTable.svelte';
	import { canEditEvent } from '#lib/features/events/types.ts';
	import { fromQuery } from '#lib/features/events/manage.ts';
	import ArrowRight from '@lucide/svelte/icons/arrow-right';
	import ArrowLeft from '@lucide/svelte/icons/arrow-left';
	import Bell from '@lucide/svelte/icons/bell';
	import BellRing from '@lucide/svelte/icons/bell-ring';
	import Check from '@lucide/svelte/icons/check';
	import Clock from '@lucide/svelte/icons/clock';
	import EllipsisVertical from '@lucide/svelte/icons/ellipsis-vertical';
	import MapPin from '@lucide/svelte/icons/map-pin';
	import ScanQrCode from '@lucide/svelte/icons/scan-qr-code';
	import Shirt from '@lucide/svelte/icons/shirt';
	import Ticket from '@lucide/svelte/icons/ticket';
	import User from '@lucide/svelte/icons/user';
	import Utensils from '@lucide/svelte/icons/utensils';
	import Countdown from '#lib/features/events/components/Countdown.svelte';
	import {
		formatDate,
		formatDay,
		formatMonth,
		formatPriceRange,
		formatTime,
		registrationLabels
	} from '#lib/features/events/format.ts';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import PageIntro from '#lib/components/layout/PageIntro.svelte';
	import { currentPath, withNext } from '#lib/return-path.ts';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	let event = $derived(data.event);
	let reminder = $derived(data.reminder ?? false);
	let savingReminder = $state(false);
	let here = $derived(currentPath(page.url));
	let cancelled = $derived(event.status === 'CANCELLED');
	// People can leave until the event starts.
	let canLeave = $derived(Date.parse(event.startsAt) > Date.now());
	// Check-in opens an hour before the start. Mirrors Event.checkIn in the server's model.
	let takesAttendance = $derived(
		(event.status === 'PUBLISHED' || event.status === 'FINISHED') &&
			Date.parse(event.startsAt) - 60 * 60 * 1000 <= Date.now()
	);
	let confirmingNoShows = $state(false);
</script>

<svelte:head
	><title>{event.title} — commit</title><meta
		name="description"
		content={event.summary}
	/></svelte:head
>

<Container page>
	<Button variant="link" class="mb-8 h-auto px-0 text-(--ui-muted)" href={`${resolve('/')}#events`}
		><ArrowLeft size={17} />Alla event</Button
	>
	<!-- An event without a banner gets the same placeholder as its card. The countdown, when there is
	one, is joined to the bottom of the banner. -->
	<div class="mb-8 overflow-hidden rounded-xl border">
		{#if event.bannerUrl}
			<img class="aspect-3/1 w-full object-cover" src={event.bannerUrl} alt="" />
		{:else}
			<div
				class="flex aspect-3/1 w-full items-center justify-center bg-muted text-muted-foreground"
				aria-hidden="true"
			>
				<Ticket size={40} />
			</div>
		{/if}
		{#if event.status === 'PUBLISHED'}
			<Countdown
				class="border-t border-b-0"
				startsAt={event.startsAt}
				endsAt={event.endsAt}
				signupOpens={event.registrationOpens}
				signupDeadline={event.registrationDeadline}
			/>
		{/if}
	</div>
	<div class="grid grid-cols-1 items-start gap-8">
		<article>
			<div class="mb-5 flex items-center gap-3.5">
				<Badge variant="outline">{event.category}</Badge>
				{#if cancelled}<Badge variant="destructive">Inställt</Badge>{/if}
				{#if data.registration}
					<Badge variant="secondary">
						<Check size={14} />
						{data.registration.status === 'ATTENDING'
							? 'Du är anmäld'
							: `Du står i kön${data.registration.queuePosition ? `, plats ${data.registration.queuePosition}` : ''}`}
					</Badge>
				{/if}
			</div>
			<div class="flex items-center gap-4">
				<time
					class="grid w-[72px] shrink-0 gap-px rounded-md border border-(--brand-border) bg-(--brand-soft) px-1 pt-2.5 pb-2 text-center"
					datetime={event.startsAt}
				>
					<strong class="text-[34px] leading-none font-semibold tracking-tight"
						>{formatDay(event.startsAt)}</strong
					>
					<span class="text-xs tracking-widest uppercase">{formatMonth(event.startsAt)}</span>
				</time>
				<PageTitle>{event.title}</PageTitle>
			</div>
			<PageIntro>{event.summary}</PageIntro>
			<div class="mt-6 flex flex-wrap gap-x-6 gap-y-2.5 text-[15px]">
				<p class="flex items-center gap-2.5"><User size={18} />{event.organizer}</p>
				<p class="flex items-center gap-2.5">
					<Clock size={18} />{formatTime(event.startsAt)}–{formatTime(event.endsAt)}
				</p>
				<p class="flex items-center gap-2.5"><MapPin size={18} />{event.location}</p>
				<p class="flex items-center gap-2.5">
					<Ticket size={18} />{formatPriceRange(event.price, event.ticketOptions)}
				</p>
				{#if event.dressCode.trim()}<p class="flex items-center gap-2.5">
						<Shirt size={18} />{event.dressCode}
					</p>{/if}
				{#if event.includesFood}<p class="flex items-center gap-2.5">
						<Utensils size={18} />Mat ingår
					</p>{/if}
			</div>
			{#if cancelled}
				<p class="mt-6 text-sm text-destructive">
					<strong>Inställt.</strong> Eventet blir inte av.
				</p>
			{:else}
				<div class="mt-6 flex flex-wrap items-center gap-x-5 gap-y-3">
					{#if data.registration}
						<!-- Leaving goes through the sign-up page's cancel action, which brings you back here. -->
						{#if canLeave}
							<form
								method="POST"
								action={resolve('/events/[id]/signup', { id: event.id }) + '?/cancel'}
							>
								<Button type="submit" variant="outline" class="h-11 text-destructive"
									>{data.registration.status === 'ATTENDING' ? 'Avanmäl mig' : 'Lämna kön'}</Button
								>
							</form>
						{/if}
					{:else if event.registrationStatus === 'upcoming'}
						{#if data.user}
							<form
								method="POST"
								action="?/reminder"
								use:enhance={() => {
									savingReminder = true;
									return async ({ update }) => {
										try {
											await update({ reset: false });
										} finally {
											reminder = data.reminder ?? false;
											savingReminder = false;
										}
									};
								}}
							>
								<input type="hidden" name="enabled" value={String(!data.reminder)} />
								<Toggle
									type="submit"
									variant="outline"
									class="size-11"
									bind:pressed={reminder}
									disabled={savingReminder}
									aria-label="Mejla mig när anmälan öppnar"
									title={reminder ? 'Ta bort påminnelsen' : 'Mejla mig när anmälan öppnar'}
								>
									{#if reminder}<BellRing class="size-5" aria-hidden="true" />{:else}<Bell
											class="size-5"
											aria-hidden="true"
										/>{/if}
								</Toggle>
								{#if form && 'reminderError' in form}<p
										role="alert"
										class="text-sm text-destructive"
									>
										{form.reminderError}
									</p>{/if}
							</form>
						{:else}
							<a
								class={cn(toggleVariants({ variant: 'outline' }), 'size-11')}
								href={withNext(resolve('/login'), here)}
								aria-label="Logga in för att få en påminnelse"
								title="Logga in för att få en påminnelse"
							>
								<Bell class="size-5" aria-hidden="true" />
							</a>
						{/if}
					{:else if event.registrationStatus === 'open' || event.registrationStatus === 'full'}
						<Button class="h-11" href={resolve('/events/[id]/signup', { id: event.id })}
							>{event.registrationStatus === 'full' ? 'Ställ dig i kö' : 'Anmäl dig'}
							<ArrowRight size={18} /></Button
						>
					{:else if event.registrationStatus === 'closed'}<Button class="h-11" disabled
							>{registrationLabels[event.registrationStatus]}</Button
						>{/if}
					{#if data.canManage && canEditEvent(event)}
						<Button
							variant="outline"
							class="h-11"
							href={withNext(
								resolve('/host/edit/[id]', { id: event.id }) +
									fromQuery(data.user?.role === 'ADMIN' ? 'admin' : 'host'),
								here
							)}>Redigera event</Button
						>
					{/if}
					{#if data.canManage}
						{@const list = data.user?.role === 'ADMIN' ? 'admin' : 'host'}
						<DropdownMenu.Root>
							<DropdownMenu.Trigger
								class={cn(buttonVariants({ variant: 'outline', size: 'icon' }), 'size-11')}
								aria-label="Fler åtgärder"
							>
								<EllipsisVertical size={18} />
							</DropdownMenu.Trigger>
							<DropdownMenu.Content align="start" class="min-w-56">
								{#if event.status === 'PUBLISHED' && event.registrationStatus !== 'closed'}
									<form method="POST" action="?/closeSignUp" use:enhance>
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
					{/if}
					<div class="text-xs text-(--ui-muted)">
						{#if event.registrationStatus === 'upcoming' && event.registrationOpens}
							<p>
								Anmälan öppnar: {formatDate(event.registrationOpens)} kl. {formatTime(
									event.registrationOpens
								)}.
							</p>
						{:else}
							<p class={[event.registrationStatus === 'open' && 'text-(--brand-dark)']}>
								{registrationLabels[
									event.registrationStatus
								]}{#if event.registrationStatus === 'open' && event.spotsLeft !== null}<span
										class="ml-1 text-(--ui-muted)"
									>
										· {event.spotsLeft} platser kvar</span
									>{/if}
							</p>
							<p>
								Sista anmälan: {formatDate(event.registrationDeadline)} kl. {formatTime(
									event.registrationDeadline
								)}.
							</p>
						{/if}
					</div>
				</div>
			{/if}
			{#if event.paymentInstructions}<div class="mt-10">
					<h2 class="mb-4 text-xl tracking-tight">Så betalar du</h2>
					<p class="my-3.5 text-[15px] whitespace-pre-line text-(--ui-muted)">
						{event.paymentInstructions}
					</p>
				</div>{/if}
			{#if event.description.length}<div class="mt-10">
					<h2 class="mb-4 text-xl tracking-tight">Det här händer</h2>
					{#each event.description as paragraph}<p class="my-3.5 text-[15px] text-(--ui-muted)">
							{paragraph}
						</p>{/each}
				</div>{/if}
		</article>
		{#if data.participants}
			<section aria-labelledby="participants-heading">
				<h2 id="participants-heading" class="text-xl tracking-tight">Deltagare</h2>
				<p class="mt-1 mb-4 text-sm text-(--ui-muted)">
					{data.participants.length} av {event.capacity} platser
				</p>
				{#if data.participants.length}
					<div class="overflow-hidden rounded-lg border bg-background">
						<Table.Root>
							<Table.Header class="bg-muted">
								<Table.Row><Table.Head class="bg-muted px-3">Nick</Table.Head></Table.Row>
							</Table.Header>
							<Table.Body>
								{#each data.participants as participant}
									<Table.Row>
										<Table.Cell class="bg-background px-3">
											{#if !participant.nick}<span class="text-(--ui-muted)">Dold</span
												>{:else}{participant.nick}{/if}
										</Table.Cell>
									</Table.Row>
								{/each}
							</Table.Body>
						</Table.Root>
					</div>
				{:else}
					<p class="text-sm text-(--ui-muted)">Inga deltagare än.</p>
				{/if}
			</section>
		{/if}
		{#if data.signUps}
			{@const { attendees, noShows, queue, questions } = data.signUps}
			{@const people = [...attendees, ...noShows.map((person) => ({ ...person, noShow: true }))]}
			{@const here = attendees.filter((person) => person.checkedIn).length}
			<section id="anmalda" class="grid scroll-mt-6 gap-8">
				<div class="min-w-0">
					<div class="flex flex-wrap items-center justify-between gap-2">
						<h2 class="text-xl tracking-tight">Deltagare</h2>
						{#if takesAttendance && event.status === 'PUBLISHED'}
							<Button
								size="sm"
								class="ml-auto"
								href={resolve('/events/[id]/checkin', { id: event.id })}
								><ScanQrCode />Skanna</Button
							>
						{/if}
						<!-- Attendees and queue, for a spreadsheet. The file name comes from the server. -->
						<Button variant="outline" size="sm" href={data.signUpsCsvUrl} download
							>Exportera som CSV</Button
						>
					</div>
					<p class="mt-1 mb-4 text-sm text-(--ui-muted)">
						{#if takesAttendance}{here} av {people.length} här{:else if event.capacity === null}{attendees.length}
							anmälda{:else}{attendees.length} av {event.capacity} platser{/if}
					</p>
					{#if people.length}
						{#key takesAttendance}
							<ParticipantTable
								{people}
								{questions}
								sortable
								eventId={event.id}
								paymentStatus
								removable
								attendance={takesAttendance}
								finished={event.status === 'FINISHED'}
								price={event.price}
							/>
						{/key}
						{#if event.status === 'FINISHED' && attendees.length > here}
							<div class="mt-4">
								{#if confirmingNoShows}
									<p class="mb-3 text-sm">
										Alla som inte är incheckade markeras som uteblivna, vilket påverkar deras plats
										i framtida köer.
									</p>
									<form
										class="flex flex-wrap gap-2"
										method="POST"
										action="?/markRemainingNoShow"
										use:enhance={() =>
											async ({ update }) => {
												await update();
												confirmingNoShows = false;
											}}
									>
										<Button type="submit" variant="destructive"
											>Markera {attendees.length - here} som uteblivna</Button
										>
										<Button
											type="button"
											variant="outline"
											onclick={() => (confirmingNoShows = false)}>Avbryt</Button
										>
									</form>
								{:else}
									<Button
										variant="outline"
										disabled={!here}
										onclick={() => (confirmingNoShows = true)}
										>Markera {attendees.length - here} som uteblivna</Button
									>
									{#if !here}
										<p class="mt-2 text-xs text-(--ui-muted)">
											Checka in de som var där först, annars markeras alla.
										</p>
									{/if}
								{/if}
							</div>
						{/if}
					{:else}
						<p class="text-sm text-(--ui-muted)">Inga deltagare.</p>
					{/if}
				</div>
				<div class="min-w-0">
					<h2 class="text-xl tracking-tight">Kö</h2>
					<p class="mt-1 mb-4 text-sm text-(--ui-muted)">
						{queue.length} i kön{#if queue.length && canEditEvent(event)}. Den som står först får
							nästa lediga plats.{/if}
					</p>
					{#if queue.length}
						<ParticipantTable
							people={queue}
							{questions}
							numbered
							removable
							list="queue"
							eventId={event.id}
						/>
					{:else}
						<p class="text-sm text-(--ui-muted)">Ingen står i kö.</p>
					{/if}
				</div>
			</section>
		{/if}
	</div>
</Container>
