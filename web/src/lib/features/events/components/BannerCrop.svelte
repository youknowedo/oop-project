<script lang="ts">
	import { onMount } from 'svelte';
	import RotateCcw from '@lucide/svelte/icons/rotate-ccw';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { cropGeometry, type CropSettings } from '../bannerCrop.ts';
	import { bannerHeight as height, bannerWidth as width, maxBannerBytes } from '../types.ts';

	let {
		image,
		file,
		initial,
		onApply,
		onCancel
	}: {
		image: ImageBitmap;
		file: File;
		initial?: CropSettings;
		onApply: (file: File, settings: CropSettings) => void;
		onCancel: () => void;
	} = $props();

	let dialog: HTMLDialogElement;
	let preview: HTMLCanvasElement;
	let area: HTMLButtonElement;
	let areaWidth = $state(1);
	let areaHeight = $state(1);
	let zoom = $state(1);
	let angle = $state(0);
	let frame = $state({ x: 0, y: 0 });
	let dragging = $state(false);
	let saving = $state(false);
	let error = $state('');
	let offsetX = 0;
	let offsetY = 0;

	const background = '#1e293b';
	let geometry = $derived(cropGeometry(image, angle, zoom));
	let { cropWidth, cropHeight } = $derived(geometry);
	// Reserve room for every angle so turning the photo never resizes the preview.
	let fit = $derived(Math.min(areaWidth, areaHeight) / Math.hypot(image.width, image.height));

	onMount(() => {
		if (initial) {
			angle = initial.angle;
			zoom = initial.zoom;
			frame = initial.center;
		}
		const ratio = Math.min(1, 1600 / Math.max(image.width, image.height));
		preview.width = Math.max(1, Math.round(image.width * ratio));
		preview.height = Math.max(1, Math.round(image.height * ratio));
		preview.getContext('2d')!.drawImage(image, 0, 0, preview.width, preview.height);
		dialog.showModal();
		return () => image.close();
	});

	function moveTo(x: number, y: number) {
		frame = geometry.clamp(x, y);
	}

	function changeZoom(next: number) {
		zoom = next;
		moveTo(frame.x, frame.y);
	}

	function reset() {
		zoom = 1;
		angle = 0;
		frame = { x: 0, y: 0 };
	}

	function position(event: PointerEvent) {
		const rect = area.getBoundingClientRect();
		return {
			x: (event.clientX - rect.left - rect.width / 2) / fit,
			y: (event.clientY - rect.top - rect.height / 2) / fit
		};
	}

	function start(event: PointerEvent & { currentTarget: HTMLButtonElement }) {
		if (!event.isPrimary || event.button !== 0) return;
		event.currentTarget.setPointerCapture(event.pointerId);
		const { x, y } = position(event);
		// Clicking the dimmed area centres the frame there. Dragging inside keeps the grip point.
		if (Math.abs(x - frame.x) > cropWidth / 2 || Math.abs(y - frame.y) > cropHeight / 2) {
			moveTo(x, y);
		}
		offsetX = x - frame.x;
		offsetY = y - frame.y;
		dragging = true;
	}

	function drag(event: PointerEvent) {
		if (!dragging || !event.isPrimary) return;
		const { x, y } = position(event);
		moveTo(x - offsetX, y - offsetY);
	}

	function move(event: KeyboardEvent) {
		const step = (event.shiftKey ? 40 : 8) * geometry.scale;
		const { x, y } = frame;
		switch (event.key) {
			case 'ArrowLeft':
				moveTo(x - step, y);
				break;
			case 'ArrowRight':
				moveTo(x + step, y);
				break;
			case 'ArrowUp':
				moveTo(x, y - step);
				break;
			case 'ArrowDown':
				moveTo(x, y + step);
				break;
			default:
				return;
		}
		event.preventDefault();
	}

	function apply() {
		saving = true;
		const canvas = document.createElement('canvas');
		canvas.width = width;
		canvas.height = height;
		const context = canvas.getContext('2d')!;
		context.rect(0, 0, width, height);
		context.translate(width / 2, height / 2);
		context.scale(1 / geometry.scale, 1 / geometry.scale);
		context.translate(-frame.x, -frame.y);
		context.rotate(geometry.radians);
		// Fill only the gaps outside the photo, preserving transparency inside it.
		context.rect(-image.width / 2, -image.height / 2, image.width, image.height);
		context.fillStyle = background;
		context.fill('evenodd');
		context.drawImage(image, -image.width / 2, -image.height / 2);
		canvas.toBlob(
			(blob) => {
				if (!dialog?.open) return;
				saving = false;
				if (!blob || blob.size > maxBannerBytes) {
					error = 'Bilden kunde inte sparas. Prova ett annat utsnitt eller välj en annan bild.';
					return;
				}
				const name = blob.type === file.type ? file.name : 'banner.png';
				dialog.close();
				onApply(new File([blob], name, { type: blob.type }), {
					angle,
					zoom,
					center: { ...frame }
				});
			},
			file.type,
			0.94
		);
	}
</script>

<dialog
	bind:this={dialog}
	aria-labelledby="crop-title"
	aria-describedby="crop-help"
	oncancel={onCancel}
	class="m-auto w-3xl max-w-[94vw] rounded-xl border bg-background p-4 text-foreground shadow-xl backdrop:bg-black/55 sm:p-6"
>
	<div class="flex flex-wrap items-baseline justify-between gap-1">
		<h2 id="crop-title" class="text-xl font-semibold">Beskär banner</h2>
		<span class="text-sm text-(--ui-muted)"
			>{image.width} × {image.height} → {width} × {height} px</span
		>
	</div>
	<p id="crop-help" class="mt-2 mb-4 text-sm text-(--ui-muted)">
		Dra ramen eller flytta den med piltangenterna. Zooma in om du vill undvika mörka hörn när du
		vinklar bilden.
	</p>
	<button
		type="button"
		aria-label="Flytta utsnittet"
		aria-describedby="crop-help"
		class="relative block h-[clamp(10rem,46dvh,30rem)] w-full cursor-crosshair touch-none overflow-hidden rounded-md select-none active:cursor-grabbing"
		style:background-color={background}
		bind:this={area}
		bind:clientWidth={areaWidth}
		bind:clientHeight={areaHeight}
		onpointerdown={start}
		onpointermove={drag}
		onlostpointercapture={() => (dragging = false)}
		onkeydown={move}
		disabled={saving}
	>
		<canvas
			bind:this={preview}
			class="absolute top-1/2 left-1/2 max-w-none"
			style:width={`${image.width * fit}px`}
			style:height={`${image.height * fit}px`}
			style:transform={`translate(-50%, -50%) rotate(${angle}deg)`}
		></canvas>
		<span
			class="absolute cursor-grab border-2 border-white shadow-[0_0_0_100vmax_rgb(0_0_0/55%)] active:cursor-grabbing"
			style:left={`${areaWidth / 2 + (frame.x - cropWidth / 2) * fit}px`}
			style:top={`${areaHeight / 2 + (frame.y - cropHeight / 2) * fit}px`}
			style:width={`${cropWidth * fit}px`}
			style:height={`${cropHeight * fit}px`}
		>
			{#if dragging}
				<span class="absolute inset-x-1/3 inset-y-0 border-x border-white/60"></span>
				<span class="absolute inset-x-0 inset-y-1/3 border-y border-white/60"></span>
			{/if}
		</span>
	</button>
	<div class="mt-3 grid grid-cols-[auto_1fr_3.5rem] items-center gap-x-3 gap-y-1 text-sm">
		<label for="banner-zoom">Zoom</label>
		<input
			id="banner-zoom"
			class="h-8 w-full min-w-0 cursor-pointer accent-(--brand-dark)"
			type="range"
			min="1"
			max="4"
			step="0.01"
			value={zoom}
			oninput={(event) => changeZoom(event.currentTarget.valueAsNumber)}
			disabled={saving}
		/>
		<output for="banner-zoom" class="text-right tabular-nums">{Math.round(zoom * 100)} %</output>
		<label for="banner-angle">Vinkel</label>
		<input
			id="banner-angle"
			class="h-8 w-full min-w-0 cursor-pointer accent-(--brand-dark)"
			type="range"
			min="-180"
			max="180"
			step="1"
			bind:value={angle}
			disabled={saving}
		/>
		<output for="banner-angle" class="text-right tabular-nums">{angle}°</output>
	</div>
	{#if error}<p role="alert" class="mt-2 text-sm text-destructive">{error}</p>{/if}
	<div class="mt-4 flex flex-wrap items-center gap-2">
		<Button
			class="mr-auto"
			variant="ghost"
			aria-label="Återställ utsnitt"
			onclick={reset}
			disabled={saving}
		>
			<RotateCcw aria-hidden="true" /><span class="hidden sm:inline">Återställ</span>
		</Button>
		<Button class="h-10" variant="outline" onclick={onCancel}>Avbryt</Button>
		<Button class="h-10 px-4" onclick={apply} disabled={saving}>Använd utsnitt</Button>
	</div>
</dialog>
