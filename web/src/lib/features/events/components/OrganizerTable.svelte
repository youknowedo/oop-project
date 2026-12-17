<script lang="ts">
	import ArrowDown from '@lucide/svelte/icons/arrow-down';
	import ArrowUp from '@lucide/svelte/icons/arrow-up';
	import ArrowUpDown from '@lucide/svelte/icons/arrow-up-down';
	import {
		createSortedRowModel,
		createTable,
		FlexRender,
		rowSortingFeature,
		sortFn_text,
		tableFeatures,
		type ColumnDef
	} from '@tanstack/svelte-table';
	import { enhance } from '$app/forms';
	import { Button } from '#lib/components/ui/button/index.ts';
	import * as Table from '#lib/components/ui/table/index.ts';
	import type { Organizer } from '../types.ts';

	/**
	 * One table for both lists of people: the current organizers, with a button for removing each,
	 * and the search results, with a button for adding each. onDone runs when the form worked.
	 */
	let {
		organizers,
		action,
		submitLabel,
		primary = false,
		onDone
	}: {
		organizers: Organizer[];
		action: string;
		submitLabel: string;
		primary?: boolean;
		onDone?: () => void;
	} = $props();

	const features = tableFeatures({
		rowSortingFeature,
		sortedRowModel: createSortedRowModel(),
		sortFns: { text: sortFn_text }
	});
	/** The last column is drawn by the table below, since it holds a form. */
	const columns: ColumnDef<typeof features, Organizer>[] = [
		{ accessorKey: 'name', header: 'Namn' },
		{ accessorKey: 'nick', header: 'Nick' },
		{ id: 'actions', header: () => '', enableSorting: false }
	];

	const ariaSort = (direction: false | 'asc' | 'desc') =>
		direction === 'asc' ? 'ascending' : direction === 'desc' ? 'descending' : 'none';

	const table = createTable({
		features,
		columns,
		get data() {
			return organizers;
		},
		getRowId: (person) => person.id
	});
</script>

<div class="overflow-hidden rounded-lg border bg-background">
	<Table.Root>
		<Table.Header class="bg-muted">
			{#each table.getHeaderGroups() as group (group.id)}
				<Table.Row>
					{#each group.headers as header (header.id)}
						<Table.Head
							class="px-3"
							aria-sort={header.column.getCanSort()
								? ariaSort(header.column.getIsSorted())
								: undefined}
						>
							{#if !header.isPlaceholder}
								{#if header.column.getCanSort()}
									{@const sort = header.column.getIsSorted()}
									<button
										type="button"
										class="flex cursor-pointer items-center gap-2 font-medium select-none"
										onclick={header.column.getToggleSortingHandler()}
									>
										<FlexRender {header} />
										{#if sort === 'asc'}<ArrowUp size={16} />
										{:else if sort === 'desc'}<ArrowDown size={16} />
										{:else}<ArrowUpDown size={16} class="opacity-40" />{/if}
									</button>
								{:else}
									<FlexRender {header} />
								{/if}
							{/if}
						</Table.Head>
					{/each}
				</Table.Row>
			{/each}
		</Table.Header>
		<Table.Body>
			{#each table.getRowModel().rows as row (row.id)}
				<Table.Row>
					{#each row.getAllCells() as cell (cell.id)}
						<Table.Cell class={cell.column.id === 'actions' ? 'px-3 text-right' : 'px-3'}>
							{#if cell.column.id === 'actions'}
								{#if row.original.creator}
									<span class="text-xs text-(--ui-muted)">Skapade eventet</span>
								{:else if row.original.group}
									<span class="text-xs text-(--ui-muted)">Med i {row.original.group}</span>
								{:else}
									<form
										method="POST"
										{action}
										use:enhance={() =>
											async ({ result, update }) => {
												await update();
												if (result.type === 'success') onDone?.();
											}}
									>
										<input type="hidden" name="userId" value={row.original.id} />
										<Button type="submit" variant={primary ? 'default' : 'outline'} size="sm"
											>{submitLabel}<span class="sr-only"> {row.original.name}</span></Button
										>
									</form>
								{/if}
							{:else}
								<FlexRender {cell} />
							{/if}
						</Table.Cell>
					{/each}
				</Table.Row>
			{/each}
		</Table.Body>
	</Table.Root>
</div>
