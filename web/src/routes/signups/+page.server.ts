import { listMySignUps } from '#lib/server/events.ts';
import { requireUser } from '#lib/server/session.ts';
import type { PageServerLoad } from './$types';

/** Past and cancelled events, most recent first. */
export const load = (async ({ cookies, url }) => {
	await requireUser(cookies, url);
	const signUps = await listMySignUps(cookies);
	const now = Date.now();
	const upcoming = signUps
		.filter(({ event }) => Date.parse(event.endsAt) > now && event.status !== 'CANCELLED')
		.sort((a, b) => Date.parse(a.event.startsAt) - Date.parse(b.event.startsAt));
	const past = signUps
		.filter((signUp) => !upcoming.includes(signUp))
		.sort((a, b) => Date.parse(b.event.startsAt) - Date.parse(a.event.startsAt));
	return { upcoming, past };
}) satisfies PageServerLoad;
