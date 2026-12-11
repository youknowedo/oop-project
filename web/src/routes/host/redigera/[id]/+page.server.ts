import { fail, redirect, type Cookies } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { requireOwnChangeableEvent, saveBanner, updateEvent } from '#lib/server/events.ts';
import { eventFormValues, validateEventForm } from '#lib/server/event-form.ts';
import { actionError } from '#lib/server/api.ts';
import type { Actions, PageServerLoad } from './$types';

const ownEditableEvent = (cookies: Cookies, url: URL, id: string) =>
	requireOwnChangeableEvent(cookies, url, id, 'Eventets tillstånd tillåter inte redigering.');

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
		try {
			await saveBanner(cookies, event.id, result.banner);
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, {
				message: 'Eventet sparades, men inte bannern. Välj en annan bild och försök igen.',
				values: result.values
			});
		}
		redirect(303, `${resolve('/host')}#event-${event.id}`);
	}
} satisfies Actions;
