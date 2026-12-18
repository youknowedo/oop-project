<script lang="ts">
	import PrivacyInfo from '#lib/features/users/components/PrivacyInfo.svelte';
	import Container from '#lib/components/layout/Container.svelte';
	import PageTitle from '#lib/components/layout/PageTitle.svelte';
	import Panel from '#lib/components/layout/Panel.svelte';
</script>

<svelte:head><title>Personuppgifter — commit</title></svelte:head>

<Container as="section" page narrow aria-labelledby="privacy-heading">
	<PageTitle class="mb-8" id="privacy-heading">Personuppgifter</PageTitle>
	<Panel><PrivacyInfo /></Panel>
</Container>
