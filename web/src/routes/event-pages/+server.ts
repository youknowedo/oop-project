import { json } from '@sveltejs/kit';
import { eventPage } from '#lib/server/event-search.ts';
import { listEvents, listHostEvents } from '#lib/server/events.ts';
import type { RequestHandler } from './$types';

// The next page of a list of events, for the "load more" button. The API checks who may see the
// organizer's own events.
export const GET = (async ({ cookies, url }) => {
	const host = url.searchParams.has('host');
	const list = host ? listHostEvents : listEvents;
	const offset = Number(url.searchParams.get('offset')) || 0;
	return json(
		await eventPage(url.searchParams, (query) => list(cookies, query), { listed: !host, offset })
	);
}) satisfies RequestHandler;
