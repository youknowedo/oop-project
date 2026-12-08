import { searchEvents } from '#lib/server/event-search.ts';
import { listHostEvents } from '#lib/server/events.ts';
import { requireOrganizer } from '#lib/server/session.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	await requireOrganizer(cookies, url);
	return searchEvents(url.searchParams, (filters) => listHostEvents(cookies, filters));
}) satisfies PageServerLoad;
