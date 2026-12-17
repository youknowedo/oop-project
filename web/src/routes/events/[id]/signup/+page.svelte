<script lang="ts">
	import { Button } from '#lib/components/ui/button/index.ts';
	import * as Card from '#lib/components/ui/card/index.ts';
	import SignUpQuestions from '#lib/features/events/components/SignUpQuestions.svelte';
	import FoodPreferences from '#lib/features/users/components/FoodPreferences.svelte';
	import * as RadioGroup from '#lib/components/ui/radio-group/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import { Checkbox } from '#lib/components/ui/checkbox/index.ts';
	import { enhance } from '$app/forms';
	import { resolve } from '$app/paths';
	import ArrowRight from '@lucide/svelte/icons/arrow-right';
	import ArrowLeft from '@lucide/svelte/icons/arrow-left';
	import Calendar from '@lucide/svelte/icons/calendar';
	import Check from '@lucide/svelte/icons/check';
	import MapPin from '@lucide/svelte/icons/map-pin';
	import Ticket from '@lucide/svelte/icons/ticket';
	import User from '@lucide/svelte/icons/user';
	import {
		formatShortDate,
		formatPrice,
		formatPriceRange,
		formatTime,
		registrationLabels,
		swishLink
	} from '#lib/features/events/format.ts';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import PageIntro from '#lib/components/layout/PageIntro.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	let event = $derived(data.event);
	let registration = $derived(data.registration);
	let full = $derived(event.registrationStatus === 'full');
	let submitting = $state(false);
	// The ticket the guest chose, or the event's single price.
	let amountToPay = $derived(registration?.ticket?.price ?? event.price);
	// Whether the form has anything besides the button, which then gets a panel of its own.
	let boxed = $derived(
		event.includesFood || event.questions.length > 0 || event.ticketOptions.length > 0
	);

	function submit() {
		submitting = true;
		return async ({ update }: { update: () => Promise<void> }) => {
			try {
				await update();
			} finally {
				submitting = false;
			}
		};
	}
</script>

<svelte:head
	><title>Anmälan till {event.title} — commit</title><meta
		name="description"
		content={`Anmäl dig till ${event.title}.`}
	/></svelte:head
>

<Container page narrow>
	<Button
		variant="link"
		class="mb-8 h-auto px-0 text-(--ui-muted)"
		href={resolve('/events/[id]', { id: event.id })}
		><ArrowLeft size={17} />Tillbaka till eventet</Button
	>
	{#if event.status === 'CANCELLED'}
		<Card.Root class="w-full">
			<Card.Content class="grid justify-items-start gap-5 p-4">
				<PageTitle>Inställt</PageTitle>
				<p>
					Eventet blir inte av.
					{#if registration}Du behöver inte avanmäla dig.{/if}
				</p>
				<Button class="h-11 px-5" href={`${resolve('/')}#events`}
					>Se andra event <ArrowRight size={18} /></Button
				>
			</Card.Content>
		</Card.Root>
	{:else if registration}
		<section aria-labelledby="confirmation-heading">
			<Card.Root class="mt-4 w-full text-center">
				<Card.Content class="grid justify-items-center gap-5 px-6 py-8">
					<span
						class="grid size-16 place-items-center rounded-full border border-(--brand-dark) bg-(--brand-soft) text-(--brand-dark)"
						><Check size={32} /></span
					>
					<PageTitle id="confirmation-heading">
						{registration.status === 'ATTENDING' ? 'Du är anmäld!' : 'Du står i kö.'}
					</PageTitle>
					<p>
						{registration.status === 'ATTENDING'
							? 'Din plats är bokad.'
							: `Din köplats är ${registration.queuePosition}. Du får en plats om någon framför dig avanmäler sig.`}
					</p>
					{#if registration.ticket}<p>
							Biljett: <strong class="font-medium">{registration.ticket.name}</strong>,
							{formatPrice(registration.ticket.price)}.
							{#if registration.paid}Betalningen är registrerad.{/if}
						</p>{/if}
					{#if event.swishNumber && amountToPay && !registration.paid}
						<Button class="h-11 px-5" href={swishLink(event.swishNumber, amountToPay, event.title)}
							>Betala {formatPrice(amountToPay)} med Swish</Button
						>
					{:else if event.paymentInstructions && !registration.paid}
						<Panel class="w-full text-left">
							<h2 class="mb-1 text-sm font-medium">Så betalar du</h2>
							<p class="text-sm whitespace-pre-line">{event.paymentInstructions}</p>
						</Panel>
					{/if}
					{#if form?.message}<p class="text-destructive" role="alert">{form.message}</p>{/if}
					<form
						class="grid justify-items-center gap-2"
						method="POST"
						action="?/visibility"
						use:enhance={submit}
					>
						<p class="text-sm text-(--ui-muted)">
							{registration.showInList
								? 'Ditt nick visas i deltagarlistan för andra som är inloggade.'
								: 'Ditt nick är dolt i deltagarlistan.'}
						</p>
						<input type="hidden" name="showInList" value={String(!registration.showInList)} />
						<Button type="submit" variant="outline" disabled={submitting}
							>{registration.showInList ? 'Dölj mitt nick' : 'Visa mitt nick'}</Button
						>
					</form>
					<form method="POST" action="?/cancel" use:enhance={submit}>
						<Button
							type="submit"
							variant="outline"
							class="h-11 px-5 text-destructive"
							disabled={submitting}
							>{registration.status === 'ATTENDING' ? 'Avanmäl mig' : 'Lämna kön'}</Button
						>
					</form>
					<Button
						variant="link"
						class="h-auto px-0 text-(--ui-muted)"
						href={resolve('/events/[id]', { id: event.id })}
						><ArrowLeft size={17} />Tillbaka till eventet</Button
					>
				</Card.Content>
			</Card.Root>
		</section>
	{:else if event.registrationStatus === 'closed' || event.registrationStatus === 'upcoming'}
		<Card.Root class="w-full">
			<Card.Content class="grid justify-items-start gap-5 p-4">
				<PageTitle>{registrationLabels[event.registrationStatus]}</PageTitle>
				<p>
					{event.registrationStatus === 'upcoming'
						? 'Titta in på eventsidan när den öppnar.'
						: 'Det går inte att anmäla sig till det här eventet. Kika gärna på vad mer som händer.'}
				</p>
				<Button class="h-11 px-5" href={`${resolve('/')}#events`}
					>Se andra event <ArrowRight size={18} /></Button
				>
			</Card.Content>
		</Card.Root>
	{:else}
		<div>
			<section aria-labelledby="registration-heading">
				<PageTitle id="registration-heading">Klart du ska med.</PageTitle>
				<PageIntro>
					Du anmäler dig till <strong class="font-medium">{event.title}</strong> som {data.user
						?.name}.
					{#if full}Eventet är fullt, så du hamnar i kön.{/if}
				</PageIntro>
				<div class="mt-6 mb-3 flex flex-wrap gap-x-5 gap-y-1.5 text-sm">
					<p class="flex items-center gap-2">
						<Calendar size={16} />{formatShortDate(event.startsAt)}
						{formatTime(event.startsAt)}–{formatTime(event.endsAt)}
					</p>
					<p class="flex items-center gap-2"><MapPin size={16} />{event.location}</p>
					<p class="flex items-center gap-2">
						<Ticket size={16} />{formatPriceRange(event.price, event.ticketOptions)}
					</p>
					<p class="flex items-center gap-2">
						<User size={16} />{event.spotsLeft} platser kvar
					</p>
				</div>
				<form
					method="POST"
					action="?/signup"
					use:enhance={submit}
					aria-busy={submitting}
					class={boxed ? 'mt-6' : ''}
				>
					{#if boxed}<Panel>{@render fields()}</Panel>{:else}{@render fields()}{/if}
				</form>
				{#snippet fields()}
					{#if form?.message}<div
							class="mt-5 rounded-lg border border-destructive/30 bg-destructive/5 p-3.5 text-sm text-destructive"
							role="alert"
						>
							{form.message}
						</div>{/if}
					{#if event.ticketOptions.length}
						<fieldset class="mb-6 grid gap-3">
							<legend class="mb-1 text-sm font-medium">Välj biljett</legend>
							<RadioGroup.Root name="ticket" required class="gap-0">
								{#each event.ticketOptions as option (option.id)}
									<Label class="flex h-8 items-center gap-2.5 font-normal"
										><RadioGroup.Item value={String(option.id)} />{option.name} — {formatPrice(
											option.price
										)}</Label
									>
								{/each}
							</RadioGroup.Root>
						</fieldset>
					{/if}
					{#if event.includesFood}<div>
							<FoodPreferences preferences={data.user?.foodPreferences ?? []} />
						</div>{/if}
					{#if event.questions.length}<div class={['grid gap-5', event.includesFood && 'mt-6']}>
							<SignUpQuestions questions={event.questions} />
						</div>{/if}
					<Label class="mt-6 flex items-center gap-2.5 font-normal"
						><Checkbox name="showInList" checked />Visa mitt nick i deltagarlistan för andra som är
						inloggade</Label
					>
					<div class={[boxed ? 'mt-6' : 'mt-8', 'flex flex-wrap items-center gap-6']}>
						<Button type="submit" class="h-11 px-5" disabled={submitting}
							>{submitting ? 'Skickar…' : full ? 'Ställ mig i kö' : 'Anmäl mig'}<ArrowRight
								size={18}
							/></Button
						>
						<Button
							variant="link"
							class="px-0 text-(--ink)"
							href={resolve('/events/[id]', { id: event.id })}>Avbryt</Button
						>
					</div>
				{/snippet}
			</section>
		</div>
	{/if}
</Container>
