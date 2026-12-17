<script lang="ts">
	import { onDestroy } from 'svelte';
	import X from '@lucide/svelte/icons/x';
	import ImagePlus from '@lucide/svelte/icons/image-plus';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import type { CropSettings } from '../bannerCrop.ts';
	import { bannerHeight, bannerTypes, bannerWidth, maxBannerBytes } from '../types.ts';
	import BannerCrop from './BannerCrop.svelte';

	let { existing }: { existing?: string } = $props();
	let input: HTMLInputElement;
	let selected = $state<File>();
	let original = $state<File>();
	let adjustments = $state.raw<CropSettings>();
	let preview = $state<string>();
	let removeBanner = $state(false);
	let current = $derived(preview ?? (removeBanner ? undefined : existing));
	let pending = $state.raw<{ image: ImageBitmap; file: File }>();
	let loading = $state(false);
	let error = $state('');

	/** Only the confirmed file belongs in the event form, including when a replacement is cancelled. */
	function setUpload(file?: File) {
		const transfer = new DataTransfer();
		if (file) transfer.items.add(file);
		input.files = transfer.files;
	}

	/** Keeps the original for future edits to avoid cropping a cropped image. */
	function select(file?: File, settings?: CropSettings) {
		setUpload(file);

		original = settings ? pending?.file : file;
		adjustments = settings;
		selected = file;
		if (preview) URL.revokeObjectURL(preview);
		preview = file && URL.createObjectURL(file);
		removeBanner = false;
		error = '';
		pending = undefined;
	}

	onDestroy(() => {
		if (preview) URL.revokeObjectURL(preview);
	});

	function choose() {
		const file = input.files?.[0];
		setUpload(selected);
		if (file) openImage(file);
	}

	async function openImage(file: File, edit = false) {
		if (loading) return;
		if (!bannerTypes.includes(file.type) || file.size > maxBannerBytes) {
			error = 'Välj en JPEG-, PNG- eller WebP-bild på högst 2 MB.';
			return;
		}

		error = '';
		loading = true;
		input.setCustomValidity('Vänta medan bilden läses in.');
		try {
			const image = await createImageBitmap(file);
			if (!input) {
				image.close();
				return;
			}
			if (!edit && image.width === bannerWidth && image.height === bannerHeight) {
				image.close();
				select(file);
			} else {
				pending = { image, file };
			}
		} catch {
			error = 'Bilden kunde inte läsas. Välj en annan bild.';
		} finally {
			loading = false;
			input?.setCustomValidity('');
		}
	}
</script>

<div class="grid min-w-0 gap-2.5 sm:col-span-2">
	<div class="flex flex-wrap items-baseline justify-between gap-1">
		<Label for="banner">Banner (valfri)</Label>
		<span class="text-sm font-medium">{bannerWidth} × {bannerHeight} px (3:1)</span>
	</div>
	{#if current}<div class="relative">
			<img
				class="aspect-3/1 w-full rounded-md object-cover"
				src={current}
				alt="Förhandsvisning av bannern"
			/>
			<Button
				type="button"
				variant="outline"
				size="icon"
				class="absolute top-2 right-2 rounded-full bg-card"
				aria-label="Ta bort bannern"
				disabled={loading}
				onclick={() => {
					select();
					removeBanner = true;
				}}><X /></Button
			>
		</div>{/if}
	{#if removeBanner && existing}<input type="hidden" name="removeBanner" value="on" />{/if}

	<div class="flex flex-wrap items-center gap-3">
		<input
			bind:this={input}
			id="banner"
			class="peer sr-only"
			type="file"
			name="banner"
			accept={bannerTypes.join(',')}
			aria-describedby="banner-hint"
			onchange={choose}
		/>
		<label
			for="banner"
			class="inline-flex h-10 w-full cursor-pointer items-center justify-center gap-2 rounded-lg border border-(--brand-border) bg-(--brand-soft) px-4 text-sm font-medium text-(--brand-dark) peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 hover:border-(--brand-dark) sm:w-auto"
		>
			<ImagePlus size={17} aria-hidden="true" />
			{loading ? 'Läser in…' : current ? 'Byt bild' : 'Välj bild'}
		</label>
		{#if original}
			<Button
				class="h-10 px-4"
				onclick={() => original && openImage(original, true)}
				disabled={loading}>Justera bild</Button
			>
			{#if existing}
				<Button variant="outline" class="h-10 px-4" disabled={loading} onclick={() => select()}
					>Ångra bildval</Button
				>
			{/if}
		{/if}
	</div>
	<p id="banner-hint" class="text-xs text-(--ui-muted)">
		JPEG, PNG eller WebP, högst 2 MB. Du kan beskära och vinkla bilden.
	</p>
	{#if error}<p role="alert" class="text-sm text-destructive">{error}</p>{/if}
</div>

{#if pending}
	<BannerCrop
		image={pending.image}
		file={pending.file}
		initial={pending.file === original ? adjustments : undefined}
		onApply={select}
		onCancel={() => (pending = undefined)}
	/>
{/if}
