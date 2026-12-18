import { searchEvents } from '#lib/server/event-search.ts';
import { listAllEvents, mySignUpsById } from '#lib/server/events.ts';
import { closeSignUpAction } from '#lib/server/close-sign-up.ts';
import { requireAdmin } from '#lib/server/session.ts';
import type { Actions, PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	await requireAdmin(cookies, url);
	const [search, signUps] = await Promise.all([
		searchEvents(url.searchParams, (filters) => listAllEvents(cookies, filters)),
		mySignUpsById(cookies)
	]);
	return { ...search, signUps };
}) satisfies PageServerLoad;

export const actions = {
	closeSignUp: closeSignUpAction('admin')
} satisfies Actions;
