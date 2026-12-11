import { fail } from '@sveltejs/kit';
import { actionError } from '#lib/server/api.ts';
import { requireUser } from '#lib/server/session.ts';
import { myGroups, updateProfile } from '#lib/server/users.ts';
import type { Actions, PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	const profile = await requireUser(cookies, url);
	return { profile, groups: await myGroups(cookies) };
}) satisfies PageServerLoad;

export const actions = {
	default: async ({ cookies, request, url }) => {
		const data = await request.formData();
		// One preference per line, as on the sign-up form.
		const foodPreferences = String(data.get('foodPreferences') ?? '')
			.split('\n')
			.map((line) => line.trim())
			.filter(Boolean);
		try {
			await updateProfile(cookies, { foodPreferences });
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, { message: 'Det gick inte att spara profilen.', foodPreferences });
		}
		return { saved: true };
	}
} satisfies Actions;
