<script lang="ts">
	import { Button } from '#lib/components/ui/button/index.ts';
	import * as Card from '#lib/components/ui/card/index.ts';
	import SignUpQuestions from '#lib/features/events/components/SignUpQuestions.svelte';
	import FoodPreferences from '#lib/features/users/components/FoodPreferences.svelte';
	import * as RadioGroup from '#lib/components/ui/radio-group/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import { enhance } from '$app/forms';
	import { resolve } from '$app/paths';
	import Icon from '#lib/components/ui/Icon.svelte';
	import {
		formatShortDate,
		formatPrice,
		formatPriceRange,
		formatTime,
		registrationLabels,
		swishLink
	} from '#lib/features/events/format.ts';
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

<div class="page-container container">
	<Button
		variant="link"
		class="mb-8 h-auto px-0 text-(--ui-muted)"
		href={resolve('/events/[id]', { id: event.id })}
		><Icon name="arrow-left" size={17} />Tillbaka till eventet</Button
	>
	{#if event.status === 'CANCELLED'}
		<Card.Root class="mx-auto max-w-[620px]">
			<Card.Content class="grid justify-items-start gap-5 p-4">
				<h1 class="page-title">Inställt</h1>
				<p>
					Eventet blir inte av.
					{#if registration}Du behöver inte avanmäla dig.{/if}
				</p>
				<Button class="h-11 px-5" href={`${resolve('/')}#events`}
					>Se andra event <Icon name="arrow" size={18} /></Button
				>
			</Card.Content>
		</Card.Root>
	{:else if registration}
		<section aria-labelledby="confirmation-heading">
			<Card.Root class="mx-auto mt-4 max-w-[620px] text-center">
				<Card.Content class="grid justify-items-center gap-5 px-6 py-8">
					<span
						class="grid size-16 place-items-center rounded-full border border-(--brand-dark) bg-(--brand-soft) text-(--brand-dark)"
						><Icon name="check" size={32} /></span
					>
					<h1 id="confirmation-heading" class="page-title">
						{registration.status === 'ATTENDING' ? 'Du är anmäld!' : 'Du står i kö.'}
					</h1>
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
						<div class="panel w-full text-left">
							<h2 class="mb-1 text-sm font-medium">Så betalar du</h2>
							<p class="text-sm whitespace-pre-line">{event.paymentInstructions}</p>
						</div>
					{/if}
					{#if form?.message}<p class="text-destructive" role="alert">{form.message}</p>{/if}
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
						><Icon name="arrow-left" size={17} />Tillbaka till eventet</Button
					>
				</Card.Content>
			</Card.Root>
		</section>
	{:else if event.registrationStatus === 'closed' || event.registrationStatus === 'upcoming'}
		<Card.Root class="mx-auto max-w-[620px]">
			<Card.Content class="grid justify-items-start gap-5 p-4">
				<h1 class="page-title">{registrationLabels[event.registrationStatus]}</h1>
				<p>
					{event.registrationStatus === 'upcoming'
						? 'Anmälan har inte öppnat än. Titta in på eventsidan när den öppnar.'
						: 'Det går inte att anmäla sig till det här eventet. Kika gärna på vad mer som händer.'}
				</p>
				<Button class="h-11 px-5" href={`${resolve('/')}#events`}
					>Se andra event <Icon name="arrow" size={18} /></Button
				>
			</Card.Content>
		</Card.Root>
	{:else}
		<div class="max-w-[620px]">
			<section aria-labelledby="registration-heading">
				<h1 id="registration-heading" class="page-title">Klart du ska med.</h1>
				<p class="page-intro">
					Du anmäler dig till <strong class="font-medium">{event.title}</strong> som {data.user
						?.name}.
					{#if full}Eventet är fullt, så du hamnar i kön.{/if}
				</p>
				<div class="mt-6 mb-3 flex flex-wrap gap-x-5 gap-y-1.5 text-sm">
					<p class="flex items-center gap-2">
						<Icon name="calendar" size={16} />{formatShortDate(event.startsAt)}
						{formatTime(event.startsAt)}–{formatTime(event.endsAt)}
					</p>
					<p class="flex items-center gap-2"><Icon name="pin" size={16} />{event.location}</p>
					<p class="flex items-center gap-2">
						<Icon name="ticket" size={16} />{formatPriceRange(event.price, event.ticketOptions)}
					</p>
					<p class="flex items-center gap-2">
						<Icon name="user" size={16} />{event.spotsLeft} platser kvar
					</p>
				</div>
				<form
					method="POST"
					action="?/signup"
					use:enhance={submit}
					aria-busy={submitting}
					class={boxed ? 'panel mt-6' : ''}
				>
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
							<FoodPreferences
								preferences={data.user?.foodPreferences ?? []}
								consent={data.user?.foodConsent ?? false}
							/>
						</div>{/if}
					{#if event.questions.length}<div class={['grid gap-5', event.includesFood && 'mt-6']}>
							<SignUpQuestions questions={event.questions} />
						</div>{/if}
					<div class={[boxed ? 'mt-6' : 'mt-8', 'flex flex-wrap items-center gap-6']}>
						<Button type="submit" class="h-11 px-5" disabled={submitting}
							>{submitting ? 'Skickar…' : full ? 'Ställ mig i kö' : 'Anmäl mig'}<Icon
								name="arrow"
								size={18}
							/></Button
						>
						<Button
							variant="link"
							class="px-0 text-(--ink)"
							href={resolve('/events/[id]', { id: event.id })}>Avbryt</Button
						>
					</div>
				</form>
			</section>
		</div>
	{/if}
</div>
