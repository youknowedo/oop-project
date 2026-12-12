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

<!-- The shadcn table is bare by itself. A bordered card and a tinted header make it read as a table. -->
<div class="overflow-hidden rounded-lg border bg-card">
	<Table.Root>
		<Table.Header class="bg-muted/50">
			{#each table.getHeaderGroups() as group (group.id)}
				<Table.Row>
					{#each group.headers as header (header.id)}
						<Table.Head
							>{#if !header.isPlaceholder}<FlexRender {header} />{/if}</Table.Head
						>
					{/each}
				</Table.Row>
			{/each}
		</Table.Header>
		<Table.Body>
			{#each table.getRowModel().rows as row (row.id)}
				<Table.Row>
					{#each row.getAllCells() as cell (cell.id)}
						<Table.Cell class="px-4 py-3"><FlexRender {cell} /></Table.Cell>
					{/each}
				</Table.Row>
			{/each}
		</Table.Body>
	</Table.Root>
</div>
