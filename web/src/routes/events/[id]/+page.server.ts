import { dev } from '$app/env';
import { ApiError, signUpsCsvUrl } from '#lib/server/api.ts';
import { listSignUps } from '#lib/server/events.ts';
import type { PageServerLoad } from './$types';

// The sign-up list is for the people who run the event. The API answers 403 or 404 for everyone
// else, so those get no list and the page leaves the section out. Having the list is also how the
// page knows the viewer runs the event. A draft has no list, but only its organizer can open it.
export const load = (async ({ parent, cookies }) => {
	const { event, user } = await parent();
	if (!user || (user.role !== 'ORGANIZER' && user.role !== 'ADMIN'))
		return { signUps: undefined, canManage: false };
	if (event.status === 'DRAFT') return { signUps: undefined, canManage: true };
	try {
		return {
			signUps: await listSignUps(cookies, event.id),
			signUpsCsvUrl: signUpsCsvUrl(dev, event.id),
			canManage: true
		};
	} catch (error) {
		if (error instanceof ApiError && (error.status === 403 || error.status === 404))
			return { signUps: undefined, canManage: false };
		throw error;
	}
}) satisfies PageServerLoad;
