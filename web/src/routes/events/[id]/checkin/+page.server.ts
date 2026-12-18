import { error, fail } from '@sveltejs/kit';
import { ApiError, actionError } from '#lib/server/api.ts';
import { listSignUps, requireManagedEvent, scanCode } from '#lib/server/events.ts';
import { currentPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

/** Mirrors when Event.checkIn in the server's model allows it. */
export const load = (async ({ params, cookies, url }) => {
	const event = await requireManagedEvent(cookies, url, params.id);
	if (event.status !== 'PUBLISHED' || Date.parse(event.startsAt) - 60 * 60 * 1000 > Date.now())
		error(409, 'Incheckningen öppnar en timme innan eventet börjar.');
	return { event, signUps: await listSignUps(cookies, event.id) };
}) satisfies PageServerLoad;

export const actions = {
	scan: async ({ params, cookies, request, url }) => {
		const code = (await request.formData()).get('code');
		if (typeof code !== 'string' || !code) return fail(400, { message: 'Ingen kod att läsa.' });
		try {
			return { result: await scanCode(cookies, params.id, code) };
		} catch (cause) {
			if (cause instanceof ApiError && cause.status === 409)
				return fail(409, { message: 'Incheckningen har stängt.' });
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att checka in. Försök igen.' });
		}
	}
} satisfies Actions;
