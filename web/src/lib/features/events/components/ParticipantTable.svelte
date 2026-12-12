<script lang="ts">
	import { createTable, FlexRender, tableFeatures, type ColumnDef } from '@tanstack/svelte-table';
	import * as Table from '#lib/components/ui/table/index.ts';
	import type { Participant } from '../types.ts';

	let { people, numbered = false }: { people: Participant[]; numbered?: boolean } = $props();

	// The table needs no features beyond the core ones: it only shows the rows in the order given.
	const features = tableFeatures({});
	const nameColumns: ColumnDef<typeof features, Participant>[] = [
		{ accessorKey: 'userName', header: 'Namn' },
		{ accessorKey: 'userNick', header: 'Smeknamn' }
	];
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
		...nameColumns
	];

	const table = createTable({
		features,
		columns,
		get data() {
			return people;
		},
		getRowId: (person) => person.userId
	});
</script>

<!-- The styling follows the runs table in Embedl Hub: a bordered, padded card around a table with a
hairline under the header and between rows, roomy cells and a faint hover. -->
<div class="overflow-hidden rounded-lg border bg-background p-6">
	<Table.Root class="table-fixed">
		<Table.Header class="shadow-[inset_0_-1px_0_var(--color-foreground)/0.1]">
			{#each table.getHeaderGroups() as group (group.id)}
				<Table.Row class="border-0 hover:bg-transparent">
					{#each group.headers as header (header.id)}
						<Table.Head class="h-auto bg-background px-4 py-4"
							>{#if !header.isPlaceholder}<FlexRender {header} />{/if}</Table.Head
						>
					{/each}
				</Table.Row>
			{/each}
		</Table.Header>
		<Table.Body>
			{#each table.getRowModel().rows as row (row.id)}
				<Table.Row class="border-foreground/10 hover:bg-foreground/5">
					{#each row.getAllCells() as cell (cell.id)}
						<Table.Cell class="truncate px-4 py-2.5"><FlexRender {cell} /></Table.Cell>
					{/each}
				</Table.Row>
			{/each}
		</Table.Body>
	</Table.Root>
</div>
