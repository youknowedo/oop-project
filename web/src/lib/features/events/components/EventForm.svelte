<script lang="ts">
	import { resolve } from '$app/paths';
	import { bannerTypes, eventCategories, maxBannerBytes } from '#lib/features/events/types.ts';
	import Icon from '#lib/components/ui/Icon.svelte';
	import type { EventFormValues } from '#lib/server/event-form.ts';
	let {
		initial,
		form,
		editing = false
	}: {
		initial?: EventFormValues;
		form?: { message: string; values: EventFormValues } | null;
		editing?: boolean;
	} = $props();
	let values = $derived(form?.values ?? initial);
	// A preview of the chosen file, before it is uploaded.
	let chosen = $state<string>();
	let removeBanner = $state(false);
	let preview = $derived(chosen ?? (removeBanner ? undefined : values?.bannerUrl));

	function choose(input: HTMLInputElement) {
		const file = input.files?.[0];
		const tooLarge = file !== undefined && file.size > maxBannerBytes;
		// Stops the form from being sent, with this message by the field.
		input.setCustomValidity(tooLarge ? 'Bilden får vara högst 2 MB.' : '');
		input.reportValidity();
		if (chosen) URL.revokeObjectURL(chosen);
		chosen = file && !tooLarge ? URL.createObjectURL(file) : undefined;
	}
</script>

<svelte:head><title>{editing ? 'Redigera event' : 'Publicera event'} — commit</title></svelte:head>

<div class="page-container container">
	<a class="text-link back-link" href={resolve('/host')}
		><Icon name="arrow-left" size={17} />Till eventlistan</a
	>
	<h1 class="page-title">{editing ? 'Redigera event' : 'Lägg upp ett event'}</h1>
	<p class="page-intro">
		{editing
			? 'Dina ändringar visas i gästlistan när du sparar.'
			: 'När du publicerar visas eventet direkt i gästernas eventlista.'}
	</p>
	<form class="panel" method="POST" enctype="multipart/form-data">
		{#if form?.message}<p class="form-error wide" role="alert">{form.message}</p>{/if}
		<label class="wide"
			>Titel<input name="title" required maxlength="120" value={values?.title ?? ''} /></label
		>
		<label
			>Arrangör<input
				name="organizer"
				required
				maxlength="120"
				value={values?.organizer ?? ''}
			/></label
		>
		<label
			>Kategori<select name="category" value={values?.category ?? eventCategories[0]}>
				{#each eventCategories as category}<option value={category}>{category}</option>{/each}
			</select></label
		>
		<div class="wide banner-field">
			<label
				>Banner (valfri, JPEG, PNG eller WebP, högst 2 MB)<input
					type="file"
					name="banner"
					accept={bannerTypes.join(',')}
					onchange={(event) => choose(event.currentTarget)}
				/></label
			>
			{#if preview}<img
					class="banner-preview"
					src={preview}
					alt="Förhandsvisning av bannern"
				/>{/if}
			{#if values?.bannerUrl}<label class="checkbox"
					><input type="checkbox" name="removeBanner" bind:checked={removeBanner} />Ta bort bannern</label
				>{/if}
		</div>
		<label class="wide"
			>Kort sammanfattning<textarea
				name="summary"
				required
				maxlength="240"
				rows="2"
				value={values?.summary ?? ''}></textarea></label
		>
		<label class="wide"
			>Mer om eventet (valfritt)<textarea
				name="description"
				maxlength="4000"
				rows="3"
				value={values?.description ?? ''}></textarea></label
		>
		<label class="wide"
			>Plats<input name="location" required maxlength="120" value={values?.location ?? ''} /></label
		>
		<label
			>Start (svensk tid)<input
				type="datetime-local"
				name="startsAt"
				required
				value={values?.startsAt ?? ''}
			/></label
		>
		<label
			>Slut (svensk tid)<input
				type="datetime-local"
				name="endsAt"
				required
				value={values?.endsAt ?? ''}
			/></label
		>
		<label class="wide"
			>Sista anmälan (svensk tid, valfritt)<input
				type="datetime-local"
				name="signupDeadline"
				aria-describedby="deadline-hint"
				value={values?.signupDeadline ?? ''}
			/><span class="hint" id="deadline-hint"
				>Lämna tomt för att hålla anmälan öppen tills eventet börjar.</span
			></label
		>
		<label
			>Antal platser<input
				type="number"
				min="1"
				name="capacity"
				required
				value={values?.capacity ?? ''}
			/></label
		>
		<label
			>Pris i kronor<input
				type="number"
				min="0"
				name="price"
				required
				value={values?.price ?? '0'}
			/></label
		>
		<label class="checkbox wide"
			><input type="checkbox" name="includesFood" checked={values?.includesFood} />Mat ingår</label
		>
		<button class="button wide" type="submit"
			>{editing ? 'Spara ändringar' : 'Publicera event'} <Icon name="arrow" size={18} /></button
		>
	</form>
</div>

<style>
	.page-title {
		margin-top: 8px;
	}
	form {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 20px;
		max-width: 720px;
		margin-top: 28px;
	}
	label {
		display: grid;
		gap: 7px;
		font-size: 14px;
		font-weight: 550;
	}
	input,
	textarea,
	select {
		width: 100%;
		min-width: 0;
		padding: 10px 12px;
		border: 1px solid var(--ui-border);
		border-radius: 5px;
		background: var(--surface);
		font-weight: 400;
	}
	textarea {
		resize: vertical;
	}
	.hint {
		color: var(--ui-muted);
		font-size: 12px;
		font-weight: 400;
	}
	.wide {
		grid-column: 1 / -1;
	}
	.checkbox {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.checkbox input {
		width: auto;
	}
	.banner-field {
		display: grid;
		gap: 10px;
	}
	.banner-preview {
		width: 100%;
		aspect-ratio: 3 / 1;
		object-fit: cover;
		border-radius: 5px;
	}
	.button {
		justify-self: start;
	}
	.form-error {
		color: var(--danger);
	}
	@media (max-width: 600px) {
		form {
			grid-template-columns: minmax(0, 1fr);
		}
	}
</style>
