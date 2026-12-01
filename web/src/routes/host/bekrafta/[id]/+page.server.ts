import { fail, redirect, type Cookies } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { deleteOrCancelEvent, requireOwnChangeableEvent } from '#lib/server/events.ts';
import { actionError } from '#lib/server/api.ts';
import type { Actions, PageServerLoad } from './$types';

const ownRemovableEvent = (cookies: Cookies, url: URL, id: string) =>
	requireOwnChangeableEvent(cookies, url, id, 'Eventet kan inte längre tas bort eller ställas in.');

export const load = (async ({ params, cookies, url }) => {
	return { event: await ownRemovableEvent(cookies, url, params.id) };
}) satisfies PageServerLoad;

export const actions = {
	default: async ({ params, cookies, request, url }) => {
		const data = await request.formData();
		const event = await ownRemovableEvent(cookies, url, params.id);
		// A draft that was published after the page was shown would be cancelled instead of deleted,
		// so the organizer has to confirm again.
		if (data.get('status') !== event.status) {
			return fail(409, { message: 'Eventet har ändrats. Kontrollera och bekräfta igen.' });
		}
		const draft = event.status === 'DRAFT';
		try {
			await deleteOrCancelEvent(cookies, event.id);
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, {
				message: `${draft ? 'Utkastet kunde inte tas bort' : 'Eventet kunde inte ställas in'}. Öppna Mina event och försök igen.`
			});
		}
		// A deleted draft has no card to scroll to.
		redirect(303, draft ? resolve('/host') : `${resolve('/host')}#event-${event.id}`);
	}
} satisfies Actions;
