import { error, fail, redirect, type Cookies } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { listHostEvents, updateEvent } from '#lib/server/events.ts';
import { eventFormValues, validateEventForm } from '#lib/server/event-form.ts';
import { actionError } from '#lib/server/api.ts';
import { requireOrganizer } from '#lib/server/session.ts';
import { canEditEvent } from '#lib/features/events/types.ts';
import type { Actions, PageServerLoad } from './$types';

async function ownEditableEvent(cookies: Cookies, url: URL, id: string) {
	await requireOrganizer(cookies, url);
	const event = (await listHostEvents(cookies)).find((item) => item.id === id);
	if (!event) error(404, 'Eventet kunde inte hittas bland dina event.');
	if (!canEditEvent(event)) error(409, 'Eventets tillstånd tillåter inte redigering.');
	return event;
}

export const load = (async ({ params, cookies, url }) => {
	return { values: eventFormValues(await ownEditableEvent(cookies, url, params.id)) };
}) satisfies PageServerLoad;

export const actions = {
	default: async ({ params, cookies, request, url }) => {
		const data = await request.formData();
		const event = await ownEditableEvent(cookies, url, params.id);
		const result = validateEventForm(data, event);
		if (!('body' in result)) return result;
		try {
			await updateEvent(cookies, event.id, result.body);
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, {
				message: 'Ändringarna kunde inte sparas. Öppna Mina event och försök igen.',
				values: result.values
			});
		}
		redirect(303, `${resolve('/host')}#event-${event.id}`);
	}
} satisfies Actions;
