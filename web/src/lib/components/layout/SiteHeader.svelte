<script lang="ts">
	import { resolve } from '$app/paths';
	import { page } from '$app/state';
	import Icon from '#lib/components/ui/Icon.svelte';
	let hostView = $derived(page.route.id?.startsWith('/host') ?? false);
</script>

<header class="site-header">
	<div class="header-inner container">
		<a class="brand" href={resolve('/')} aria-label="IT event — till startsidan">
			<span class="brand-mark">it<span>_</span></span>
			<span>event<span class="brand-dot">.</span></span>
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
				<form class="account" method="POST" action={`${resolve('/login')}?/logout`}>
					<span class="user-name">{page.data.user.name}</span>
					<button class="link-button">Logga ut</button>
				</form>
			{:else}
				<a href={resolve('/login')}>Logga in</a>
			{/if}
			<div class="view-switch" role="group" aria-label="Välj prototypvy">
				<a href={resolve('/')} aria-current={!hostView ? 'true' : undefined}>Gäst</a>
				<a href={resolve('/host')} aria-current={hostView ? 'true' : undefined}>Arrangör</a>
			</div>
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
		display: inline-flex;
		align-items: center;
		gap: 11px;
		font-size: 26px;
		font-weight: 800;
		letter-spacing: -1px;
		text-decoration: none;
	}
	.brand-mark {
		width: 42px;
		height: 42px;
		display: grid;
		place-content: center;
		grid-auto-flow: column;
		background: var(--brand);
		border: 1px solid var(--ink);
		border-radius: 7px;
		font-size: 25px;
	}
	.brand-mark span {
		font-weight: 400;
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
		border-left: 1px solid var(--ui-border);
		padding: 10px 0 10px 24px;
	}
	.account {
		display: flex;
		align-items: center;
		gap: 12px;
	}
	.user-name {
		color: var(--ui-muted);
	}
	.link-button {
		padding: 0;
		border: 0;
		background: none;
		font-weight: inherit;
	}
	.link-button:hover {
		text-decoration: underline;
		text-underline-offset: 5px;
	}
	.view-switch {
		display: inline-flex;
		padding: 3px;
		border: 1px solid var(--ui-border);
		border-radius: 6px;
		background: var(--ui-background);
	}
	.view-switch a {
		padding: 8px 12px;
		border-radius: 3px;
	}
	.view-switch a[aria-current] {
		background: var(--ink);
		color: var(--surface);
	}
	@media (max-width: 880px) {
		.user-name {
			display: none;
		}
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
			padding-left: 16px;
		}
		.brand {
			font-size: 22px;
			gap: 8px;
		}
		.brand-mark {
			width: 35px;
			height: 35px;
			font-size: 22px;
		}
	}
	@media (max-width: 440px) {
		.list-link {
			display: none;
		}
	}
</style>
