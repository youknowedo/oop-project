import { listHostEvents } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

export const load = (({ cookies }) => {
	const owner = cookies.get('prototype_host');
	return { events: owner ? listHostEvents(owner) : [] };
}) satisfies PageServerLoad;
