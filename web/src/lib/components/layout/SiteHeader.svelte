<script lang="ts">
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { currentPath, nextPath, withNext } from '#lib/return-path.ts';
	import ArrowUpRight from '@lucide/svelte/icons/arrow-up-right';
	import { Separator } from '#lib/components/ui/separator/index.ts';
	import Container from '#lib/components/layout/Container.svelte';
	import UserMenu from '#lib/components/layout/UserMenu.svelte';

	/** Come back to this page after logging in, unless already on the login page. */
	let loginHref = $derived(
		withNext(
			resolve('/login'),
			page.route.id === '/login' ? nextPath(page.url) : currentPath(page.url)
		)
	);
</script>

<header class="border-b bg-(--surface)">
	<Container
		class="flex min-h-[84px] items-center justify-between gap-6 max-[640px]:min-h-[72px] max-[640px]:gap-4"
	>
		<a
			class="text-[26px] font-extrabold tracking-[-1px] no-underline max-[640px]:text-[22px]"
			href={resolve('/')}
			aria-label="commit — till startsidan"
		>
			commit<span class="text-(--brand-dark)">.</span>
		</a>
		<nav class="flex items-center gap-7 max-[640px]:gap-4" aria-label="Huvudmeny">
			{#if page.data.user}
				<Button variant="link" class="px-0 text-(--ink)" href={resolve('/signups')}
					>Mina anmälningar</Button
				>
			{/if}
			<Button
				variant="link"
				class="px-0 text-(--ink) max-[760px]:hidden"
				href="https://chalmers.it/">IT-sektionen <ArrowUpRight size={16} /></Button
			>
			<Separator
				orientation="vertical"
				class="h-8 data-[orientation=vertical]:self-center max-[760px]:hidden"
			/>
			{#if page.data.user}
				<UserMenu user={page.data.user} />
			{:else}
				<Button class="h-11 px-5" href={loginHref}>Logga in</Button>
			{/if}
		</nav>
	</Container>
</header>
