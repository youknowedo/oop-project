import { listHostEvents } from '#lib/server/events.ts';
import { requireOrganizer } from '#lib/server/session.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	await requireOrganizer(cookies, url);
	return { events: await listHostEvents(cookies) };
}) satisfies PageServerLoad;
