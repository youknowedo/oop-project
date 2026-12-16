<script lang="ts">
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import { Button } from '#lib/components/ui/button/index.ts';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import { nextPath, withNext } from '#lib/return-path.ts';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();
	let next = $derived(nextPath(page.url));
</script>

<svelte:head><title>Samtycke — commit</title></svelte:head>

<Container as="section" page narrow aria-labelledby="consent-heading">
	<PageTitle class="mb-8" id="consent-heading">Välkommen, {data.user.nick}</PageTitle>
	<Panel class="grid gap-5">
		<p>
			Innan du kan använda commit behöver du läsa hur dina personuppgifter hanteras. Du hittar allt
			i <a
				class="text-primary no-underline underline-offset-4 hover:underline"
				href={resolve('/privacy')}
				target="_blank"
				rel="noopener">information om personuppgifter</a
			>.
		</p>
		<form class="flex flex-wrap gap-3" method="POST">
			<Button type="submit" class="h-11 px-5" formaction={withNext('?/accept', next)}
				>Fortsätt</Button
			>
			<Button type="submit" variant="destructive" class="h-11 px-5" formaction="?/decline"
				>Ta bort mitt konto</Button
			>
		</form>
	</Panel>
</Container>
