<script lang="ts">
	import Icon from '#lib/components/ui/Icon.svelte';
	import { eventCategoryLabels } from '../types';
	import type { EventFilters } from '#lib/server/event-search.ts';

	let { filters, error, action }: { filters: EventFilters; error: string; action: string } =
		$props();
</script>

<form method="GET" {action} aria-label="Sök och filtrera event">
	<label class="search">
		Sök event
		<input type="search" name="q" value={filters.q} placeholder="Namn, plats eller beskrivning" />
	</label>
	<label>
		Kategori
		<select name="category" value={filters.category}>
			<option value="">Alla kategorier</option>
			{#each Object.entries(eventCategoryLabels) as [value, label] (value)}
				<option {value}>{label}</option>
			{/each}
		</select>
	</label>
	<label>
		Från datum
		<input type="date" name="from" value={filters.from} />
	</label>
	<label>
		Till datum
		<input type="date" name="to" value={filters.to} />
	</label>
	<button class="button" type="submit"><Icon name="search" size={17} />Sök</button>
	{#if filters.q || filters.category || filters.from || filters.to}
		<a class="text-link clear" href={action}>Rensa sökning och filter</a>
	{/if}
	{#if error}<p class="form-error" role="alert">{error}</p>{/if}
</form>

<style>
	form {
		display: grid;
		grid-template-columns: minmax(0, 2fr) minmax(0, 1.2fr) repeat(2, minmax(0, 1fr)) auto;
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
	.clear,
	.form-error {
		grid-column: 1 / -1;
		justify-self: start;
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
		button {
			justify-self: start;
		}
	}
	@media (max-width: 420px) {
		form {
			grid-template-columns: minmax(0, 1fr);
		}
	}
</style>
