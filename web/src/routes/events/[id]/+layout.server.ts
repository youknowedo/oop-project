import { error } from '@sveltejs/kit';
import { findEvent } from '#lib/server/events.ts';
import type { LayoutServerLoad } from './$types';

export const load = (async ({ params, cookies }) => {
	const event = await findEvent(cookies, params.id);
	if (!event) error(404, 'Eventet kunde inte hittas.');
	return { event };
}) satisfies LayoutServerLoad;
