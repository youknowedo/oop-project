import { defaultSort, sortOptions, type SortOrder } from '#lib/features/events/sort.ts';
import type { EventFilters, StudentEvent } from '#lib/features/events/types.ts';
import { ApiError } from './api.ts';

const pageSize = 18;

type List = (query: URLSearchParams) => Promise<StudentEvent[]>;

function filtersFrom(params: URLSearchParams): EventFilters {
	const sort = params.get('sort') ?? '';
	return {
		q: params.get('q')?.trim() ?? '',
		category: params.get('category') ?? '',
		from: params.get('from') ?? '',
		to: params.get('to') ?? '',
		sort: Object.hasOwn(sortOptions, sort) ? (sort as SortOrder) : defaultSort
	};
}

/**
 * One page of the events that the filters match. With listed, drafts, cancelled and finished
 * events are left out. With hideFinished, only the finished ones are. One event more than the page is asked for, to tell whether there is a next page.
 */
export async function eventPage(
	params: URLSearchParams,
	list: List,
	{ listed = false, hideFinished = false, offset = 0 } = {}
) {
	const query = new URLSearchParams({ offset: String(offset), limit: String(pageSize + 1) });
	for (const [name, value] of Object.entries(filtersFrom(params))) {
		if (value) query.set(name, value);
	}
	if (listed) query.set('listed', 'true');
	if (hideFinished) query.set('hideFinished', 'true');
	const events = await list(query);
	return { events: events.slice(0, pageSize), hasMore: events.length > pageSize };
}

export async function searchEvents(
	params: URLSearchParams,
	list: List,
	options: { listed?: boolean; hideFinished?: boolean } = {}
) {
	const filters = filtersFrom(params);
	const searching = Boolean(filters.q || filters.category || filters.from || filters.to);

	try {
		return { filters, searching, filterError: '', ...(await eventPage(params, list, options)) };
	} catch (error) {
		if (!(error instanceof ApiError) || error.status !== 400 || !searching) throw error;
		return {
			filters,
			searching,
			filterError: 'Kontrollera kategorin och att datumen bildar ett giltigt intervall.',
			events: [],
			hasMore: false
		};
	}
}
