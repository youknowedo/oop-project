import { searchEvents } from '#lib/server/event-search.ts';
import { listEvents, mySignUpsById } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	const [search, signUps] = await Promise.all([
		searchEvents(url.searchParams, (filters) => listEvents(cookies, filters), { listed: true }),
		mySignUpsById(cookies)
	]);
	return { ...search, signUps };
}) satisfies PageServerLoad;
