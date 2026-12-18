<!--
@component
At the far end, so that the search field stays put when the reset button comes and goes.

Hidden with CSS, so that the dates are still sent with the search.
-->

<script lang="ts">
	import { afterNavigate, beforeNavigate } from '$app/navigation';
	import ArrowDown01 from '@lucide/svelte/icons/arrow-down-0-1';
	import ArrowDown10 from '@lucide/svelte/icons/arrow-down-1-0';
	import ArrowDownAZ from '@lucide/svelte/icons/arrow-down-a-z';
	import ArrowDownZA from '@lucide/svelte/icons/arrow-down-z-a';
	import CalendarArrowDown from '@lucide/svelte/icons/calendar-arrow-down';
	import CalendarArrowUp from '@lucide/svelte/icons/calendar-arrow-up';
	import FunnelX from '@lucide/svelte/icons/funnel-x';
	import ListFilter from '@lucide/svelte/icons/list-filter';
	import { onDestroy, tick, untrack } from 'svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import * as Select from '#lib/components/ui/select/index.ts';
	import { eventCategoryLabels, type EventFilters } from '../types';
	import { defaultSort, sortOptions, type SortOrder } from '../sort';

	let { filters, error, action }: { filters: EventFilters; error: string; action: string } =
		$props();
	const id = $props.id();
	/** The select cannot hold an empty value, so "all categories" needs one of its own. */
	const allCategories = 'ALL';
	const categoryOptions = { [allCategories]: 'Alla kategorier', ...eventCategoryLabels };
	const sortIcons: Record<SortOrder, typeof ArrowDownAZ> = {
		'start-asc': CalendarArrowDown,
		'start-desc': CalendarArrowUp,
		'name-asc': ArrowDownAZ,
		'name-desc': ArrowDownZA,
		'price-asc': ArrowDown01,
		'price-desc': ArrowDown10
	};
	/** A square button with one icon: the last child is the chevron, which is hidden. */
	const iconTrigger =
		'size-11 justify-center bg-card p-0 data-[size=default]:h-11 [&>svg:last-child]:hidden';
	let form: HTMLFormElement;
	/** Form responses must preserve newer edits that are still waiting to submit. */
	let values = $state(untrack(() => ({ ...filters })));
	let SortIcon = $derived(sortIcons[values.sort]);
	/** The dates start hidden, unless the search already uses them. */
	let showDates = $state(untrack(() => Boolean(filters.from || filters.to)));
	let searchTimer: ReturnType<typeof setTimeout> | undefined;
	/**
	 * What the last request asked for, so that changing something and back again sends nothing.
	 */
	let requested = untrack(() => JSON.stringify(filters));

	function cancelPendingSearch() {
		clearTimeout(searchTimer);
	}

	function submitFilters() {
		cancelPendingSearch();
		const wanted = JSON.stringify(values);
		if (wanted === requested) return;
		requested = wanted;
		form.requestSubmit();
	}

	/**
	 * Every change restarts the wait, so changes made in quick succession share one request.
	 */
	function scheduleSearch() {
		cancelPendingSearch();
		searchTimer = setTimeout(submitFilters, 700);
	}

	/** The hidden input must have the new value before the form is read. */
	async function selectCategory(value: string) {
		values.category = value === allCategories ? '' : value;
		await tick();
		scheduleSearch();
	}

	async function selectSort(value: string) {
		values.sort = value as SortOrder;
		await tick();
		scheduleSearch();
	}

	/** There is no submit button, so Enter has to be handled here. */
	function submitOnEnter(event: KeyboardEvent) {
		if (event.key !== 'Enter' || event.isComposing) return;
		event.preventDefault();
		submitFilters();
	}

	beforeNavigate(cancelPendingSearch);
	afterNavigate(({ type }) => {
		if (type !== 'form') {
			values = { ...filters };
			requested = JSON.stringify(filters);
		}
	});
	onDestroy(cancelPendingSearch);
</script>

<form
	bind:this={form}
	method="GET"
	{action}
	data-sveltekit-reset="false"
	data-sveltekit-replacestate
	data-sveltekit-keepfocus
	data-sveltekit-noscroll
	aria-label="Sök och filtrera event"
	class="mb-5 grid grid-cols-1 items-end gap-3 min-[421px]:grid-cols-2"
>
	<div class="col-span-full flex flex-wrap gap-3 sm:flex-nowrap">
		<Select.Root
			type="single"
			value={values.category || allCategories}
			onValueChange={selectCategory}
		>
			{@const label = `Kategori: ${categoryOptions[(values.category || allCategories) as keyof typeof categoryOptions]}`}
			<Select.Trigger
				class="w-44 shrink-0 justify-start bg-card px-3 data-[size=default]:h-11 [&>svg:last-child]:ml-auto"
				aria-label={label}
			>
				<span class="truncate">
					{categoryOptions[(values.category || allCategories) as keyof typeof categoryOptions]}
				</span>
			</Select.Trigger>
			<Select.Content align="start" class="w-56">
				{#each Object.entries(categoryOptions) as [value, label] (value)}
					<Select.Item {value} {label} />
				{/each}
			</Select.Content>
		</Select.Root>
		<input type="hidden" name="category" value={values.category} />
		<Input
			type="search"
			name="q"
			class="h-11 min-w-0 flex-1 bg-card md:w-1/3 md:flex-none"
			bind:value={values.q}
			oninput={scheduleSearch}
			onkeydown={submitOnEnter}
			placeholder="Namn, plats eller beskrivning"
			aria-label="Sök event"
		/>
		<div class="ml-auto flex gap-3">
			{#if filters.q || filters.category || filters.from || filters.to || filters.sort !== defaultSort}
				<Button
					variant="outline"
					class="size-11"
					aria-label="Rensa sökning och filter"
					title="Rensa sökning och filter"
					href={action}
					data-sveltekit-noscroll
				>
					<FunnelX />
				</Button>
			{/if}
			<Button
				variant={values.from || values.to ? 'default' : 'outline'}
				class="size-11"
				aria-label="Filtrera på datum"
				title="Filtrera på datum"
				aria-expanded={showDates}
				aria-controls="{id}-from-field {id}-to-field"
				onclick={() => (showDates = !showDates)}
			>
				<ListFilter />
			</Button>
			<Select.Root type="single" value={values.sort} onValueChange={selectSort}>
				{@const label = `Sortera efter: ${sortOptions[values.sort]}`}
				<Select.Trigger class={iconTrigger} aria-label={label} title={label}>
					<SortIcon />
				</Select.Trigger>
				<Select.Content align="end" class="w-56">
					{#each Object.entries(sortOptions) as [value, label] (value)}
						<Select.Item {value} {label} />
					{/each}
				</Select.Content>
			</Select.Root>
			<input type="hidden" name="sort" value={values.sort} />
		</div>
	</div>
	{#each [['from', 'Från datum'], ['to', 'Till datum']] as const as [name, label] (name)}
		<div
			id="{id}-{name}-field"
			class={['col-span-full grid gap-1.5 min-[421px]:col-span-1', !showDates && 'hidden']}
		>
			<Label for="{id}-{name}">{label}</Label>
			<Input
				id="{id}-{name}"
				type="date"
				{name}
				class="h-11 bg-card"
				bind:value={values[name]}
				onchange={scheduleSearch}
				onkeydown={submitOnEnter}
			/>
		</div>
	{/each}
	{#if error}<p class="col-span-full text-destructive" role="alert">{error}</p>{/if}
</form>
