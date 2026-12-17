<script lang="ts">
	import { deserialize } from '$app/forms';
	import { invalidateAll } from '$app/navigation';
	import { resolve } from '$app/paths';
	import { onDestroy } from 'svelte';
	import type QrScannerType from 'qr-scanner';
	import { Button } from '#lib/components/ui/button/index.ts';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import ParticipantTable from '#lib/features/events/components/ParticipantTable.svelte';
	import ArrowLeft from '@lucide/svelte/icons/arrow-left';
	import Camera from '@lucide/svelte/icons/camera';
	import type { CheckInResult, Participant } from '#lib/features/events/types.ts';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();

	let video = $state<HTMLVideoElement>();
	let scanner: QrScannerType | undefined;
	let camera = $state<'off' | 'starting' | 'on'>('off');
	let cameraError = $state('');
	let result = $state<CheckInResult>();
	let scanError = $state('');

	// The camera reports the same code many times a second, so a code is only sent again once it has
	// been out of view for a while. Otherwise a guest who holds their phone up would see their own
	// check-in turn into "already checked in".
	const REPEAT_AFTER_MS = 4000;
	let sending = false;
	let lastCode = '';
	let lastSeen = 0;

	let attendees = $derived(data.signUps.attendees);
	// The same rows as on the event page.
	let people = $derived([
		...attendees,
		...data.signUps.noShows.map((person) => ({ ...person, noShow: true }))
	]);
	let arrived = $derived(attendees.filter((person) => person.checkedIn).length);

	const outcomes = {
		CHECKED_IN: { title: 'Incheckad', tone: 'border-green-600 bg-green-50 text-green-900' },
		ALREADY_CHECKED_IN: {
			title: 'Redan incheckad',
			tone: 'border-amber-500 bg-amber-50 text-amber-900'
		},
		QUEUED: { title: 'Står i kön, har ingen plats', tone: 'border-red-600 bg-red-50 text-red-900' },
		NOT_SIGNED_UP: { title: 'Inte anmäld', tone: 'border-red-600 bg-red-50 text-red-900' },
		EXPIRED: { title: 'Koden har gått ut', tone: 'border-red-600 bg-red-50 text-red-900' },
		INVALID: {
			title: 'Ingen kod från kårappen',
			tone: 'border-red-600 bg-red-50 text-red-900'
		}
	};

	const hints: Partial<Record<CheckInResult['outcome'], string>> = {
		NOT_SIGNED_UP: 'Står personen i listan nedan kan du checka in hen där.',
		EXPIRED: 'Be gästen öppna sin QR-kod i kårappen igen. En skärmbild fungerar inte.',
		INVALID: 'Be gästen öppna ”Personlig QR-kod” i kårappen.'
	};

	// The time of day from a wall-clock time like 2026-12-17T19:42:10.
	const clock = (time: string) => time.slice(11, 16);
	const isUnpaid = (guest: Participant) =>
		!guest.paid && (guest.ticket ? guest.ticket.price > 0 : (data.event.price ?? 0) > 0);

	async function send(code: string) {
		const now = Date.now();
		if (code === lastCode && now - lastSeen < REPEAT_AFTER_MS) {
			lastSeen = now;
			return;
		}
		if (sending) return;
		sending = true;
		lastCode = code;
		lastSeen = now;
		scanError = '';
		try {
			const body = new FormData();
			body.set('code', code);
			const response = await fetch('?/scan', {
				method: 'POST',
				headers: { 'x-sveltekit-action': 'true' },
				body
			});
			const action = deserialize(await response.text());
			if (action.type === 'success') {
				result = action.data?.result as CheckInResult;
				navigator.vibrate?.(result.outcome === 'CHECKED_IN' ? 100 : [100, 80, 100]);
				await invalidateAll();
			} else if (action.type === 'redirect') {
				location.assign(action.location);
			} else {
				result = undefined;
				scanError =
					(action.type === 'failure' && (action.data?.message as string)) ||
					'Det gick inte att checka in. Försök igen.';
			}
		} catch {
			result = undefined;
			scanError = 'Ingen kontakt med servern. Kontrollera uppkopplingen.';
		} finally {
			sending = false;
		}
	}

	async function start() {
		if (!video || camera !== 'off') return;
		camera = 'starting';
		cameraError = '';
		try {
			const { default: QrScanner } = await import('qr-scanner');
			scanner = new QrScanner(video, (scanned) => void send(scanned.data), {
				preferredCamera: 'environment',
				highlightScanRegion: true,
				returnDetailedScanResult: true
			});
			await scanner.start();
			camera = 'on';
		} catch {
			stop();
			cameraError =
				'Kameran kunde inte startas. Tillåt kameran i webbläsaren, eller checka in från listan.';
		}
	}

	function stop() {
		scanner?.destroy();
		scanner = undefined;
		camera = 'off';
	}

	onDestroy(() => scanner?.destroy());
</script>

<svelte:head><title>Checka in: {data.event.title} — commit</title></svelte:head>

<Container page narrow>
	<Button
		variant="link"
		class="mb-8 h-auto px-0 text-(--ui-muted)"
		href={resolve('/events/[id]', { id: data.event.id })}
		><ArrowLeft size={17} />{data.event.title}</Button
	>
	<PageTitle class="mb-2">Checka in</PageTitle>
	<p class="mb-6 text-sm text-(--ui-muted)">{arrived} av {people.length} här</p>

	<div
		class={['relative overflow-hidden rounded-xl border bg-black', camera === 'off' && 'hidden']}
	>
		<!-- svelte-ignore a11y_media_has_caption -->
		<video bind:this={video} class="aspect-square w-full object-cover" playsinline></video>
	</div>
	{#if camera === 'off'}
		<Button class="h-12 w-full" onclick={start}><Camera />Skanna QR-kod från kårappen</Button>
	{:else}
		<Button class="mt-3 h-11 w-full" variant="outline" onclick={stop}>Stäng av kameran</Button>
	{/if}
	{#if cameraError}
		<p class="mt-3 text-sm text-(--danger)" role="alert">{cameraError}</p>
	{/if}

	<div aria-live="polite">
		{#if scanError}
			<p class="mt-4 rounded-xl border border-red-600 bg-red-50 p-4 text-red-900">{scanError}</p>
		{:else if result}
			{@const { title, tone } = outcomes[result.outcome]}
			<div class={['mt-4 grid gap-1 rounded-xl border-2 p-4', tone]}>
				<p class="text-sm font-[550]">
					{result.outcome === 'ALREADY_CHECKED_IN' && result.checkedInAt
						? `${title} kl. ${clock(result.checkedInAt)}`
						: title}
				</p>
				{#if result.guest}
					<p class="text-2xl font-[550]">{result.guest.userName}</p>
					{#if result.guest.ticket}<p class="text-sm">{result.guest.ticket.name}</p>{/if}
					{#if result.guest.foodPreferences.length}
						<p class="text-sm">{result.guest.foodPreferences.join(', ')}</p>
					{/if}
					{#if isUnpaid(result.guest)}
						<p class="mt-1 text-sm font-[550]">Inte markerad som betald</p>
					{/if}
				{/if}
				{#if hints[result.outcome]}<p class="text-sm">{hints[result.outcome]}</p>{/if}
			</div>
		{/if}
	</div>

	<section class="mt-10 min-w-0" aria-labelledby="guests-heading">
		<h2 class="mb-4 text-xl tracking-tight" id="guests-heading">Deltagare</h2>
		{#if people.length}
			<ParticipantTable
				{people}
				questions={data.signUps.questions}
				sortable
				eventId={data.event.id}
				paymentStatus
				removable
				attendance
				price={data.event.price}
			/>
		{:else}
			<p class="text-sm text-(--ui-muted)">Inga deltagare.</p>
		{/if}
	</section>
</Container>
