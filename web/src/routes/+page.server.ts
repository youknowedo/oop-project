import { searchEvents } from '#lib/server/event-search.ts';
import { listEvents } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ url }) =>
	searchEvents(await listEvents(), url.searchParams)) satisfies PageServerLoad;
