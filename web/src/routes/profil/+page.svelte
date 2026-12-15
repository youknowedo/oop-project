<script lang="ts">
	import { enhance } from '$app/forms';
	import { resolve } from '$app/paths';
	import Icon from '#lib/components/ui/Icon.svelte';
	import FoodPreferences from '#lib/features/users/components/FoodPreferences.svelte';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
	let submitting = $state(false);
	let confirmingDelete = $state(false);
	// After a failed save, keep what the user typed instead of the stored values.
	let foodPreferences = $derived(form?.foodPreferences ?? data.profile.foodPreferences);
	let foodConsent = $derived(form?.foodConsent ?? data.profile.foodConsent);

	function submit() {
		submitting = true;
		return async ({ update }: { update: (options?: { reset?: boolean }) => Promise<void> }) => {
			try {
				await update({ reset: false });
			} finally {
				submitting = false;
			}
		};
	}
</script>

<svelte:head><title>Profil — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="profile-heading">
	<h1 class="page-title" id="profile-heading">Profil</h1>

	<form class="panel" method="POST" use:enhance={submit} aria-busy={submitting}>
		{#if form?.message}
			<p class="form-errors" role="alert">{form.message}</p>
		{:else if form?.saved}
			<p class="form-saved" role="status"><Icon name="check" size={18} />Profilen är sparad.</p>
		{/if}
		<div class="field">
			<div class="grid gap-x-6 gap-y-4 sm:grid-cols-2">
				<div class="grid gap-2">
					<p class="label">Namn</p>
					<p>{data.profile.name}</p>
				</div>
				<div class="grid gap-2">
					<p class="label">Nick</p>
					<p>{data.profile.nick}</p>
				</div>
			</div>
			<p class="field-help">
				Namn och nick hämtas från Gamma vid varje inloggning. De visas för arrangörer när du anmäler
				dig till ett event.
			</p>
		</div>
		<div class="field">
			<FoodPreferences preferences={foodPreferences} consent={foodConsent} />
		</div>
		<button class="button" type="submit" disabled={submitting}>
			{submitting ? 'Sparar…' : 'Spara'}
		</button>
	</form>

	{#if data.groups === null || data.groups.length > 0}
		<section class="panel groups" aria-labelledby="groups-heading">
			<h2 id="groups-heading">Mina grupper</h2>
			{#if data.groups === null}
				<p class="field-help">Det gick inte att hämta grupperna från Gamma just nu.</p>
			{:else}
				<ul>
					{#each data.groups as group (`${group.name} ${group.post}`)}
						<li>
							<strong>{group.name}</strong>
							<span class="field-help">
								{group.post}{group.superGroup !== group.name ? ` · ${group.superGroup}` : ''}
							</span>
						</li>
					{/each}
				</ul>
			{/if}
		</section>
	{/if}
</section>

<section class="panel data" aria-labelledby="data-heading">
	<h2 id="data-heading">Dina uppgifter</h2>
	<p class="field-help">
		Det här är allt vi har sparat om dig. <a href={resolve('/privacy')}
			>Läs mer om vem som kan se det.</a
		>
	</p>
	<dl>
		<dt>Namn</dt>
		<dd>{data.data.name}</dd>
		<dt>Nick</dt>
		<dd>{data.data.nick}</dd>
		<dt>E-post</dt>
		<dd>{data.data.email ?? 'Ingen'}</dd>
		<dt>Profilbild</dt>
		<dd>{data.data.pictureUrl ?? 'Ingen'}</dd>
		<dt>Roll</dt>
		<dd>{data.data.role}</dd>
		<dt>Matpreferenser</dt>
		<dd>{data.data.foodPreferences.join(', ') || 'Inga'}</dd>
		<dt>Matpreferenser, samtycke</dt>
		<dd>{data.data.foodConsent ? 'Ja' : 'Nej'}</dd>
		<dt>Läst integritetsinformation</dt>
		<dd>
			{data.data.consentedAt ? new Date(data.data.consentedAt).toLocaleString('sv-SE') : 'Saknas'}
		</dd>
		<dt>Anmälningar</dt>
		<dd>
			{#each data.data.registrations as registration (registration.eventId)}
				<div>
					{registration.eventName} ({registration.status === 'ATTENDING' ? 'anmäld' : 'i kö'})
				</div>
			{:else}
				Inga
			{/each}
		</dd>
		<dt>Events du arrangerar</dt>
		<dd>
			{#each data.data.organizedEvents as event (event.eventId)}
				<div>{event.eventName}{event.creator ? ' (skapare)' : ''}</div>
			{:else}
				Inga
			{/each}
		</dd>
	</dl>
</section>

<section class="panel danger" aria-labelledby="delete-heading">
	<h2 id="delete-heading">Ta bort kontot</h2>
	<p class="field-help">
		Raderar dina uppgifter, matpreferenser, inloggningar, anmälningar och köplatser. Events du har
		skapat finns kvar utan skapare. Det går inte att ångra.
	</p>
	{#if confirmingDelete}
		<form method="POST" action="?/deleteAccount">
			<button class="button danger-button">Ja, ta bort mitt konto</button>
			<button
				class="button button-secondary"
				type="button"
				onclick={() => (confirmingDelete = false)}>Avbryt</button
			>
		</form>
	{:else}
		<button class="button button-secondary" type="button" onclick={() => (confirmingDelete = true)}
			>Ta bort mitt konto</button
		>
	{/if}
</section>

<style>
	.page-title {
		margin-bottom: 32px;
	}
	form,
	.groups,
	.data,
	.danger {
		max-width: 620px;
	}
	.groups,
	.data,
	.danger {
		margin-top: 24px;
	}
	.panel form {
		display: flex;
		flex-wrap: wrap;
		gap: 12px;
	}
	dl {
		display: grid;
		grid-template-columns: max-content 1fr;
		gap: 8px 24px;
		margin-top: 16px;
		font-size: 14px;
		overflow-wrap: anywhere;
	}
	dt {
		font-weight: 550;
	}
	dd {
		margin: 0;
	}
	.danger-button {
		background: var(--danger);
	}
	h2 {
		margin-bottom: 16px;
		font-size: 18px;
	}
	ul {
		display: grid;
		gap: 12px;
		list-style: none;
		padding: 0;
	}
	li {
		display: grid;
		gap: 2px;
		font-size: 14px;
	}
	.field {
		display: grid;
		gap: 8px;
		margin-bottom: 24px;
	}
	.label {
		font-size: 14px;
		font-weight: 550;
	}
	.field-help {
		color: var(--ui-muted);
		font-size: 12px;
	}
	.form-errors,
	.form-saved {
		display: flex;
		align-items: center;
		gap: 8px;
		margin-bottom: 24px;
		padding: 14px;
		border-radius: 5px;
		font-size: 14px;
	}
	.form-errors {
		border: 1px solid #e5b8bc;
		background: #fff5f5;
		color: var(--danger);
	}
	.form-saved {
		border: 1px solid var(--brand-border);
		background: var(--brand-soft);
		color: var(--brand-dark);
	}
</style>
