import { error, fail, redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { cancelSignUp, findEvent, saveFoodPreferences, signUp } from '#lib/server/events.ts';
import { actionError } from '#lib/server/api.ts';
import { foodPreferencesFrom } from '#lib/server/food.ts';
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
		// An event with ticket options needs a chosen one. The API checks that it is one of them.
		const choice = data.get('ticket');
		const ticketOptionId = typeof choice === 'string' && choice ? Number(choice) : undefined;
		if (event.ticketOptions.length && !Number.isSafeInteger(ticketOptionId))
			return fail(400, { message: 'Välj en biljett.' });
		try {
			if (event.includesFood) await saveFoodPreferences(cookies, foodPreferencesFrom(data));
			await signUp(cookies, event.id, ticketOptionId);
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
