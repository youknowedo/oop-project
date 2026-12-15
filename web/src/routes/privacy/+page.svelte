<script lang="ts">
	import PrivacyInfo from '#lib/features/users/components/PrivacyInfo.svelte';
</script>

<svelte:head><title>Personuppgifter — commit</title></svelte:head>

<section class="page-container container-narrow container" aria-labelledby="privacy-heading">
	<h1 class="page-title" id="privacy-heading">Personuppgifter</h1>
	<div class="panel"><PrivacyInfo /></div>
</section>

<style>
	.page-title {
		margin-bottom: 32px;
	}
</style>
