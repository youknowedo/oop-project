<script lang="ts">
	import { onMount, tick } from 'svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import * as Card from '#lib/components/ui/card/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import * as Select from '#lib/components/ui/select/index.ts';
	import { Textarea } from '#lib/components/ui/textarea/index.ts';
	import { page } from '$app/state';
	import { listPath, manageList } from '../manage';
	import { eventCategories, type AllocationMethod } from '#lib/features/events/types.ts';
	import BannerField from './BannerField.svelte';
	import EventField from './EventField.svelte';
	import { eventFieldErrors } from '../eventFormValidation.ts';
	import { nextPath } from '#lib/return-path.ts';
	import QuestionsEditor from './QuestionsEditor.svelte';
	import ArrowRight from '@lucide/svelte/icons/arrow-right';
	import ArrowLeft from '@lucide/svelte/icons/arrow-left';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import PageIntro from '#lib/components/layout/PageIntro.svelte';
	import type { EventFormValues } from '#lib/server/event-form.ts';
	let {
		initial,
		form,
		editing = false,
		groups = [],
		anyOrganizer = false
	}: {
		initial?: EventFormValues;
		form?: { message: string; values: EventFormValues } | null;
		editing?: boolean;
		/** The groups the user can organize the event as. */
		groups?: string[];
		/** Whether the user may write any organizer, which is used when they have no groups. */
		anyOrganizer?: boolean;
	} = $props();
	let values = $derived(form?.values ?? initial);
	/** An event keeps the organizer it has, also when another organizer of it edits it. */
	let organizerOptions = $derived([
		...new Set(initial?.organizer ? [initial.organizer, ...groups] : groups)
	]);
	// svelte-ignore state_referenced_locally
	let organizer = $state(values?.organizer || (organizerOptions[0] ?? ''));
	// svelte-ignore state_referenced_locally
	let category = $state<string>(values?.category ?? eventCategories[0]);
	const allocationLabels: Record<AllocationMethod, string> = {
		FIRST_COME_FIRST_SERVED: 'Först till kvarn',
		WEIGHTED: 'Viktad fördelning'
	};
	// svelte-ignore state_referenced_locally
	let allocationStrategy = $state<AllocationMethod>(
		values?.allocationStrategy ?? 'FIRST_COME_FIRST_SERVED'
	);
	/**
	 * The start decides what the other two times may be. The browser then refuses an end that is not
	 * after the start and a last sign-up time that is not before it, and the server checks the same.
	 */
	// svelte-ignore state_referenced_locally
	let startsAt = $state(values?.startsAt ?? '');

	/**
	 * A datetime-local value moved by some minutes. The time zone does not matter for that.
	 */
	function shift(value: string, minutes: number) {
		const time = value ? Date.parse(`${value}:00Z`) : NaN;
		return Number.isNaN(time)
			? undefined
			: new Date(time + minutes * 60_000).toISOString().slice(0, 16);
	}
	// svelte-ignore state_referenced_locally
	let signupOpens = $state(values?.signupOpens ?? '');
	// svelte-ignore state_referenced_locally
	let signupDeadline = $state(values?.signupDeadline ?? '');
	/** The current time in Sweden, in the format of a datetime-local value. */
	const earliestStart = new Date()
		.toLocaleString('sv-SE', { timeZone: 'Europe/Stockholm' })
		.slice(0, 16)
		.replace(' ', 'T');
	let earliestEnd = $derived(shift(startsAt, 1));
	let latestDeadline = $derived(shift(startsAt, -1));
	/** Sign-up must open before it closes, and before the event starts. */
	let latestOpens = $derived(shift(signupDeadline, -1) ?? latestDeadline);
	let earliestDeadline = $derived(shift(signupOpens, 1));
	/**
	 * The ticket rows being edited. The ID is empty for a new one, and kept for an existing one so
	 * that the people who chose it keep their choice.
	 */
	// svelte-ignore state_referenced_locally
	let tickets = $state(values?.ticketOptions.map((row) => ({ ...row })) ?? []);
	/** Uses native validation until JavaScript mounts the form. */
	let eventForm: HTMLFormElement;
	let errors = $state<Record<string, string>>({});
	let submitted = false;

	onMount(() => {
		eventForm.noValidate = true;
	});

	/** Shows field errors together and retains native checks for price and banner. */
	async function validate(event: SubmitEvent) {
		submitted = true;
		errors = eventFieldErrors(eventForm);
		const first = Object.keys(errors)[0];
		if (!first) {
			if (!eventForm.reportValidity()) event.preventDefault();
			return;
		}
		event.preventDefault();
		await tick();
		document.getElementById(first)?.focus();
	}

	/** Waits for Svelte to update dependent fields such as end time and ticket price. */
	async function revalidate() {
		if (!submitted) return;

		await tick();
		errors = eventFieldErrors(eventForm);
	}
</script>

<svelte:head><title>{editing ? 'Redigera event' : 'Publicera event'} — commit</title></svelte:head>

<Container page narrow>
	<Button
		variant="link"
		class="mb-8 h-auto px-0 text-(--ui-muted)"
		href={nextPath(page.url) ?? listPath(manageList(page.url))}
		><ArrowLeft size={17} />{nextPath(page.url) ? 'Tillbaka' : 'Till eventlistan'}</Button
	>
	<PageTitle>{editing ? 'Redigera event' : 'Lägg upp ett event'}</PageTitle>
	<PageIntro>
		{editing
			? 'Ändringarna visas i gästlistan när du sparar.'
			: 'När du publicerar visas eventet direkt i gästernas eventlista.'}
	</PageIntro>
	<Card.Root class="mt-7">
		<Card.Content class="p-4">
			<form
				bind:this={eventForm}
				onsubmit={validate}
				oninput={revalidate}
				class="grid grid-cols-1 gap-5 sm:grid-cols-2"
				method="POST"
				enctype="multipart/form-data"
			>
				{#if form?.message}<p class="text-destructive sm:col-span-2" role="alert">
						{form.message}
					</p>{/if}
				<p class="text-sm text-(--ui-muted) sm:col-span-2">
					Fält markerade med <span class="font-semibold text-destructive">*</span> är obligatoriska.
				</p>
				<BannerField existing={values?.bannerUrl} />
				<EventField
					id="title"
					label="Titel"
					missing="Skriv ett namn på eventet."
					{errors}
					class="sm:col-span-2"
				>
					{#snippet children(field)}
						<Input
							{...field}
							name="title"
							class="h-11"
							maxlength={120}
							value={values?.title ?? ''}
						/>
					{/snippet}
				</EventField>
				<EventField
					id="organizer"
					label="Arrangör"
					missing="Ange vem som arrangerar eventet."
					{errors}
				>
					{#snippet children(field)}
						{#if anyOrganizer && !groups.length}
							<Input
								{...field}
								name="organizer"
								class="h-11"
								maxlength={120}
								value={values?.organizer ?? ''}
							/>
						{:else}
							<Select.Root type="single" name="organizer" required bind:value={organizer}>
								<Select.Trigger id={field.id} class="w-full data-[size=default]:h-11"
									>{organizer}</Select.Trigger
								>
								<Select.Content>
									{#each organizerOptions as option (option)}<Select.Item
											value={option}
											label={option}
										/>{/each}
								</Select.Content>
							</Select.Root>
						{/if}
					{/snippet}
				</EventField>
				<EventField id="category" label="Kategori" missing="Välj en kategori för eventet." {errors}>
					{#snippet children(field)}
						<Select.Root type="single" name="category" bind:value={category}>
							<Select.Trigger id={field.id} class="w-full data-[size=default]:h-11"
								>{category}</Select.Trigger
							>
							<Select.Content>
								{#each eventCategories as option (option)}<Select.Item
										value={option}
										label={option}
									/>{/each}
							</Select.Content>
						</Select.Root>
					{/snippet}
				</EventField>
				<EventField
					id="summary"
					label="Kort sammanfattning"
					missing="Beskriv kort vad eventet handlar om."
					{errors}
					class="sm:col-span-2"
				>
					{#snippet children(field)}
						<Textarea
							{...field}
							name="summary"
							maxlength={240}
							rows={2}
							value={values?.summary ?? ''}
						/>
					{/snippet}
				</EventField>
				<div class="grid content-start gap-2 sm:col-span-2">
					<Label for="description">Mer om eventet (valfritt)</Label>
					<Textarea
						id="description"
						name="description"
						maxlength={4000}
						rows={3}
						value={values?.description ?? ''}
					/>
				</div>
				<EventField id="location" label="Plats" missing="Ange var eventet hålls." {errors}>
					{#snippet children(field)}
						<Input
							{...field}
							name="location"
							class="h-11"
							maxlength={120}
							value={values?.location ?? ''}
						/>
					{/snippet}
				</EventField>
				<div class="grid content-start gap-2">
					<Label for="dressCode">Klädkod (valfritt)</Label>
					<Input
						id="dressCode"
						name="dressCode"
						class="h-11"
						maxlength={120}
						value={values?.dressCode ?? ''}
					/>
				</div>
				<EventField
					id="startsAt"
					label="Start (svensk tid)"
					missing="Ange datum och klockslag för start."
					{errors}
				>
					{#snippet children(field)}
						<Input
							{...field}
							name="startsAt"
							class="h-11"
							type="datetime-local"
							min={earliestStart}
							bind:value={startsAt}
						/>
					{/snippet}
				</EventField>
				<EventField
					id="endsAt"
					label="Slut (svensk tid)"
					missing="Ange datum och klockslag för slut."
					{errors}
				>
					{#snippet children(field)}
						<Input
							{...field}
							name="endsAt"
							class="h-11"
							type="datetime-local"
							min={earliestEnd}
							value={values?.endsAt ?? ''}
						/>
					{/snippet}
				</EventField>
				<div class="grid content-start gap-2 sm:col-span-2">
					<Label for="signupOpens">Anmälan öppnar (svensk tid, valfritt)</Label>
					<Input
						id="signupOpens"
						name="signupOpens"
						class="h-11"
						type="datetime-local"
						aria-describedby="opens-hint"
						max={latestOpens}
						bind:value={signupOpens}
					/>
					<span class="text-xs text-(--ui-muted)" id="opens-hint"
						>Lämna tomt för att öppna anmälan när eventet publiceras. Eventsidan räknar ner till
						dess.</span
					>
				</div>
				<div class="grid content-start gap-2 sm:col-span-2">
					<Label for="signupDeadline">Sista anmälan (svensk tid, valfritt)</Label>
					<Input
						id="signupDeadline"
						name="signupDeadline"
						class="h-11"
						type="datetime-local"
						aria-describedby="deadline-hint"
						min={earliestDeadline}
						max={latestDeadline}
						bind:value={signupDeadline}
					/>
					<span class="text-xs text-(--ui-muted)" id="deadline-hint"
						>Lämna tomt för att hålla anmälan öppen tills eventet börjar.</span
					>
				</div>
				<div class="grid content-start gap-2 sm:col-span-2">
					<Label for="allocationStrategy">Turordning för väntelistan</Label>
					<Select.Root type="single" name="allocationStrategy" bind:value={allocationStrategy}>
						<Select.Trigger
							id="allocationStrategy"
							class="w-full data-[size=default]:h-11 sm:max-w-md"
							>{allocationLabels[allocationStrategy]}</Select.Trigger
						>
						<Select.Content>
							{#each Object.entries(allocationLabels) as [value, label] (value)}<Select.Item
									{value}
									{label}
								/>{/each}
						</Select.Content>
					</Select.Root>
				</div>
				<EventField
					id="capacity"
					label="Antal platser"
					required={false}
					missing="Ange hur många som kan delta."
					{errors}
				>
					{#snippet children(field)}
						<Input
							{...field}
							name="capacity"
							class="h-11"
							type="number"
							min={1}
							placeholder="Obegränsat"
							value={values?.capacity ?? ''}
						/>
					{/snippet}
				</EventField>
				{#if !tickets.length}
					<div class="grid content-start gap-2">
						<Label for="price">Pris i kronor (valfritt)</Label>
						<Input
							id="price"
							name="price"
							class="h-11"
							type="number"
							min={0}
							placeholder="Ej bestämt"
							value={values ? values.price : '0'}
						/>
					</div>
				{/if}
				<fieldset class="grid gap-3 sm:col-span-2">
					<legend class="mb-1 text-sm font-medium">Biljetter (valfritt)</legend>
					<p class="text-xs text-(--ui-muted)">
						Lägg till biljetter, till exempel med och utan alkohol, så väljer gästen en när de
						anmäler sig. Då anges inget enskilt pris, utan det lägsta biljettpriset visas som
						eventets pris.
					</p>
					{#each tickets as ticket, index (index)}
						{@const started = !!ticket.name.trim() || (ticket.price != null && ticket.price !== '')}
						<div class="flex flex-wrap items-start gap-3">
							<input type="hidden" name="ticketId" value={ticket.id} />
							<EventField
								id={`ticket-name-${index}`}
								label="Namn"
								missing="Skriv ett namn på biljetten."
								{errors}
								class="min-w-40 flex-1"
								required={started}
							>
								{#snippet children(field)}
									<Input
										{...field}
										name="ticketName"
										class="h-11"
										maxlength={120}
										bind:value={ticket.name}
									/>
								{/snippet}
							</EventField>
							<EventField
								id={`ticket-price-${index}`}
								label="Pris i kronor"
								missing="Ange priset. Skriv 0 för gratis."
								{errors}
								class="w-32"
								required={started}
							>
								{#snippet children(field)}
									<Input
										{...field}
										name="ticketPrice"
										class="h-11"
										type="number"
										min={0}
										bind:value={ticket.price}
									/>
								{/snippet}
							</EventField>
							<Button
								type="button"
								variant="outline"
								class="mt-6 h-11"
								onclick={() => {
									tickets.splice(index, 1);
									revalidate();
								}}>Ta bort</Button
							>
						</div>
					{/each}
					<Button
						type="button"
						variant="outline"
						class="h-11 justify-self-start"
						onclick={() => tickets.push({ id: '', name: '', price: '' })}>Lägg till biljett</Button
					>
				</fieldset>
				<div class="grid content-start gap-2 sm:col-span-2">
					<Label for="swishNumber">Swish-nummer (valfritt)</Label>
					<Input
						id="swishNumber"
						name="swishNumber"
						type="tel"
						inputmode="tel"
						maxlength={20}
						placeholder="123 456 78 90"
						value={values?.swishNumber ?? ''}
					/>
					<p class="text-sm text-(--ui-muted)">
						Med ett nummer får gästerna en Swish-länk med belopp och meddelande ifyllt.
					</p>
				</div>
				<div class="grid content-start gap-2 sm:col-span-2">
					<Label for="paymentInstructions">Så betalar man (valfritt)</Label>
					<Textarea
						id="paymentInstructions"
						name="paymentInstructions"
						rows={3}
						maxlength={1000}
						placeholder="Till exempel: Swisha till 123 456 78 90 och skriv ditt namn."
						value={values?.paymentInstructions ?? ''}
					/>
				</div>
				<Label class="sm:col-span-2"
					><input
						type="checkbox"
						name="includesFood"
						class="size-4 accent-primary"
						checked={values?.includesFood}
					/>Mat ingår</Label
				>
				<QuestionsEditor
					{errors}
					initial={values?.questions ?? []}
					locked={values?.hasSignUps ?? false}
				/>
				<Button type="submit" class="h-11 justify-self-start px-5 sm:col-span-2"
					>{editing ? 'Spara ändringar' : 'Publicera event'} <ArrowRight size={18} /></Button
				>
			</form>
		</Card.Content>
	</Card.Root>
</Container>
