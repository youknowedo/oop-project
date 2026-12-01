<script lang="ts">
	import { enhance } from '$app/forms';
	import { resolve } from '$app/paths';
	import Icon from '#lib/components/ui/Icon.svelte';
	import EventFacts from '#lib/features/events/components/EventFacts.svelte';
	import { registrationLabels } from '#lib/features/events/format.ts';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	let event = $derived(data.event);
	let registration = $derived(data.registration);
	let full = $derived(event.registrationStatus === 'full');
	let submitting = $state(false);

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
	><title>Anmälan till {event.title} — IT event</title><meta
		name="description"
		content={`Anmäl dig till ${event.title}.`}
	/></svelte:head
>

<div class="page-container container">
	<a class="text-link back-link" href={resolve('/events/[id]', { id: event.id })}
		><Icon name="arrow-left" size={17} />Tillbaka till eventet</a
	>
	{#if event.status === 'CANCELLED'}
		<section class="panel unavailable-panel">
			<p class="eyebrow">{event.title}</p>
			<h1 class="page-title">Inställt</h1>
			<p>
				Eventet blir inte av.
				{#if registration}Du behöver inte avanmäla dig.{/if}
			</p>
			<a class="button" href={`${resolve('/')}#events`}
				>Se andra event <Icon name="arrow" size={18} /></a
			>
		</section>
	{:else if registration}
		<section class="panel confirmation" aria-labelledby="confirmation-heading">
			<span class="confirmation-icon"><Icon name="check" size={32} /></span>
			<p class="eyebrow">{event.title}</p>
			<h1 id="confirmation-heading" class="page-title">
				{registration.status === 'ATTENDING' ? 'Du är anmäld!' : 'Du står i kö.'}
			</h1>
			<p>
				{registration.status === 'ATTENDING'
					? 'Din plats är bokad.'
					: `Din köplats är ${registration.queuePosition}. Du får en plats om någon framför dig avanmäler sig.`}
			</p>
			{#if form?.message}<p class="form-errors" role="alert">{form.message}</p>{/if}
			<a class="button" href={`${resolve('/')}#events`}
				>Upptäck fler event <Icon name="arrow" size={18} /></a
			>
			<form method="POST" action="?/cancel" use:enhance={submit}>
				<button class="button button-secondary" type="submit" disabled={submitting}
					>{registration.status === 'ATTENDING' ? 'Avanmäl mig' : 'Lämna kön'}</button
				>
			</form>
		</section>
	{:else if event.registrationStatus === 'closed'}
		<section class="panel unavailable-panel">
			<p class="eyebrow">{event.title}</p>
			<h1 class="page-title">{registrationLabels[event.registrationStatus]}</h1>
			<p>Det går inte att anmäla sig till det här eventet. Kika gärna på vad mer som händer.</p>
			<a class="button" href={`${resolve('/')}#events`}
				>Se andra event <Icon name="arrow" size={18} /></a
			>
		</section>
	{:else}
		<div class="registration-grid">
			<section aria-labelledby="registration-heading">
				<p class="eyebrow">Anmälan · {event.category}</p>
				<h1 id="registration-heading" class="page-title">Klart du ska med.</h1>
				<p class="page-intro">
					Du anmäler dig till <strong>{event.title}</strong> som {data.user?.name}.
					{#if full}Eventet är fullt, så du hamnar i kön.{/if}
				</p>
				<form method="POST" action="?/signup" use:enhance={submit} aria-busy={submitting}>
					{#if form?.message}<div class="form-errors" role="alert">{form.message}</div>{/if}
					{#if event.includesFood}<div class="field">
							<label for="foodPreferences">Matpref (valfritt)</label><textarea
								id="foodPreferences"
								name="foodPreferences"
								rows="3"
								maxlength="500"
								placeholder="Till exempel vegetarisk kost eller glutenfritt"
								value={data.user?.foodPreferences.join('\n') ?? ''}></textarea>
							<p class="field-help">En per rad. Sparas till nästa gång.</p>
						</div>{/if}
					<div class="form-actions">
						<button class="button" type="submit" disabled={submitting}
							>{submitting ? 'Skickar…' : full ? 'Ställ mig i kö' : 'Anmäl mig'}<Icon
								name="arrow"
								size={18}
							/></button
						><a class="text-link" href={resolve('/events/[id]', { id: event.id })}>Avbryt</a>
					</div>
				</form>
			</section>
			<aside class="panel event-summary" aria-label="Ditt valda event">
				<p class="eyebrow">Du anmäler dig till</p>
				<h2>{event.title}</h2>
				<EventFacts {event} />
				<p class="summary-note">{event.spotsLeft} platser kvar.</p>
			</aside>
		</div>
	{/if}
</div>

<style>
	.registration-grid {
		display: grid;
		grid-template-columns: minmax(0, 1fr) 350px;
		gap: 80px;
		align-items: start;
	}
	.registration-grid section > .eyebrow {
		margin-bottom: 18px;
		color: var(--brand-dark);
	}
	.page-intro {
		font-size: 15px;
	}
	.page-intro strong {
		font-weight: 550;
	}
	.field {
		display: grid;
		gap: 8px;
		margin-bottom: 21px;
	}
	.field-help {
		color: var(--ui-muted);
		font-size: 12px;
	}
	.confirmation p:not(.eyebrow) {
		margin-bottom: 26px;
	}
	.confirmation form {
		margin-top: 20px;
	}
	label {
		font-size: 14px;
		font-weight: 550;
	}
	textarea {
		width: 100%;
		background: var(--surface);
		border: 1px solid #bcc9c5;
		border-radius: 5px;
		padding: 12px 14px;
		font-size: 14px;
		resize: vertical;
		line-height: 1.6;
	}
	.form-errors {
		margin-bottom: 20px;
		padding: 14px;
		border: 1px solid #e5b8bc;
		border-radius: 5px;
		background: #fff5f5;
		color: var(--danger);
		font-size: 14px;
	}
	.form-actions {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 24px;
		margin-top: 30px;
	}
	.event-summary {
		border-top: 3px solid var(--brand);
	}
	.event-summary h2 {
		font-size: 23px;
		line-height: 1.25;
		letter-spacing: -0.7px;
		margin-block: 16px 20px;
	}
	.summary-note {
		color: var(--ui-muted);
		font-size: 12px;
		border-top: 1px dashed var(--ui-border);
		padding-top: 18px;
		margin-top: 8px;
	}
	.confirmation {
		max-width: 620px;
		margin: 16px auto 0;
		text-align: center;
		padding-block: 45px;
	}
	.confirmation-icon {
		width: 66px;
		height: 66px;
		margin: 0 auto 24px;
		border: 1px solid var(--brand-dark);
		background: var(--brand-soft);
		display: grid;
		place-items: center;
		border-radius: 50%;
		color: var(--brand-dark);
	}
	.confirmation .eyebrow {
		color: var(--brand-dark);
		margin-bottom: 14px;
	}
	.confirmation h1 {
		font-size: 38px;
		margin-bottom: 22px;
	}
	.unavailable-panel {
		max-width: 620px;
		margin-inline: auto;
	}
	.unavailable-panel h1 {
		margin-block: 16px 20px;
	}
	.unavailable-panel .button {
		margin-top: 24px;
	}
	@media (max-width: 900px) {
		.registration-grid {
			gap: 32px;
			grid-template-columns: minmax(0, 1fr) 310px;
		}
	}
	@media (max-width: 720px) {
		.registration-grid {
			grid-template-columns: 1fr;
		}
		.event-summary {
			order: -1;
		}
	}
</style>
