import { redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { loginPath } from '#lib/server/api.ts';
import { currentUser } from '#lib/server/session.ts';
import { deleteAccount, giveConsent } from '#lib/server/users.ts';
import { currentPath, returnPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

/** Nothing to decide for someone who has already consented. */
export const load = (async ({ cookies, url }) => {
	const user = await currentUser(cookies);
	if (!user) redirect(303, loginPath(currentPath(url)));
	if (user.noticeAccepted) redirect(303, returnPath(url, resolve('/')));
	return { user };
}) satisfies PageServerLoad;

export const actions = {
	accept: async ({ cookies, url }) => {
		await giveConsent(cookies);
		redirect(303, returnPath(url, resolve('/')));
	},
	/**
	 * Refusing means not using the app, so the account that the login created is removed again.
	 */
	decline: async ({ cookies }) => {
		await deleteAccount(cookies);
		redirect(303, resolve('/'));
	}
} satisfies Actions;
