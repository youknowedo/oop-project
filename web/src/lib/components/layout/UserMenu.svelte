<script lang="ts">
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import * as Avatar from '#lib/components/ui/avatar/index.ts';
	import { Button } from '#lib/components/ui/button/index.ts';
	import * as DropdownMenu from '#lib/components/ui/dropdown-menu/index.ts';
	import { currentPath, withNext } from '#lib/return-path.ts';
	import type { User } from '#lib/features/users/types.ts';

	let { user }: { user: User } = $props();
	// Outside the menu, which is gone before a button in it could submit the form.
	let logout: HTMLFormElement;

	let initials = $derived(
		user.name
			.split(/\s+/)
			.filter(Boolean)
			.slice(0, 2)
			.map((part) => part[0].toUpperCase())
			.join('')
	);

	const item = 'cursor-pointer px-2.5 py-2';
</script>

<DropdownMenu.Root>
	<DropdownMenu.Trigger>
		{#snippet child({ props })}
			<Button
				{...props}
				variant="ghost"
				size="icon"
				class="size-[38px] rounded-full p-0"
				aria-label={`Konto: ${user.name}`}
			>
				<Avatar.Root class="size-full">
					{#if user.pictureUrl}
						<Avatar.Image src={user.pictureUrl} alt="" referrerpolicy="no-referrer" />
					{/if}
					<Avatar.Fallback class="font-bold">{initials}</Avatar.Fallback>
				</Avatar.Root>
			</Button>
		{/snippet}
	</DropdownMenu.Trigger>
	<DropdownMenu.Content align="end" sideOffset={8} class="w-52 p-1.5">
		<DropdownMenu.Item class={[item, 'font-medium']}>
			{#snippet child({ props })}
				<a {...props} href={resolve('/profile')} title={user.name}>
					<span class="truncate">{user.name}</span>
				</a>
			{/snippet}
		</DropdownMenu.Item>
		<DropdownMenu.Separator />
		{#if user.role === 'ORGANIZER' || user.role === 'ADMIN'}
			<DropdownMenu.Item class={item}>
				{#snippet child({ props })}
					<a {...props} href={resolve('/host')}>Mina event</a>
				{/snippet}
			</DropdownMenu.Item>
		{/if}
		{#if user.role === 'ADMIN'}
			<DropdownMenu.Item class={item}>
				{#snippet child({ props })}
					<a {...props} href={resolve('/admin')}>Alla event</a>
				{/snippet}
			</DropdownMenu.Item>
		{/if}
		<DropdownMenu.Item class={item} onSelect={() => logout.requestSubmit()}>
			Logga ut
		</DropdownMenu.Item>
	</DropdownMenu.Content>
</DropdownMenu.Root>

<form
	bind:this={logout}
	method="POST"
	action={withNext(`${resolve('/login')}?/logout`, currentPath(page.url))}
	hidden
></form>
