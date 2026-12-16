<script lang="ts">
	import { listPath, manageList } from '#lib/features/events/manage.ts';
	import { page } from '$app/state';
	import { resolve } from '$app/paths';
	import ArrowRight from '@lucide/svelte/icons/arrow-right';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
</script>

<svelte:head><title>{page.status} — commit</title></svelte:head>

<Container page narrow>
	<section class="my-8">
		<Panel class="py-12 text-center max-[640px]:py-12">
			<PageTitle class="mb-5">
				{page.status === 409
					? 'Eventet kan inte ändras.'
					: page.status === 403
						? 'Du har inte tillgång.'
						: page.status === 404
							? 'Här var det tomt.'
							: 'Något gick fel.'}
			</PageTitle>
			<p class="mb-7 text-(--ui-muted)">
				{page.status === 404
					? 'Sidan eller eventet du letar efter kunde inte hittas.'
					: page.status === 409 || page.status === 403
						? page.error?.message
						: 'Försök igen om en stund.'}
			</p>
			{#if page.status === 409 && page.route.id?.startsWith('/host/')}
				<Button class="h-11 px-5" href={listPath(manageList(page.url))}
					>Till eventlistan <ArrowRight size={18} /></Button
				>
			{:else}
				<Button class="h-11 px-5" href={resolve('/')}
					>Till startsidan <ArrowRight size={18} /></Button
				>
			{/if}
		</Panel>
	</section>
</Container>
