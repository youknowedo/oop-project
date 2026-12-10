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
		const name = String(data.get('name') ?? '').trim();
		// One preference per line, as on the sign-up form.
		const foodPreferences = String(data.get('foodPreferences') ?? '')
			.split('\n')
			.map((line) => line.trim())
			.filter(Boolean);
		if (!name) {
			return fail(400, { message: 'Namnet får inte vara tomt.', name, foodPreferences });
		}
		try {
			await updateProfile(cookies, { name, foodPreferences });
		} catch (cause) {
			const { status } = actionError(cause, url.pathname);
			return fail(status, { message: 'Det gick inte att spara profilen.', name, foodPreferences });
		}
		return { saved: true };
	}
} satisfies Actions;
