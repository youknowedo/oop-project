<script lang="ts">
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import { Button } from '#lib/components/ui/button/index.ts';
	import Icon from '#lib/components/ui/Icon.svelte';
	import { Separator } from '#lib/components/ui/separator/index.ts';
	import UserMenu from '#lib/components/layout/UserMenu.svelte';
	let hostView = $derived(page.route.id?.startsWith('/host') ?? false);
</script>

<header class="border-b bg-(--surface)">
	<div
		class="container flex min-h-[84px] items-center justify-between gap-6 max-[640px]:min-h-[72px] max-[640px]:gap-4"
	>
		<a
			class="text-[26px] font-extrabold tracking-[-1px] no-underline max-[640px]:text-[22px]"
			href={resolve('/')}
			aria-label="commit — till startsidan"
		>
			commit<span class="text-(--brand-dark)">.</span>
		</a>
		<nav class="flex items-center gap-7 max-[640px]:gap-4" aria-label="Huvudmeny">
			<Button
				variant="link"
				class="px-0 text-(--ink) max-[440px]:hidden"
				href={hostView ? resolve('/host') : `${resolve('/')}#events`}
				>{hostView ? 'Mina event' : 'Alla event'}</Button
			>
			<Button
				variant="link"
				class="px-0 text-(--ink) max-[760px]:hidden"
				href="https://chalmers.it/">IT-sektionen <Icon name="arrow-up-right" size={16} /></Button
			>
			<Separator orientation="vertical" class="h-8 self-center max-[760px]:hidden" />
			{#if page.data.user}
				<UserMenu user={page.data.user} />
			{:else}
				<Button variant="outline" href={resolve('/login')}>Logga in</Button>
			{/if}
		</nav>
	</div>
</header>
