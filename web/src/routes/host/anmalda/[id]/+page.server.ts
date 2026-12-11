import { listSignUps, requireManagedEvent } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

export const load = (async ({ params, cookies, url }) => {
	const event = await requireManagedEvent(cookies, url, params.id);
	return { event, signUps: await listSignUps(cookies, event.id) };
}) satisfies PageServerLoad;
