import { fail, redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { searchEvents } from '#lib/server/event-search.ts';
import { closeSignUp, listHostEvents, mySignUpsById } from '#lib/server/events.ts';
import { actionError } from '#lib/server/api.ts';
import { requireOrganizer } from '#lib/server/session.ts';
import type { Actions, PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	await requireOrganizer(cookies, url);
	// Finished events are not shown among the organizer's own events.
	const [search, signUps] = await Promise.all([
		searchEvents(url.searchParams, (filters) => listHostEvents(cookies, filters), {
			hideFinished: true
		}),
		mySignUpsById(cookies)
	]);
	return { ...search, signUps };
}) satisfies PageServerLoad;

export const actions = {
	closeSignUp: async ({ cookies, request, url }) => {
		await requireOrganizer(cookies, url);
		const id = (await request.formData()).get('id');
		if (typeof id !== 'string') return fail(400, { message: 'Eventet saknas.' });
		try {
			await closeSignUp(cookies, id);
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, { message: 'Anmälan kunde inte stängas. Försök igen.' });
		}
		redirect(303, `${resolve('/host')}#event-${id}`);
	}
} satisfies Actions;
