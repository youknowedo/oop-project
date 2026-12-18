import { searchEvents } from '#lib/server/event-search.ts';
import { listHostEvents, mySignUpsById } from '#lib/server/events.ts';
import { closeSignUpAction } from '#lib/server/close-sign-up.ts';
import { requireOrganizer } from '#lib/server/session.ts';
import type { Actions, PageServerLoad } from './$types';

/** Finished events are not shown among the organizer's own events. */
export const load = (async ({ cookies, url }) => {
	await requireOrganizer(cookies, url);
	const [search, signUps] = await Promise.all([
		searchEvents(url.searchParams, (filters) => listHostEvents(cookies, filters), {
			hideFinished: true
		}),
		mySignUpsById(cookies)
	]);
	return { ...search, signUps };
}) satisfies PageServerLoad;

export const actions = {
	closeSignUp: closeSignUpAction('host')
} satisfies Actions;
