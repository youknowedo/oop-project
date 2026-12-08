<script lang="ts">
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import Icon from '#lib/components/ui/Icon.svelte';
	import UserMenu from '#lib/components/layout/UserMenu.svelte';
	let hostView = $derived(page.route.id?.startsWith('/host') ?? false);
</script>

<header class="site-header">
	<div class="header-inner container">
		<a class="brand" href={resolve('/')} aria-label="commit — till startsidan">
			commit<span class="brand-dot">.</span>
		</a>
		<nav aria-label="Huvudmeny">
			<a class="nav-link list-link" href={hostView ? resolve('/host') : `${resolve('/')}#events`}
				>{hostView ? 'Mina event' : 'Alla event'}</a
			>
			<a class="nav-link how-link" href={`${resolve('/')}#sa-funkar-det`}>Så funkar det</a>
			<a class="section-link" href="https://chalmers.it/"
				>IT-sektionen <Icon name="arrow-up-right" size={16} /></a
			>
			{#if page.data.user}
				<UserMenu user={page.data.user} />
			{:else}
				<a href={resolve('/login')}>Logga in</a>
			{/if}
		</nav>
	</div>
</header>

<style>
	.site-header {
		border-bottom: 1px solid var(--ui-border);
		background: var(--surface);
	}
	.header-inner {
		min-height: 84px;
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 24px;
	}
	.brand {
		font-size: 26px;
		font-weight: 800;
		letter-spacing: -1px;
		text-decoration: none;
	}
	.brand-dot {
		color: var(--brand-dark);
	}
	nav {
		display: flex;
		align-items: center;
		gap: 28px;
		font-size: 14px;
		font-weight: 550;
	}
	nav a {
		text-decoration: none;
	}
	nav a:hover {
		text-decoration: underline;
		text-underline-offset: 5px;
	}
	.section-link {
		display: flex;
		align-items: center;
		gap: 8px;
		border-right: 1px solid var(--ui-border);
		padding: 10px 24px 10px 0;
	}
	@media (max-width: 760px) {
		.section-link {
			display: none;
		}
	}
	@media (max-width: 640px) {
		.header-inner {
			min-height: 72px;
			gap: 16px;
		}
		nav {
			gap: 16px;
			font-size: 13px;
		}
		.how-link {
			display: none;
		}
		.section-link {
			padding-right: 16px;
		}
		.brand {
			font-size: 22px;
		}
	}
	@media (max-width: 440px) {
		.list-link {
			display: none;
		}
	}
</style>
