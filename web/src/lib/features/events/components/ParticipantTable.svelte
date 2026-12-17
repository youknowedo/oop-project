<script lang="ts">
	import ArrowDown from '@lucide/svelte/icons/arrow-down';
	import ArrowUp from '@lucide/svelte/icons/arrow-up';
	import ArrowUpDown from '@lucide/svelte/icons/arrow-up-down';
	import Check from '@lucide/svelte/icons/check';
	import X from '@lucide/svelte/icons/x';
	import Circle from '@lucide/svelte/icons/circle';
	import CircleCheck from '@lucide/svelte/icons/circle-check';
	import { Badge } from '#lib/components/ui/badge/index.ts';
	import {
		createSortedRowModel,
		createTable,
		FlexRender,
		rowSortingFeature,
		sortFn_text,
		tableFeatures,
		type ColumnDef
	} from '@tanstack/svelte-table';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { enhance } from '$app/forms';
	import EllipsisVertical from '@lucide/svelte/icons/ellipsis-vertical';
	import { buttonVariants } from '#lib/components/ui/button/index.ts';
	import * as DropdownMenu from '#lib/components/ui/dropdown-menu/index.ts';
	import { cn } from '#lib/utils.ts';
	import * as Table from '#lib/components/ui/table/index.ts';
	import type { Participant, SignUpQuestion } from '../types.ts';

	let {
		people,
		questions = [],
		numbered = false,
		sortable = false,
		paymentStatus = false,
		removable = false,
		list = 'attendees',
		attendance = false,
		finished = false,
		price = null,
		eventId = ''
	}: {
		people: Participant[];
		/** The columns after the food preferences, one per question. */
		questions?: SignUpQuestion[];
		numbered?: boolean;
		sortable?: boolean;
		/** Adds the ticket and a button for marking each guest as paid or not. */
		paymentStatus?: boolean;
		/** Adds a column with a menu for taking a person off the list. */
		removable?: boolean;
		/**
		 * Which list the people are in, since the API removes from the attendees and the queue apart.
		 */
		list?: 'attendees' | 'queue';
		/**
		 * Once check-in has opened, the check-in button takes the place of the paid button, which
		 * moves into the menu. Guests who owe money get a badge by their name instead.
		 */
		attendance?: boolean;
		/** Adds marking and unmarking a no-show to the menu. */
		finished?: boolean;
		/** The event's price, for guests without a ticket option. */
		price?: number | null;
		eventId?: string;
	} = $props();

	const costs = (person: Participant) => (person.ticket?.price ?? price ?? 0) > 0;

	/** Sorting is switched on per table. A queue stays in the order people will get a spot. */
	const features = tableFeatures({
		rowSortingFeature,
		sortedRowModel: createSortedRowModel(),
		sortFns: { text: sortFn_text }
	});
	const nameColumns: ColumnDef<typeof features, Participant>[] = [
		{ accessorKey: 'userName', header: 'Namn' },
		{ accessorKey: 'userNick', header: 'Nick' },
		{
			id: 'foodPreferences',
			header: 'Matpreferenser',
			accessorFn: (person) => person.foodPreferences.join(', '),
			cell: ({ row }) => row.original.foodPreferences.join(', ') || '–'
		}
	];
	/**
	 * The answers of a person, with the values of a question separated by commas. The questions do
	 * not change while the table is shown.
	 */
	// svelte-ignore state_referenced_locally
	const questionColumns: ColumnDef<typeof features, Participant>[] = questions.map((question) => ({
		id: `question-${question.id}`,
		header: question.prompt,
		accessorFn: (person) => (person.answers[String(question.id)] ?? []).join(', '),
		cell: ({ row }) => (row.original.answers[String(question.id)] ?? []).join(', ') || '–'
	}));
	/**
	 * The ticket column only has something to show for an event with ticket options. The paid
	 * column is drawn by the table below, since it holds a form.
	 */
	const paymentColumns: ColumnDef<typeof features, Participant>[] = [
		{
			id: 'ticket',
			header: 'Biljett',
			accessorFn: (person) =>
				person.ticket ? `${person.ticket.name} (${person.ticket.price} kr)` : ''
		},
		{ id: 'paid', header: 'Betalt', enableSorting: false }
	];
	/**
	 * A queue is numbered because the order is what matters there. Whether the table is a queue
	 * does not change while it is shown.
	 */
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
		...questionColumns,
		// svelte-ignore state_referenced_locally
		...(paymentStatus ? (attendance ? paymentColumns.slice(0, 1) : paymentColumns) : []),
		// svelte-ignore state_referenced_locally
		...(attendance ? [{ id: 'attendance', header: 'Närvaro', enableSorting: false }] : []),
		// svelte-ignore state_referenced_locally
		...(removable ? [{ id: 'actions', header: () => '', enableSorting: false }] : [])
	];
	/**
	 * The name, paid and menu columns stay in view when the table is wider than the page. The menu is
	 * on the far right, and the paid column sits next to it.
	 *
	 * The name stays on the left, so you can tell who a row is about when the table scrolls.
	 *
	 * A narrow table would squeeze the menu cell below the offset of the paid column, leaving a
	 * see-through strip between them. The minimum width keeps the cell, and its background, there.
	 */
	const stickyClass = (id: string) => {
		const shadow = ' shadow-[inset_1px_0_0_var(--border)]';
		// svelte-ignore state_referenced_locally
		if (id === 'actions') return 'sticky z-10 right-0 w-14 min-w-14 bg-inherit px-2' + shadow;
		// svelte-ignore state_referenced_locally
		if (id === 'paid' || id === 'attendance')
			return `sticky z-10 ${removable ? 'right-14' : 'right-0'} w-px bg-inherit px-3` + shadow;
		if (id === 'userName') return 'sticky z-10 left-0 px-3 shadow-[inset_-1px_0_0_var(--border)]';
		return 'px-3';
	};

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

{#snippet actions(person: Participant)}
	<DropdownMenu.Root>
		<DropdownMenu.Trigger
			class={cn(buttonVariants({ variant: 'ghost', size: 'icon' }))}
			aria-label={`Åtgärder för ${person.userName}`}
		>
			<EllipsisVertical size={18} />
		</DropdownMenu.Trigger>
		<DropdownMenu.Content align="end" class="min-w-44">
			{#if attendance && costs(person)}
				<form method="POST" action={`/events/${encodeURIComponent(eventId)}?/paid`} use:enhance>
					<input type="hidden" name="userId" value={person.userId} />
					<input type="hidden" name="paid" value={String(!person.paid)} />
					<DropdownMenu.Item class="w-full">
						{#snippet child({ props })}
							<button {...props} type="submit"
								>{person.paid ? 'Markera som ej betalt' : 'Markera som betalt'}</button
							>
						{/snippet}
					</DropdownMenu.Item>
				</form>
			{/if}
			{#if finished}
				<form
					method="POST"
					action={`/events/${encodeURIComponent(eventId)}?/${person.noShow ? 'undoNoShow' : 'noShow'}`}
					use:enhance
				>
					<input type="hidden" name="userId" value={person.userId} />
					<DropdownMenu.Item class="w-full">
						{#snippet child({ props })}
							<button {...props} type="submit"
								>{person.noShow ? 'Ångra uteblev' : 'Markera som uteblev'}</button
							>
						{/snippet}
					</DropdownMenu.Item>
				</form>
			{/if}
			{#if !person.noShow}
				<form
					method="POST"
					action={`/events/${encodeURIComponent(eventId)}?/removeGuest`}
					use:enhance
				>
					<input type="hidden" name="registrationId" value={person.registrationId} />
					<input type="hidden" name="list" value={list} />
					<DropdownMenu.Item variant="destructive" class="w-full">
						{#snippet child({ props })}
							<button {...props} type="submit">Ta bort från eventet</button>
						{/snippet}
					</DropdownMenu.Item>
				</form>
			{/if}
		</DropdownMenu.Content>
	</DropdownMenu.Root>
{/snippet}

<div class="overflow-hidden rounded-lg border bg-background">
	<Table.Root>
		<Table.Header class="bg-muted">
			{#each table.getHeaderGroups() as group (group.id)}
				<Table.Row>
					{#each group.headers as header (header.id)}
						<Table.Head
							class={cn(stickyClass(header.column.id), 'bg-muted')}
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
						<Table.Cell class={cn(stickyClass(cell.column.id), 'bg-background')}>
							{#if cell.column.id === 'paid'}
								<form
									method="POST"
									action={`/events/${encodeURIComponent(eventId)}?/paid`}
									use:enhance
								>
									<input type="hidden" name="userId" value={row.original.userId} />
									<input type="hidden" name="paid" value={String(!row.original.paid)} />
									<Button type="submit" size="sm" variant="outline">
										{#if row.original.paid}
											<Check class="text-green-600" /> Betalt
										{:else}
											<X class="text-red-600" /> Ej betalt
										{/if}
									</Button>
								</form>
							{:else if cell.column.id === 'attendance'}
								<form
									method="POST"
									action={`/events/${encodeURIComponent(eventId)}?/checkIn`}
									use:enhance
								>
									<input type="hidden" name="userId" value={row.original.userId} />
									<input type="hidden" name="checkedIn" value={String(!row.original.checkedIn)} />
									<Button
										type="submit"
										size="sm"
										variant="outline"
										aria-pressed={row.original.checkedIn}
										class={row.original.checkedIn
											? 'border-green-600 bg-green-50 text-green-800 hover:bg-green-100 hover:text-green-800'
											: ''}
									>
										{#if row.original.checkedIn}<CircleCheck /> Här
										{:else if row.original.noShow}<X class="text-red-600" /> Uteblev
										{:else}<Circle class="opacity-40" /> Här{/if}
									</Button>
								</form>
							{:else if cell.column.id === 'userName' && attendance && costs(row.original) && !row.original.paid}
								<div class="grid justify-items-start gap-1">
									<FlexRender {cell} />
									<Badge variant="destructive">Ej betalt</Badge>
								</div>
							{:else if cell.column.id === 'actions'}
								{@render actions(row.original)}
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
