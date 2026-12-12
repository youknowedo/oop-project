import { fail, redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { publishEvent } from '#lib/server/events.ts';
import { validateEventForm } from '#lib/server/event-form.ts';
import { actionError } from '#lib/server/api.ts';
import { requireOrganizer } from '#lib/server/session.ts';
import type { Actions, PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	await requireOrganizer(cookies, url);
}) satisfies PageServerLoad;

export const actions = {
	default: async ({ request, cookies, url }) => {
		const result = validateEventForm(await request.formData());
		if (!('body' in result)) return result;
		let id: string;
		try {
			({ id } = await publishEvent(cookies, result.body, result.banner, result.questions));
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, {
				message: 'Eventet kunde inte publiceras. Kontrollera uppgifterna.',
				values: result.values
			});
		}
		redirect(303, `${resolve('/host')}#event-${id}`);
	}
} satisfies Actions;
