import { ApiError } from '#lib/server/api.ts';
import { listSignUps } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

// The sign-up list is for the people who run the event. The API answers 403 or 404 for everyone
// else, so those get no list and the page leaves the section out.
export const load = (async ({ parent, cookies }) => {
	const { event, user } = await parent();
	if (!user || (user.role !== 'ORGANIZER' && user.role !== 'ADMIN') || event.status === 'DRAFT')
		return { signUps: undefined };
	try {
		return { signUps: await listSignUps(cookies, event.id) };
	} catch (error) {
		if (error instanceof ApiError && (error.status === 403 || error.status === 404))
			return { signUps: undefined };
		throw error;
	}
}) satisfies PageServerLoad;
