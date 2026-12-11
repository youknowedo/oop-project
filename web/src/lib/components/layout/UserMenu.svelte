<script lang="ts">
	import { afterNavigate } from '$app/navigation';
	import { resolve } from '$app/paths';
	import type { User } from '#lib/features/users/types.ts';

	let { user }: { user: User } = $props();
	let open = $state(false);
	let root: HTMLDivElement;
	// The address of a picture that could not be loaded, so the initials are shown instead.
	let failedPicture = $state<string>();

	let initials = $derived(
		user.name
			.split(/\s+/)
			.filter(Boolean)
			.slice(0, 2)
			.map((part) => part[0].toUpperCase())
			.join('')
	);

	afterNavigate(() => (open = false));

	function closeOnOutsideClick(event: MouseEvent) {
		if (open && !root.contains(event.target as Node)) open = false;
	}

	function closeOnEscape(event: KeyboardEvent) {
		if (open && event.key === 'Escape') {
			open = false;
			root.querySelector('button')?.focus();
		}
	}
</script>

<svelte:window onclick={closeOnOutsideClick} onkeydown={closeOnEscape} />

<div class="user-menu" bind:this={root}>
	<button
		class="avatar"
		aria-haspopup="true"
		aria-expanded={open}
		aria-controls="user-menu-panel"
		aria-label={`Konto: ${user.name}`}
		onclick={() => (open = !open)}
	>
		{#if user.pictureUrl && user.pictureUrl !== failedPicture}
			<img
				src={user.pictureUrl}
				alt=""
				referrerpolicy="no-referrer"
				onerror={() => (failedPicture = user.pictureUrl ?? undefined)}
			/>
		{:else}
			{initials}
		{/if}
	</button>
	{#if open}
		<div class="panel" id="user-menu-panel">
			<p class="name">{user.name}</p>
			<a class="item" href={resolve('/profil')}>Profil</a>
			<a class="item" href={resolve('/anmalningar')}>Mina anmälningar</a>
			{#if user.role === 'ORGANIZER'}
				<a class="item" href={resolve('/host')}>Mina event</a>
			{/if}
			<form method="POST" action={`${resolve('/login')}?/logout`}>
				<button class="item">Logga ut</button>
			</form>
		</div>
	{/if}
</div>

<style>
	.user-menu {
		position: relative;
	}
	.avatar {
		position: relative;
		width: 38px;
		height: 38px;
		display: grid;
		place-content: center;
		padding: 0;
		border: 1px solid var(--ink);
		border-radius: 50%;
		background: var(--brand);
		color: var(--ink);
		font-size: 14px;
		font-weight: 700;
		cursor: pointer;
		overflow: hidden;
	}
	/* Out of the grid, whose track follows the picture's own shape and would not fill the circle. */
	.avatar img {
		position: absolute;
		inset: 0;
		width: 100%;
		height: 100%;
		object-fit: cover;
	}
	.avatar:hover,
	.avatar[aria-expanded='true'] {
		background: var(--brand-soft);
	}
	.panel {
		position: absolute;
		top: calc(100% + 8px);
		right: 0;
		z-index: 10;
		min-width: 200px;
		padding: 6px;
		border: 1px solid var(--ui-border);
		border-radius: var(--ui-radius);
		background: var(--surface);
		box-shadow: 0 8px 24px rgb(28 48 50 / 0.12);
	}
	.name {
		margin: 0;
		padding: 8px 10px 10px;
		border-bottom: 1px solid var(--ui-border);
		margin-bottom: 6px;
		color: var(--ui-muted);
		font-weight: 550;
	}
	form {
		margin: 0;
	}
	.item {
		display: block;
		width: 100%;
		padding: 9px 10px;
		border: 0;
		border-radius: 4px;
		background: none;
		color: var(--ink);
		font: inherit;
		text-align: left;
		text-decoration: none;
		cursor: pointer;
	}
	.item:hover {
		background: var(--ui-background);
		text-decoration: none;
	}
</style>
