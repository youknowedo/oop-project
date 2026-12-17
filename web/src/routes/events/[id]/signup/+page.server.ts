import { error, fail, redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { cancelSignUp, findEvent, showInParticipantList, signUp } from '#lib/server/events.ts';
import { updateProfile } from '#lib/server/users.ts';
import { actionError } from '#lib/server/api.ts';
import { foodPreferencesFrom } from '#lib/server/food.ts';
import { requireUser } from '#lib/server/session.ts';
import { currentPath } from '#lib/return-path.ts';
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
		// Each question's values are in the fields named after its id. Empty ones are left out.
		const answers = new Map<number, string[]>();
		for (const question of event.questions) {
			const values = data
				.getAll(`question-${question.id}`)
				.map((value) => String(value).trim())
				.filter(Boolean);
			if (values.length) answers.set(question.id!, values);
			else if (question.required)
				return fail(400, { message: `Svara på frågan "${question.prompt}".` });
		}
		try {
			if (event.includesFood) {
				// Leaving everything unticked here keeps what is saved. Removing it is done on the profile.
				const food = foodPreferencesFrom(data);
				if (food.foodConsent) await updateProfile(cookies, food);
			}
			await signUp(cookies, event.id, answers, data.has('showInList'), ticketOptionId);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det går inte att anmäla sig till detta event.' });
		}
		redirect(303, resolve('/events/[id]/signup', { id: event.id }));
	},
	visibility: async ({ params, cookies, request, url }) => {
		const shown = (await request.formData()).get('showInList') === 'true';
		try {
			await showInParticipantList(cookies, params.id, shown);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att ändra hur du visas.' });
		}
	},
	cancel: async ({ params, cookies, url }) => {
		try {
			await cancelSignUp(cookies, params.id);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det går inte att avanmäla sig från detta event.' });
		}
		redirect(303, resolve('/events/[id]', { id: params.id }));
	}
} satisfies Actions;
