<script lang="ts">
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import { Button } from '#lib/components/ui/button/index.ts';
	import Icon from '#lib/components/ui/Icon.svelte';
	import { Separator } from '#lib/components/ui/separator/index.ts';
	import UserMenu from '#lib/components/layout/UserMenu.svelte';

	let canManageEvents = $derived(
		page.data.user?.role === 'ORGANIZER' || page.data.user?.role === 'ADMIN'
	);
</script>

<header class="border-b bg-(--surface)">
	<div
		class={[
			'container flex min-h-[84px] items-center gap-x-6 max-[640px]:min-h-[72px] max-[640px]:gap-x-4',
			canManageEvents && 'max-[900px]:flex-wrap max-[900px]:gap-y-2 max-[900px]:py-3'
		]}
	>
		<a
			class="text-[26px] font-extrabold tracking-[-1px] no-underline max-[640px]:text-[22px]"
			href={resolve('/')}
			aria-label="commit — till startsidan"
		>
			commit<span class="text-(--brand-dark)">.</span>
		</a>
		{#if canManageEvents}
			<nav
				class="flex items-center gap-4 max-[900px]:order-last max-[900px]:w-full"
				aria-label="Arrangör"
			>
				<a class="button" href={resolve('/host/skapa')}>
					<Icon name="plus" size={18} /> Lägg upp event
				</a>
				<a class="text-link min-h-11 px-1" href={resolve('/host')}>Mina event</a>
			</nav>
		{/if}
		<nav class="ml-auto flex items-center gap-7 max-[640px]:gap-4" aria-label="Huvudmeny">
			{#if page.data.user}
				<Button variant="link" class="px-0 text-(--ink)" href={resolve('/anmalningar')}
					>Mina anmälningar</Button
				>
			{/if}
			<Button
				variant="link"
				class="px-0 text-(--ink) max-[760px]:hidden"
				href="https://chalmers.it/"
				target="_blank"
				rel="noopener"
			>
				IT-sektionen <Icon name="arrow-up-right" size={16} />
				<span class="sr-only">(öppnas i ny flik)</span>
			</Button>
			<Separator
				orientation="vertical"
				class="h-8 data-[orientation=vertical]:self-center max-[760px]:hidden"
			/>
			{#if page.data.user}
				<UserMenu user={page.data.user} />
			{:else}
				<Button class="h-11 px-5" href={resolve('/login')}>Logga in</Button>
			{/if}
		</nav>
	</div>
</header>
