import { searchEvents } from '#lib/server/event-search.ts';
import { listEvents } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	const results = await searchEvents(url.searchParams, (filters) => listEvents(cookies, filters));
	// Organizers get their drafts from the API too. They belong in the host view.
	return { ...results, events: results.events.filter((event) => event.status !== 'DRAFT') };
}) satisfies PageServerLoad;
