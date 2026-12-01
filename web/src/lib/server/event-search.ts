import { eventCategoryLabels, type StudentEvent } from '#lib/features/events/types.ts';

export interface EventFilters {
	q: string;
	category: string;
	from: string;
	to: string;
}

const categoryValues = new Map(
	Object.entries(eventCategoryLabels).map(([value, label]) => [label, value])
);

export async function searchEvents(events: StudentEvent[], params: URLSearchParams) {
	const filters: EventFilters = {
		q: params.get('q')?.trim() ?? '',
		category: params.get('category') ?? '',
		from: params.get('from') ?? '',
		to: params.get('to') ?? ''
	};
	if (!Object.values(filters).some(Boolean)) return { filters, filterError: '', events };

	const unavailable = {
		filters,
		filterError: 'Sökningen är tillfälligt otillgänglig. Försök igen.',
		events: []
	};
	const origin = process.env.EVENT_API_ORIGIN || 'http://localhost:8080';
	try {
		const endpoint = new URL('/api/events/search', origin);
		endpoint.search = new URLSearchParams({ ...filters }).toString();
		const response = await fetch(endpoint, {
			method: 'POST',
			redirect: 'error',
			headers: { 'content-type': 'application/json' },
			signal: AbortSignal.timeout(5000),
			body: JSON.stringify(
				events.map(({ id, startsAt, category, title, summary, description, location }) => ({
					id,
					startsAt,
					category: category && categoryValues.get(category),
					textFields: [title, summary, ...description, location]
				}))
			)
		});
		if (response.status === 400) {
			return {
				filters,
				filterError: 'Kontrollera kategorin och att datumen bildar ett giltigt intervall.',
				events: []
			};
		}
		if (!response.ok) return unavailable;
		const ids: string[] = await response.json();
		const byId = new Map(events.map((event) => [event.id, event]));
		const matches = ids.flatMap((id) => byId.get(id) ?? []);
		return { filters, filterError: '', events: matches };
	} catch {
		return unavailable;
	}
}
