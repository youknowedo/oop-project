<script lang="ts">
	import { enhance } from '$app/forms';
	import { resolve } from '$app/paths';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { Checkbox } from '#lib/components/ui/checkbox/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import Check from '@lucide/svelte/icons/check';
	import FoodPreferences from '#lib/features/users/components/FoodPreferences.svelte';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';

	const help = 'text-[12px] text-(--ui-muted)';
	const message = 'mb-6 flex items-center gap-2 rounded-[5px] border p-3.5 text-[14px]';
	const heading = 'mb-4 text-[18px]';

	import type { PageProps } from './$types';

	let { data, form }: PageProps = $props();
	let submitting = $state(false);
	let confirmingDelete = $state(false);
	/** After a failed save, keep what the user typed instead of the stored values. */
	let foodPreferences = $derived(form?.foodPreferences ?? data.profile.foodPreferences);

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

<Container as="section" page narrow aria-labelledby="profile-heading">
	<PageTitle class="mb-8" id="profile-heading">Profil</PageTitle>

	<Panel>
		<form method="POST" action="?/save" use:enhance={submit} aria-busy={submitting}>
			{#if form?.message}
				<p class={[message, 'border-[#e5b8bc] bg-[#fff5f5] text-(--danger)']} role="alert">
					{form.message}
				</p>
			{:else if form?.saved}
				<p
					class={[message, 'border-(--brand-border) bg-(--brand-soft) text-(--brand-dark)']}
					role="status"
				>
					<Check size={18} />Profilen är sparad.
				</p>
			{/if}
			<div class="mb-6 grid gap-2">
				<div class="grid gap-x-6 gap-y-4 sm:grid-cols-2">
					<div class="grid gap-2">
						<p class="text-[14px] font-[550]">Namn</p>
						<p>{data.profile.name}</p>
					</div>
					<div class="grid gap-2">
						<p class="text-[14px] font-[550]">Nick</p>
						<p>{data.profile.nick}</p>
					</div>
				</div>
				<p class={help}>
					Namn och nick hämtas från Gamma vid varje inloggning. De visas för arrangörer när du
					anmäler dig till ett event.
				</p>
			</div>
			<div class="mb-6 grid gap-2">
				<Label class="flex items-center gap-2.5 font-normal"
					><Checkbox
						name="showInParticipantLists"
						checked={form?.showInParticipantLists ?? data.profile.showInParticipantLists}
					/>Visa mitt nick i deltagarlistor</Label
				>
				<p class={help}>Andra som är inloggade kan se att du ska på ett event.</p>
			</div>
			<div class="mb-6 grid gap-2">
				<FoodPreferences preferences={foodPreferences} />
			</div>
			<Button class="h-11 px-5" type="submit" disabled={submitting}>
				{submitting ? 'Sparar…' : 'Spara'}
			</Button>
		</form>
	</Panel>

	{#if data.groups === null || data.groups.length > 0}
		<section class="mt-6" aria-labelledby="groups-heading">
			<Panel>
				<h2 class={heading} id="groups-heading">Mina grupper</h2>
				{#if data.groups === null}
					<p class={help}>Det gick inte att hämta grupperna från Gamma just nu.</p>
				{:else}
					<ul class="grid list-none gap-3 p-0">
						{#each data.groups as group (`${group.name} ${group.post}`)}
							<li class="grid gap-0.5 text-[14px]">
								<strong>{group.name}</strong>
								<span class={help}>
									{group.post}{group.superGroup !== group.name ? ` · ${group.superGroup}` : ''}
								</span>
							</li>
						{/each}
					</ul>
				{/if}
			</Panel>
		</section>
	{/if}

	<section class="mt-6" aria-labelledby="data-heading">
		<Panel>
			<h2 class={heading} id="data-heading">Dina uppgifter</h2>
			<p class={help}>
				Det här är dina uppgifter från Gamma och din profil. <a href={resolve('/privacy')}
					>Läs mer om vem som kan se det.</a
				>
			</p>
			<dl class="mt-4 grid grid-cols-[max-content_1fr] gap-x-6 gap-y-2 text-[14px] wrap-anywhere">
				<dt class="font-[550]">Namn</dt>
				<dd>{data.data.name}</dd>
				<dt class="font-[550]">Nick</dt>
				<dd>{data.data.nick}</dd>
				<dt class="font-[550]">E-post</dt>
				<dd>{data.data.email ?? 'Ingen'}</dd>
				<dt class="font-[550]">CID</dt>
				<dd>{data.data.cid ?? 'Inget'}</dd>
				<dt class="font-[550]">Profilbild</dt>
				<dd>{data.data.pictureUrl ?? 'Ingen'}</dd>
				<dt class="font-[550]">Roll</dt>
				<dd>{data.data.role}</dd>
				<dt class="font-[550]">Grupper</dt>
				<dd>{data.data.groups.join(', ') || 'Inga'}</dd>
				<dt class="font-[550]">Matpreferenser</dt>
				<dd>{data.data.foodPreferences.join(', ') || 'Inga'}</dd>
				<dt class="font-[550]">Matpreferenser, samtycke</dt>
				<dd>{data.data.foodConsent ? 'Ja' : 'Nej'}</dd>
				<dt class="font-[550]">Visas i deltagarlistor</dt>
				<dd>{data.data.showInParticipantLists ? 'Ja' : 'Nej'}</dd>
				<dt class="font-[550]">Läst integritetsinformation</dt>
				<dd>
					{data.data.consentedAt
						? new Date(data.data.consentedAt).toLocaleString('sv-SE')
						: 'Saknas'}
				</dd>
			</dl>
		</Panel>
	</section>

	<section class="mt-6" aria-labelledby="delete-heading">
		<Panel>
			<h2 class={heading} id="delete-heading">Ta bort kontot</h2>
			<p class={[help, 'mb-5']}>
				Raderar dina uppgifter, matpreferenser, inloggningar, anmälningar och köplatser. Events du
				har skapat finns kvar utan skapare. Det går inte att ångra.
			</p>
			{#if confirmingDelete}
				<form class="flex flex-wrap gap-3" method="POST" action="?/deleteAccount">
					<Button type="submit" variant="destructive" class="h-11 px-5"
						>Ja, ta bort mitt konto</Button
					>
					<Button variant="outline" class="h-11 px-5" onclick={() => (confirmingDelete = false)}
						>Avbryt</Button
					>
				</form>
			{:else}
				<Button variant="destructive" class="h-11 px-5" onclick={() => (confirmingDelete = true)}
					>Ta bort mitt konto</Button
				>
			{/if}
		</Panel>
	</section>
</Container>
