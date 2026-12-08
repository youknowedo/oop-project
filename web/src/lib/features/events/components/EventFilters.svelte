<script lang="ts">
	import { afterNavigate, beforeNavigate } from '$app/navigation';
	import { onDestroy, untrack } from 'svelte';
	import Icon from '#lib/components/ui/Icon.svelte';
	import { eventCategoryLabels, type EventFilters } from '../types';

	let { filters, error, action }: { filters: EventFilters; error: string; action: string } =
		$props();
	let form: HTMLFormElement;
	let values = $state(untrack(() => ({ ...filters })));
	let searchTimer: ReturnType<typeof setTimeout> | undefined;

	function cancelPendingSearch() {
		clearTimeout(searchTimer);
	}

	function submitFilters() {
		cancelPendingSearch();
		form.requestSubmit();
	}

	function scheduleSearch(event: Event) {
		cancelPendingSearch();
		if (event instanceof InputEvent && event.isComposing) return;
		searchTimer = setTimeout(submitFilters, 300);
	}

	beforeNavigate(cancelPendingSearch);
	afterNavigate(({ type }) => {
		// Form responses can arrive while a newer edit is still waiting to submit.
		if (type !== 'form') values = { ...filters };
	});
	onDestroy(cancelPendingSearch);
</script>

<form
	bind:this={form}
	method="GET"
	{action}
	data-sveltekit-reset="false"
	data-sveltekit-replacestate
	aria-label="Sök och filtrera event"
>
	<label class="search">
		Sök event
		<input
			type="search"
			name="q"
			bind:value={values.q}
			oninput={scheduleSearch}
			placeholder="Namn, plats eller beskrivning"
		/>
	</label>
	<label>
		Kategori
		<select name="category" bind:value={values.category} onchange={submitFilters}>
			<option value="">Alla kategorier</option>
			{#each Object.entries(eventCategoryLabels) as [value, label] (value)}
				<option {value}>{label}</option>
			{/each}
		</select>
	</label>
	<label>
		Från datum
		<input type="date" name="from" bind:value={values.from} onchange={submitFilters} />
	</label>
	<label>
		Till datum
		<input type="date" name="to" bind:value={values.to} onchange={submitFilters} />
	</label>
	<div class="actions">
		<button class="button" type="submit"><Icon name="search" size={17} />Sök</button>
		{#if filters.q || filters.category || filters.from || filters.to}
			<a class="button button-secondary" href={action}>
				<Icon name="close" size={17} />Rensa sökning och filter
			</a>
		{/if}
	</div>
	{#if error}<p class="form-error" role="alert">{error}</p>{/if}
</form>

<style>
	form {
		display: grid;
		grid-template-columns: minmax(0, 2fr) minmax(0, 1.2fr) repeat(2, minmax(0, 1fr));
		align-items: end;
		gap: 12px;
	}
	label {
		min-width: 0;
		display: grid;
		gap: 6px;
		color: var(--ui-muted);
		font-size: 13px;
	}
	input,
	select {
		min-width: 0;
		width: 100%;
		min-height: 46px;
		padding: 10px 12px;
		border: 1px solid var(--ui-border);
		border-radius: 5px;
		background: var(--surface);
		color: var(--ink);
		font-size: 14px;
	}
	.actions,
	.form-error {
		grid-column: 1 / -1;
	}
	.actions {
		display: flex;
		flex-wrap: wrap;
		gap: 12px;
	}
	.form-error {
		color: var(--danger);
	}
	@media (max-width: 850px) {
		form {
			grid-template-columns: repeat(2, minmax(0, 1fr));
		}
		.search {
			grid-column: 1 / -1;
		}
	}
	@media (max-width: 420px) {
		form {
			grid-template-columns: minmax(0, 1fr);
		}
		.actions {
			flex-direction: column;
		}
	}
</style>
