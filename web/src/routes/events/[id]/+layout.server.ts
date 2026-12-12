import { error } from '@sveltejs/kit';
import { findEvent, findRegistration } from '#lib/server/events.ts';
import { currentUser } from '#lib/server/session.ts';
import type { LayoutServerLoad } from './$types';

export const load = (async ({ params, cookies }) => {
	const event = await findEvent(cookies, params.id);
	if (!event) error(404, 'Eventet kunde inte hittas.');
	const user = await currentUser(cookies);
	const registration = user ? await findRegistration(cookies, event.id) : undefined;
	return { event, user, registration };
}) satisfies LayoutServerLoad;
