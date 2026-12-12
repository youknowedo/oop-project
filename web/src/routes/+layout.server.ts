import { currentUser } from '#lib/server/session.ts';
import type { LayoutServerLoad } from './$types';

export const load = (async ({ cookies }) => {
	// If the API is down, render the header as logged out. The page shows its own error.
	return { user: await currentUser(cookies).catch(() => null) };
}) satisfies LayoutServerLoad;
