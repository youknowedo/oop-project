import { fail, redirect, type Cookies } from '@sveltejs/kit';
import { deleteOrCancelEvent, requireChangeableEvent } from '#lib/server/events.ts';
import { listPath, manageList } from '#lib/features/events/manage.ts';
import { actionError } from '#lib/server/api.ts';
import { atEvent, currentPath, nextPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

const removableEvent = (cookies: Cookies, url: URL, id: string) =>
	requireChangeableEvent(cookies, url, id, 'Eventet kan inte längre tas bort eller ställas in.');

export const load = (async ({ params, cookies, url }) => {
	return { event: await removableEvent(cookies, url, params.id) };
}) satisfies PageServerLoad;

export const actions = {
	/**
	 * A deleted draft has no page of its own to go back to, and no card to scroll to.
	 *
	 * A draft that was published after the page was shown would be cancelled instead of deleted,
	 * so the organizer has to confirm again.
	 */
	default: async ({ params, cookies, request, url }) => {
		const data = await request.formData();
		const event = await removableEvent(cookies, url, params.id);
		if (data.get('status') !== event.status) {
			return fail(409, { message: 'Eventet har ändrats. Kontrollera och bekräfta igen.' });
		}
		const draft = event.status === 'DRAFT';
		try {
			await deleteOrCancelEvent(cookies, event.id);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, {
				message: `${draft ? 'Utkastet kunde inte tas bort' : 'Eventet kunde inte ställas in'}. Öppna eventlistan och försök igen.`
			});
		}
		const list = listPath(manageList(url));
		const next = nextPath(url);
		if (draft) redirect(303, next && !next.startsWith(`/events/${event.id}`) ? next : list);
		redirect(303, next ? atEvent(next, event.id) : `${list}#event-${event.id}`);
	}
} satisfies Actions;
