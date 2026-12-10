<script lang="ts">
	import { enhance } from '$app/forms';
	import Icon from '#lib/components/ui/Icon.svelte';
	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
	let submitting = $state(false);
	// After a failed save, keep what the user typed instead of the stored values.
	let name = $derived(form?.name ?? data.profile.name);
	let foodPreferences = $derived(
		(form?.foodPreferences ?? data.profile.foodPreferences).join('\n')
	);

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
	<p class="eyebrow">Ditt konto</p>
	<h1 class="page-title" id="profile-heading">Profil</h1>

	<form class="panel" method="POST" use:enhance={submit} aria-busy={submitting}>
		{#if form?.message}
			<p class="form-errors" role="alert">{form.message}</p>
		{:else if form?.saved}
			<p class="form-saved" role="status"><Icon name="check" size={18} />Profilen är sparad.</p>
		{/if}
		<div class="field">
			<label for="name">Namn</label>
			<input id="name" name="name" required maxlength="100" autocomplete="name" value={name} />
			<p class="field-help">Visas för arrangörer när du anmäler dig till ett event.</p>
		</div>
		<div class="field">
			<label for="foodPreferences">Matpreferenser (valfritt)</label>
			<textarea
				id="foodPreferences"
				name="foodPreferences"
				rows="4"
				maxlength="500"
				placeholder="Till exempel vegetarisk kost eller glutenfritt"
				value={foodPreferences}></textarea>
			<p class="field-help">En per rad. Används när du anmäler dig till event med mat.</p>
		</div>
		<p class="role">
			Roll: <strong>{data.profile.role === 'ORGANIZER' ? 'Arrangör' : 'Student'}</strong>
		</p>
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

<style>
	.eyebrow {
		color: var(--ui-muted);
		margin-bottom: 8px;
	}
	.page-title {
		margin-bottom: 32px;
	}
	form,
	.groups {
		max-width: 620px;
	}
	.groups {
		margin-top: 24px;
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
	label {
		font-size: 14px;
		font-weight: 550;
	}
	input,
	textarea {
		width: 100%;
		padding: 12px 14px;
		border: 1px solid #bcc9c5;
		border-radius: 5px;
		background: var(--surface);
		font-size: 14px;
	}
	textarea {
		resize: vertical;
		line-height: 1.6;
	}
	.field-help {
		color: var(--ui-muted);
		font-size: 12px;
	}
	.role {
		margin-bottom: 24px;
		color: var(--ui-muted);
		font-size: 14px;
	}
	.role strong {
		color: var(--ink);
		font-weight: 550;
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
