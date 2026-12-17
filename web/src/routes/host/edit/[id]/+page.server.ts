import { fail, redirect, type Cookies } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import {
	requireChangeableEvent,
	saveBanner,
	saveQuestions,
	updateEvent
} from '#lib/server/events.ts';
import { eventFormValues, validateEventForm } from '#lib/server/event-form.ts';
import { listPath, manageList } from '#lib/features/events/manage.ts';
import { actionError } from '#lib/server/api.ts';
import { requireOrganizer } from '#lib/server/session.ts';
import { atEvent, currentPath, nextPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

const editableEvent = (cookies: Cookies, url: URL, id: string) =>
	requireChangeableEvent(cookies, url, id, 'Eventets tillstånd tillåter inte redigering.');

export const load = (async ({ params, cookies, url }) => {
	const user = await requireOrganizer(cookies, url);
	return {
		values: eventFormValues(await editableEvent(cookies, url, params.id)),
		groups: user.groups,
		anyOrganizer: user.role !== 'STUDENT'
	};
}) satisfies PageServerLoad;

export const actions = {
	default: async ({ params, cookies, request, url }) => {
		const data = await request.formData();
		const event = await editableEvent(cookies, url, params.id);
		const result = validateEventForm(data, event);
		if (!('body' in result)) return result;
		try {
			await updateEvent(cookies, event.id, result.body);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, {
				message: 'Ändringarna kunde inte sparas. Öppna eventlistan och försök igen.',
				values: result.values
			});
		}
		try {
			await saveBanner(cookies, event.id, result.banner);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, {
				message: 'Eventet sparades, men inte bannern. Välj en annan bild och försök igen.',
				values: result.values
			});
		}
		try {
			await saveQuestions(cookies, event.id, result.questions);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, {
				message:
					'Eventet sparades, men inte frågorna. Frågorna kan inte ändras efter att någon har anmält sig.',
				values: result.values
			});
		}
		// A draft has no public page yet, so it goes back to the list.
		const next = nextPath(url);
		if (next) redirect(303, atEvent(next, event.id));
		// A draft has no public page yet, so it goes back to the list.
		redirect(
			303,
			event.status === 'DRAFT'
				? `${listPath(manageList(url))}#event-${event.id}`
				: resolve('/events/[id]', { id: event.id })
		);
	}
} satisfies Actions;
