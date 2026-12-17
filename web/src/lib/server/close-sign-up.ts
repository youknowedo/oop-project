import { fail, redirect, type RequestEvent } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import type { ManageList } from '#lib/features/events/manage.ts';
import { atEvent, currentPath, returnPath } from '#lib/return-path.ts';
import { actionError } from './api.ts';
import { closeSignUp } from './events.ts';
import { requireAdmin, requireOrganizer } from './session.ts';

/**
 * The closeSignUp form action of the pages that list events to manage. It goes back to the event in
 * the same list.
 */
export function closeSignUpAction(list: ManageList) {
	return async ({ cookies, request, url }: Pick<RequestEvent, 'cookies' | 'request' | 'url'>) => {
		await (list === 'admin' ? requireAdmin : requireOrganizer)(cookies, url);
		const id = (await request.formData()).get('id');
		if (typeof id !== 'string') return fail(400, { message: 'Eventet saknas.' });
		try {
			await closeSignUp(cookies, id);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Anmälan kunde inte stängas. Försök igen.' });
		}
		redirect(303, atEvent(returnPath(url, currentPath(url)), id));
	};
}
