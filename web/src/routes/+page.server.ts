import { listEvents } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ cookies }) => {
	const events = await listEvents(cookies);
	// Organizers get their drafts from the API too. They belong in the host view.
	return { events: events.filter((event) => event.status !== 'DRAFT') };
}) satisfies PageServerLoad;
