<script lang="ts">
	import { enhance } from '$app/forms';
	import { page } from '$app/state';
	import { Button } from '#lib/components/ui/button/index.ts';
	import * as Popover from '#lib/components/ui/popover/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import Icon from '#lib/components/ui/Icon.svelte';
	import OrganizerTable from '#lib/features/events/components/OrganizerTable.svelte';
	import { listPath, manageList } from '#lib/features/events/manage.ts';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	let list = $derived(manageList(page.url));
	let event = $derived(data.event);
	// The search is a link to this page with ?q=, which keeps this page and the dropdown open.
	// svelte-ignore state_referenced_locally
	let adding = $state(data.query !== '');
	const fromQuery = $derived(list === 'admin' ? '&from=admin' : '');
</script>

<svelte:head><title>Arrangörer för {event.title} — commit</title></svelte:head>

<div class="page-container container">
	<a class="text-link back-link" href={`${listPath(list)}#event-${event.id}`}
		><Icon name="arrow-left" size={17} />Till eventlistan</a
	>
	<header>
		<h1 class="page-title">Arrangörer</h1>
		<p>
			Alla arrangörer av <strong>{event.title}</strong> kan se och ändra eventet, se vilka som är anmälda
			och lägga till eller ta bort andra arrangörer.
		</p>
	</header>

	{#if form?.message}<p class="error" role="alert">{form.message}</p>{/if}

	<div class="toolbar">
		<h2 id="current-heading">Nuvarande arrangörer</h2>
		<Popover.Root bind:open={adding}>
			<Popover.Trigger>
				{#snippet child({ props })}
					<Button {...props} size="sm"><Icon name="plus" size={16} />Lägg till arrangör</Button>
				{/snippet}
			</Popover.Trigger>
			<Popover.Content align="end" class="grid gap-3">
				<p class="hint">Bara användare som själva är arrangörer kan läggas till.</p>
				<form class="search" method="GET">
					{#if list === 'admin'}<input type="hidden" name="from" value="admin" />{/if}
					<Label for="q">Sök på namn eller smeknamn</Label>
					<div class="row">
						<Input id="q" name="q" value={data.query} autocomplete="off" />
						<Button type="submit">Sök</Button>
					</div>
				</form>
				{#if data.found}
					{#if data.found.length}
						<ul>
							{#each data.found as person (person.id)}
								<li>
									<span>{person.name} ({person.nick})</span>
									<form
										method="POST"
										action={`?/add${fromQuery}`}
										use:enhance={() =>
											async ({ result, update }) => {
												await update();
												if (result.type === 'success') adding = false;
											}}
									>
										<input type="hidden" name="userId" value={person.id} />
										<Button type="submit" size="sm"
											>Lägg till<span class="sr-only"> {person.name}</span></Button
										>
									</form>
								</li>
							{/each}
						</ul>
					{:else}
						<p class="empty">Ingen att lägga till matchar sökningen.</p>
					{/if}
				{/if}
			</Popover.Content>
		</Popover.Root>
	</div>

	<section aria-labelledby="current-heading">
		<OrganizerTable organizers={data.organizers} removeAction={`?/remove${fromQuery}`} />
	</section>
</div>

<style>
	header {
		max-width: 620px;
		margin-bottom: 28px;
	}
	header p {
		margin-bottom: 10px;
		color: var(--ui-muted);
	}
	header strong {
		color: var(--ink);
	}
	h1 {
		margin-block: 8px 20px;
	}
	h2 {
		font-size: 21px;
		letter-spacing: -0.5px;
	}
	.toolbar {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		justify-content: space-between;
		gap: 12px;
		max-width: 720px;
		margin-bottom: 16px;
	}
	section {
		max-width: 720px;
	}
	.hint,
	.empty {
		color: var(--ui-muted);
		font-size: 13px;
	}
	.error {
		max-width: 620px;
		margin-bottom: 20px;
		color: var(--danger);
	}
	.search {
		display: grid;
		gap: 8px;
	}
	.row {
		display: flex;
		gap: 8px;
	}
	ul {
		margin: 0;
		padding: 0;
		font-size: 15px;
		list-style: none;
	}
	li {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 12px;
		padding-block: 10px;
		border-top: 1px solid var(--ui-border);
		overflow-wrap: anywhere;
	}
</style>
