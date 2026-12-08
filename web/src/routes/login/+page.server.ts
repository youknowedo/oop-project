import { fail, redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { ApiError } from '#lib/server/api.ts';
import { devLogin, logOut } from '#lib/server/session.ts';
import type { Actions } from './$types';

// Only follow paths on this site, so a crafted link cannot send someone elsewhere after login.
function returnPath(next: string | null) {
	return next && /^\/(?![/\\])[\w\-./%]*$/.test(next) ? next : resolve('/');
}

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
