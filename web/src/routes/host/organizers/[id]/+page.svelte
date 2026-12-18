<script lang="ts">
	import { enhance } from '$app/forms';
	import { page } from '$app/state';
	import { Button } from '#lib/components/ui/button/index.ts';
	import * as Dialog from '#lib/components/ui/dialog/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import ArrowLeft from '@lucide/svelte/icons/arrow-left';
	import Plus from '@lucide/svelte/icons/plus';
	import OrganizerTable from '#lib/features/events/components/OrganizerTable.svelte';
	import { listPath, manageList } from '#lib/features/events/manage.ts';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import { nextPath, withNext } from '#lib/return-path.ts';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	let list = $derived(manageList(page.url));
	let event = $derived(data.event);
	let next = $derived(nextPath(page.url));
	/**
	 * The search is a link to this page with ?q=, which keeps this page and the dialog open.
	 */
	// svelte-ignore state_referenced_locally
	let adding = $state(data.query !== '');
	const fromQuery = $derived(list === 'admin' ? '&from=admin' : '');
</script>

<svelte:head><title>Arrangörer för {event.title} — commit</title></svelte:head>

<Container page narrow>
	<Button
		variant="link"
		class="mb-8 h-auto px-0 text-(--ui-muted)"
		href={next ?? `${listPath(list)}#event-${event.id}`}
		><ArrowLeft size={17} />{next ? 'Tillbaka' : 'Till eventlistan'}</Button
	>
	<header class="mb-7 max-w-[620px]">
		<PageTitle class="mt-2 mb-5">Arrangörer</PageTitle>
		<p class="mb-2.5 text-(--ui-muted)">
			Alla arrangörer av <strong class="text-(--ink)">{event.title}</strong> kan se och ändra eventet,
			se vilka som är anmälda och lägga till eller ta bort andra arrangörer.
		</p>
	</header>

	{#if form?.message}<p class="mb-5 text-(--danger)" role="alert">{form.message}</p>{/if}

	<div class="mb-4 flex flex-wrap items-center justify-between gap-3">
		<h2 class="text-[21px] tracking-[-0.5px]" id="current-heading">Nuvarande arrangörer</h2>
		<Dialog.Root bind:open={adding}>
			<Dialog.Trigger>
				{#snippet child({ props })}
					<Button {...props} size="sm"><Plus size={16} />Lägg till arrangör</Button>
				{/snippet}
			</Dialog.Trigger>
			<Dialog.Content>
				<Dialog.Header>
					<Dialog.Title>Lägg till arrangör</Dialog.Title>
					<Dialog.Description>
						Bara användare som själva är arrangörer kan läggas till.
					</Dialog.Description>
				</Dialog.Header>
				<form class="grid gap-2" method="GET">
					{#if list === 'admin'}<input type="hidden" name="from" value="admin" />{/if}
					{#if next}<input type="hidden" name="next" value={next} />{/if}
					<Label for="q">Sök på namn eller nick</Label>
					<div class="flex gap-2">
						<Input id="q" name="q" value={data.query} autocomplete="off" />
						<Button type="submit">Sök</Button>
					</div>
				</form>
				{#if data.found}
					{#if data.found.length}
						<OrganizerTable
							organizers={data.found}
							action={withNext(`?/add${fromQuery}`, next)}
							submitLabel="Lägg till"
							primary
							onDone={() => (adding = false)}
						/>
					{:else}
						<p class="text-[13px] text-(--ui-muted)">Ingen att lägga till matchar sökningen.</p>
					{/if}
				{/if}
			</Dialog.Content>
		</Dialog.Root>
	</div>

	<section aria-labelledby="current-heading">
		<OrganizerTable
			organizers={data.organizers}
			action={withNext(`?/remove${fromQuery}`, next)}
			submitLabel="Ta bort"
		/>
	</section>
</Container>
