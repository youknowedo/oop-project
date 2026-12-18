<script lang="ts">
	import { page } from '$app/state';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import type { PageProps } from './$types';
	let { data, form }: PageProps = $props();
	/** Keep ?next= when posting to the login action. */
	let next = $derived(page.url.searchParams.get('next'));
	let action = $derived(next ? `?/login&next=${encodeURIComponent(next)}` : '?/login');
</script>

<svelte:head><title>Logga in — commit</title></svelte:head>

<Container page narrow>
	<section>
		<Panel class="grid gap-[18px]">
			<PageTitle>Logga in</PageTitle>
			{#if data.gammaFailed}
				<p class="text-(--danger)" role="alert">Inloggningen med Gamma gick inte. Försök igen.</p>
			{/if}
			{#if data.gammaUrl}
				<Button class="h-11 justify-self-start px-5" href={data.gammaUrl}>Logga in med Gamma</Button
				>
			{:else}
				<p>Inloggning med Gamma är inte påslagen på servern.</p>
			{/if}
			{#if data.devLogin}
				{#if form?.message}<p class="text-(--danger)" role="alert">{form.message}</p>{/if}
				<form class="flex flex-wrap gap-3" method="POST" {action}>
					<Button type="submit" variant="outline" class="h-11 px-5" name="userId" value="student"
						>Logga in som student</Button
					>
					<Button type="submit" variant="outline" class="h-11 px-5" name="userId" value="organizer"
						>Logga in som arrangör</Button
					>
					<Button type="submit" variant="outline" class="h-11 px-5" name="userId" value="admin"
						>Logga in som admin</Button
					>
				</form>
			{/if}
		</Panel>
	</section>
</Container>
