import { searchEvents } from '#lib/server/event-search.ts';
import { listEvents } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	return searchEvents(url.searchParams, (filters) => listEvents(cookies, filters), {
		listed: true
	});
}) satisfies PageServerLoad;
