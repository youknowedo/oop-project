import { fail } from '@sveltejs/kit';
import {
	addOrganizer,
	listOrganizers,
	removeOrganizer,
	requireManagedEvent,
	searchOrganizers
} from '#lib/server/events.ts';
import { actionError } from '#lib/server/api.ts';
import { currentPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

/** Only searches when asked to, and leaves out the ones who are organizers already. */
export const load = (async ({ params, cookies, url }) => {
	const event = await requireManagedEvent(cookies, url, params.id);
	const organizers = await listOrganizers(cookies, event.id);
	const query = url.searchParams.get('q');
	const found =
		query === null
			? undefined
			: (await searchOrganizers(cookies, query)).filter(
					(user) => !organizers.some((organizer) => organizer.id === user.id)
				);
	return { event, organizers, query: query ?? '', found };
}) satisfies PageServerLoad;

/**
 * Adds or removes the user in the form. The page loads again afterwards, so it shows the new list.
 */
function change(change: typeof addOrganizer, failure: string): Actions[string] {
	return async ({ params, cookies, request, url }) => {
		const userId = (await request.formData()).get('userId');
		const event = await requireManagedEvent(cookies, url, params.id);
		if (typeof userId !== 'string' || !userId) return fail(400, { message: failure });
		try {
			await change(cookies, event.id, userId);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: failure });
		}
	};
}

export const actions = {
	add: change(addOrganizer, 'Arrangören kunde inte läggas till.'),
	remove: change(removeOrganizer, 'Arrangören kunde inte tas bort.')
} satisfies Actions;
