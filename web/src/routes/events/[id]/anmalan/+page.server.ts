import { error, fail, redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { cancelSignUp, findEvent, saveFoodPreferences, signUp } from '#lib/server/events.ts';
import { actionError } from '#lib/server/api.ts';
import { requireUser } from '#lib/server/session.ts';
import type { Actions, PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	await requireUser(cookies, url);
}) satisfies PageServerLoad;

export const actions = {
	signup: async ({ params, cookies, request, url }) => {
		const event = await findEvent(cookies, params.id);
		if (!event) error(404, 'Eventet kunde inte hittas.');
		const data = await request.formData();
		try {
			const preferences = data.get('foodPreferences');
			if (event.includesFood && typeof preferences === 'string') {
				// One preference per line.
				const list = preferences.split('\n').map((line) => line.trim());
				await saveFoodPreferences(cookies, list.filter(Boolean));
			}
			await signUp(cookies, event.id);
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, { message: 'Det går inte att anmäla sig till detta event.' });
		}
		redirect(303, resolve('/events/[id]/anmalan', { id: event.id }));
	},
	cancel: async ({ params, cookies, url }) => {
		try {
			await cancelSignUp(cookies, params.id);
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, { message: 'Det går inte att avanmäla sig från detta event.' });
		}
		redirect(303, resolve('/events/[id]', { id: params.id }));
	}
} satisfies Actions;
