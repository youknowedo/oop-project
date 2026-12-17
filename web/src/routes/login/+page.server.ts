import { fail, redirect } from '@sveltejs/kit';
import { dev } from '$app/env';
import { resolve } from '$app/paths';
import { ApiError, devLoginEnabled, gammaLoginEnabled, gammaLoginUrl } from '#lib/server/api.ts';
import { devLogin, logOut } from '#lib/server/session.ts';
import { nextPath, returnPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

/**
 * Pages that are still there for someone who logged out. Logging out anywhere else goes home.
 */
const publicPage = /^\/(?:privacy|events\/[^/?#]+)?(?:[?#]|$)/;

/**
 * The API sends the browser back here with ?gamma=failed if Gamma refused or the user cancelled.
 */
export const load: PageServerLoad = async ({ url }) => {
	const [gamma, devLoginOn] = await Promise.all([gammaLoginEnabled(), devLoginEnabled()]);
	return {
		gammaUrl: gamma ? gammaLoginUrl(dev, nextPath(url)) : null,
		devLogin: devLoginOn,
		gammaFailed: url.searchParams.get('gamma') === 'failed'
	};
};

export const actions = {
	/** The endpoint only exists when the server runs with DEV_LOGIN=true. */
	login: async ({ cookies, request, url }) => {
		const userId = (await request.formData()).get('userId');
		try {
			await devLogin(cookies, String(userId));
		} catch (error) {
			if (!(error instanceof ApiError) || error.status !== 404) throw error;
			return fail(404, { message: 'Testinloggningen är avstängd på servern.' });
		}
		redirect(303, returnPath(url, resolve('/')));
	},
	logout: async ({ cookies, url }) => {
		await logOut(cookies);
		const next = nextPath(url);
		redirect(303, next && publicPage.test(next) ? next : resolve('/'));
	}
} satisfies Actions;
