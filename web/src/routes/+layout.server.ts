import { redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { currentUser } from '#lib/server/session.ts';
import { currentPath, withNext } from '#lib/return-path.ts';
import type { LayoutServerLoad } from './$types';

/**
 * Pages a user who has not consented yet may still see: the consent page itself, the information
 * it links to, and the login page, which also logs out.
 */
const withoutConsent = ['/consent', '/privacy', '/login'];

/** If the API is down, render the header as logged out. The page shows its own error. */
export const load = (async ({ cookies, url }) => {
	const user = await currentUser(cookies).catch(() => null);
	if (user && !user.noticeAccepted && !withoutConsent.includes(url.pathname)) {
		redirect(303, withNext(resolve('/consent'), currentPath(url)));
	}
	return { user };
}) satisfies LayoutServerLoad;
