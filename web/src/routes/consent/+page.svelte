<script lang="ts">
	import { resolve } from '$app/paths';
	import { Button } from '#lib/components/ui/button/index.ts';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();
</script>

<svelte:head><title>Samtycke — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="consent-heading">
	<h1 class="page-title" id="consent-heading">Välkommen, {data.user.nick}</h1>
	<div class="panel">
		<p>
			Innan du kan använda commit behöver du läsa hur dina personuppgifter hanteras. Du hittar allt
			i <a href={resolve('/privacy')} target="_blank" rel="noopener"
				>information om personuppgifter</a
			>.
		</p>
		<form method="POST">
			<Button type="submit" class="h-11 px-5" formaction="?/accept">Fortsätt</Button>
			<Button type="submit" variant="destructive" class="h-11 px-5" formaction="?/decline"
				>Ta bort mitt konto</Button
			>
		</form>
	</div>
</section>

<style>
	.page-title {
		margin-bottom: 32px;
	}
	.panel {
		display: grid;
		gap: 20px;
		max-width: 620px;
	}
	p a {
		color: var(--primary);
		text-decoration: none;
		text-underline-offset: 4px;
	}
	p a:hover {
		text-decoration: underline;
	}
	form {
		display: flex;
		flex-wrap: wrap;
		gap: 12px;
	}
</style>
