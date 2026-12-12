<script lang="ts">
	import { page } from '$app/state';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import Icon from '#lib/components/ui/Icon.svelte';
	import { listPath, manageList } from '#lib/features/events/manage.ts';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	let list = $derived(manageList(page.url));
	let event = $derived(data.event);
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

	<section class="panel" aria-labelledby="current-heading">
		<h2 id="current-heading">Nuvarande arrangörer</h2>
		<ul>
			{#each data.organizers as person (person.id)}
				<li>
					<span>{person.name} ({person.nick})</span>
					{#if person.creator}
						<span class="hint">Skapade eventet</span>
					{:else}
						<form method="POST" action="?/remove{list === 'admin' ? '&from=admin' : ''}">
							<input type="hidden" name="userId" value={person.id} />
							<Button type="submit" variant="outline" size="sm"
								>Ta bort<span class="sr-only"> {person.name}</span></Button
							>
						</form>
					{/if}
				</li>
			{/each}
		</ul>
	</section>

	<section class="panel" aria-labelledby="add-heading">
		<h2 id="add-heading">Lägg till arrangör</h2>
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
							<form method="POST" action="?/add{list === 'admin' ? '&from=admin' : ''}">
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
	</section>
</div>

<style>
	header,
	section {
		max-width: 620px;
	}
	header {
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
	section + section {
		margin-top: 20px;
	}
	h2 {
		font-size: 21px;
		letter-spacing: -0.5px;
	}
	.hint,
	.empty {
		color: var(--ui-muted);
		font-size: 13px;
		margin-top: 4px;
	}
	.empty {
		margin-top: 16px;
	}
	.error {
		max-width: 620px;
		margin-bottom: 20px;
		color: var(--danger);
	}
	.search {
		display: grid;
		gap: 8px;
		margin-top: 16px;
	}
	.row {
		display: flex;
		gap: 8px;
	}
	ul {
		margin: 16px 0 0;
		padding: 0;
		font-size: 15px;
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
