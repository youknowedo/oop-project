<script lang="ts">
	import { page } from '$app/state';
	import { listPath, manageList } from '#lib/features/events/manage.ts';
	import ArrowLeft from '@lucide/svelte/icons/arrow-left';
	import { formatDate, formatTime } from '#lib/features/events/format.ts';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { nextPath } from '#lib/return-path.ts';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	let next = $derived(nextPath(page.url));
	let back = $derived(next ?? listPath(manageList(page.url)));
	let event = $derived(data.event);
	let draft = $derived(event.status === 'DRAFT');
	let heading = $derived(draft ? 'Ta bort utkastet?' : 'Ställa in eventet?');
</script>

<svelte:head><title>{heading} — commit</title></svelte:head>

<Container page narrow>
	<Button variant="link" class="mb-8 h-auto px-0 text-(--ui-muted)" href={back}
		><ArrowLeft size={17} />{next ? 'Tillbaka' : 'Till eventlistan'}</Button
	>
	<section aria-labelledby="confirm-heading">
		<Panel>
			<PageTitle class="mt-2 mb-5" id="confirm-heading">{heading}</PageTitle>
			<p class="mb-3.5 text-(--ui-muted)">
				<strong class="text-(--ink)">{event.title}</strong>, {formatDate(event.startsAt)} kl. {formatTime(
					event.startsAt
				)}.
			</p>
			<p class="mb-3.5 text-(--ui-muted)">
				{draft
					? 'Utkastet försvinner för gott.'
					: 'Eventet visas fortfarande för gästerna, markerat som inställt, och går inte längre att anmäla sig till eller redigera.'}
				Det går inte att ångra.
			</p>
			{#if form?.message}<p class="mb-3.5 text-(--danger)" role="alert">{form.message}</p>{/if}
			<form class="mt-7 flex flex-wrap items-center gap-6" method="POST">
				<input type="hidden" name="status" value={event.status} />
				<Button variant="destructive" class="h-11 px-5" type="submit"
					>{draft ? 'Ta bort utkastet' : 'Ställ in eventet'}</Button
				>
				<Button variant="link" class="px-0 text-(--ink)" href={back}
					>{draft ? 'Behåll utkastet' : 'Behåll eventet'}</Button
				>
			</form>
		</Panel>
	</section>
</Container>
