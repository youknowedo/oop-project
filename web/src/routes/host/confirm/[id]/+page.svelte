<script lang="ts">
	import { page } from '$app/state';
	import { listPath, manageList } from '#lib/features/events/manage.ts';
	import Icon from '#lib/components/ui/Icon.svelte';
	import { formatDate, formatTime } from '#lib/features/events/format.ts';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	let list = $derived(listPath(manageList(page.url)));
	let event = $derived(data.event);
	let draft = $derived(event.status === 'DRAFT');
	let heading = $derived(draft ? 'Ta bort utkastet?' : 'Ställa in eventet?');
</script>

<svelte:head><title>{heading} — commit</title></svelte:head>

<div class="page-container container">
	<a class="text-link back-link" href={list}><Icon name="arrow-left" size={17} />Till eventlistan</a
	>
	<section class="panel" aria-labelledby="confirm-heading">
		<h1 class="page-title" id="confirm-heading">{heading}</h1>
		<p>
			<strong>{event.title}</strong>, {formatDate(event.startsAt)} kl. {formatTime(event.startsAt)}.
		</p>
		<p>
			{draft
				? 'Utkastet försvinner för gott.'
				: 'Eventet visas fortfarande för gästerna, markerat som inställt, och går inte längre att anmäla sig till eller redigera.'}
			Det går inte att ångra.
		</p>
		{#if form?.message}<p class="form-error" role="alert">{form.message}</p>{/if}
		<form method="POST">
			<input type="hidden" name="status" value={event.status} />
			<button class="button danger" type="submit"
				>{draft ? 'Ta bort utkastet' : 'Ställ in eventet'}</button
			>
			<a class="text-link" href={list}>{draft ? 'Behåll utkastet' : 'Behåll eventet'}</a>
		</form>
	</section>
</div>

<style>
	section {
		max-width: 620px;
	}
	h1 {
		margin-block: 8px 20px;
	}
	p {
		margin-bottom: 14px;
		color: var(--ui-muted);
	}
	strong {
		color: var(--ink);
	}
	.form-error {
		color: var(--danger);
	}
	form {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 24px;
		margin-top: 28px;
	}
	.danger,
	.danger:hover {
		background: var(--danger);
		border-color: var(--danger);
		color: var(--surface);
	}
	.danger:hover {
		filter: brightness(0.9);
	}
</style>
