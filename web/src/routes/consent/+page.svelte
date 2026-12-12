<script lang="ts">
	import PrivacyInfo from '#lib/features/users/components/PrivacyInfo.svelte';
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();
</script>

<svelte:head><title>Samtycke — commit</title></svelte:head>

<section class="page-container container" aria-labelledby="consent-heading">
	<h1 class="page-title" id="consent-heading">Välkommen, {data.user.nick}</h1>
	<div class="panel">
		<p>Innan du kan använda commit behöver du läsa hur dina personuppgifter hanteras.</p>
		<PrivacyInfo />
		<form method="POST">
			<button class="button" formaction="?/accept">Jag har läst och vill fortsätta</button>
			<button class="button button-secondary" formaction="?/decline">
				Avbryt och ta bort mitt konto
			</button>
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
	form {
		display: flex;
		flex-wrap: wrap;
		gap: 12px;
	}
</style>
