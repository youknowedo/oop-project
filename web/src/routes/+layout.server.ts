import { redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { currentUser } from '#lib/server/session.ts';
import type { LayoutServerLoad } from './$types';

// Pages a user who has not consented yet may still see: the consent page itself, the information
// it links to, and the login page, which also logs out.
const withoutConsent = ['/samtycke', '/integritet', '/login'];

export const load = (async ({ cookies, url }) => {
	// If the API is down, render the header as logged out. The page shows its own error.
	const user = await currentUser(cookies).catch(() => null);
	if (user && !user.consented && !withoutConsent.includes(url.pathname)) {
		redirect(303, resolve('/samtycke'));
	}
	return { user };
}) satisfies LayoutServerLoad;
