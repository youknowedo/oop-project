import { json } from '@sveltejs/kit';
import { eventPage } from '#lib/server/event-search.ts';
import { listAllEvents, listEvents, listHostEvents } from '#lib/server/events.ts';
import type { RequestHandler } from './$types';

/**
 * The next page of a list of events, for the "load more" button. The API checks who may see the
 * organizer's own events and the admin's list of all events.
 */
export const GET = (async ({ cookies, url }) => {
	const host = url.searchParams.has('host');
	const admin = url.searchParams.has('admin');
	const list = admin ? listAllEvents : host ? listHostEvents : listEvents;
	const offset = Number(url.searchParams.get('offset')) || 0;
	return json(
		await eventPage(url.searchParams, (query) => list(cookies, query), {
			listed: !host && !admin,
			hideFinished: host && !admin,
			offset
		})
	);
}) satisfies RequestHandler;
