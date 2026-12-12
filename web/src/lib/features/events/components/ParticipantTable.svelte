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
	import * as Table from '#lib/components/ui/table/index.ts';
	import type { Participant, SignUpQuestion } from '../types.ts';

	let {
		people,
		questions = [],
		numbered = false,
		sortable = false
	}: {
		people: Participant[];
		// The columns after the food preferences, one per question.
		questions?: SignUpQuestion[];
		numbered?: boolean;
		sortable?: boolean;
	} = $props();

	// Sorting is switched on per table. A queue stays in the order people will get a spot.
	const features = tableFeatures({
		rowSortingFeature,
		sortedRowModel: createSortedRowModel(),
		sortFns: { text: sortFn_text }
	});
	const nameColumns: ColumnDef<typeof features, Participant>[] = [
		{ accessorKey: 'userName', header: 'Namn' },
		{ accessorKey: 'userNick', header: 'Smeknamn' },
		{
			id: 'foodPreferences',
			header: 'Matpreferenser',
			accessorFn: (person) => person.foodPreferences.join(', '),
			cell: ({ row }) => row.original.foodPreferences.join(', ') || '–'
		}
	];
	// The answers of a person, with the values of a question separated by commas. The questions do
	// not change while the table is shown.
	// svelte-ignore state_referenced_locally
	const questionColumns: ColumnDef<typeof features, Participant>[] = questions.map((question) => ({
		id: `question-${question.id}`,
		header: question.prompt,
		accessorFn: (person) => (person.answers[String(question.id)] ?? []).join(', '),
		cell: ({ row }) => (row.original.answers[String(question.id)] ?? []).join(', ') || '–'
	}));
	// A queue is numbered because the order is what matters there. Whether the table is a queue
	// does not change while it is shown.
	const columns: ColumnDef<typeof features, Participant>[] = [
		// svelte-ignore state_referenced_locally
		...(numbered
			? [
					{
						id: 'position',
						header: '#',
						cell: ({ row }) => row.index + 1
					} as (typeof nameColumns)[0]
				]
			: []),
		...nameColumns,
		...questionColumns
	];

	const ariaSort = (direction: false | 'asc' | 'desc') =>
		direction === 'asc' ? 'ascending' : direction === 'desc' ? 'descending' : 'none';

	const table = createTable({
		features,
		columns,
		get data() {
			return people;
		},
		getRowId: (person) => person.userId,
		get enableSorting() {
			return sortable;
		}
	});
</script>

<div class="overflow-hidden rounded-lg border">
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
						<Table.Cell class="px-3"><FlexRender {cell} /></Table.Cell>
					{/each}
				</Table.Row>
			{/each}
		</Table.Body>
	</Table.Root>
</div>
