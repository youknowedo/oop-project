import { fail, redirect } from '@sveltejs/kit';
import { dev } from '$app/env';
import { resolve } from '$app/paths';
import { ApiError, devLoginEnabled, gammaLoginEnabled, gammaLoginUrl } from '#lib/server/api.ts';
import { devLogin, logOut } from '#lib/server/session.ts';
import type { Actions, PageServerLoad } from './$types';

// Only follow paths on this site, so a crafted link cannot send someone elsewhere after login.
function returnPath(next: string | null) {
	return next && /^\/(?![/\\])[\w\-./%]*$/.test(next) ? next : resolve('/');
}

export const load: PageServerLoad = async ({ url }) => {
	const [gamma, devLoginOn] = await Promise.all([gammaLoginEnabled(), devLoginEnabled()]);
	return {
		gammaUrl: gamma ? gammaLoginUrl(dev, url.searchParams.get('next')) : null,
		devLogin: devLoginOn,
		// The API sends the browser back here with ?gamma=failed if Gamma refused or the user cancelled.
		gammaFailed: url.searchParams.get('gamma') === 'failed'
	};
};

export const actions = {
	login: async ({ cookies, request, url }) => {
		const userId = (await request.formData()).get('userId');
		try {
			await devLogin(cookies, String(userId));
		} catch (error) {
			// The endpoint only exists when the server runs with DEV_LOGIN=true.
			if (!(error instanceof ApiError) || error.status !== 404) throw error;
			return fail(404, { message: 'Testinloggningen är avstängd på servern.' });
		}
		redirect(303, returnPath(url.searchParams.get('next')));
	},
	logout: async ({ cookies }) => {
		await logOut(cookies);
		redirect(303, resolve('/'));
	}
} satisfies Actions;
