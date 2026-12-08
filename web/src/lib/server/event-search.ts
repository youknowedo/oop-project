import type { EventFilters, StudentEvent } from '#lib/features/events/types.ts';
import { ApiError } from './api.ts';

export async function searchEvents(
	params: URLSearchParams,
	list: (filters: URLSearchParams) => Promise<StudentEvent[]>
) {
	const filters: EventFilters = {
		q: params.get('q')?.trim() ?? '',
		category: params.get('category') ?? '',
		from: params.get('from') ?? '',
		to: params.get('to') ?? ''
	};
	const query = new URLSearchParams();
	for (const [name, value] of Object.entries(filters)) {
		if (value) query.set(name, value);
	}
	const searching = query.size > 0;

	try {
		return { filters, searching, filterError: '', events: await list(query) };
	} catch (error) {
		if (!(error instanceof ApiError) || error.status !== 400 || !searching) throw error;
		return {
			filters,
			searching,
			filterError: 'Kontrollera kategorin och att datumen bildar ett giltigt intervall.',
			events: []
		};
	}
}
