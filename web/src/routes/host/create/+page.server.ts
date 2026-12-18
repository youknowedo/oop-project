import { fail, redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { publishEvent } from '#lib/server/events.ts';
import { validateEventForm } from '#lib/server/event-form.ts';
import { actionError } from '#lib/server/api.ts';
import { requireOrganizer } from '#lib/server/session.ts';
import { atEvent, currentPath, nextPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	const user = await requireOrganizer(cookies, url);
	return { groups: user.groups, anyOrganizer: user.role !== 'STUDENT' };
}) satisfies PageServerLoad;

export const actions = {
	default: async ({ request, cookies, url }) => {
		const result = validateEventForm(await request.formData());
		if (!('body' in result)) return result;
		let id: string;
		try {
			({ id } = await publishEvent(cookies, result.body, result.banner, result.questions));
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, {
				message: 'Eventet kunde inte publiceras. Kontrollera uppgifterna.',
				values: result.values
			});
		}
		const next = nextPath(url);
		redirect(303, next ? atEvent(next, id) : resolve('/events/[id]', { id }));
	}
} satisfies Actions;
