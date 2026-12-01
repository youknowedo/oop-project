import { searchEvents } from '#lib/server/event-search.ts';
import { listHostEvents } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	const owner = cookies.get('prototype_host');
	const events = owner ? listHostEvents(owner) : [];
	return { ...(await searchEvents(events, url.searchParams)), totalEvents: events.length };
}) satisfies PageServerLoad;
