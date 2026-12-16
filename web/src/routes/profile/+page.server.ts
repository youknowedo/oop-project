import { fail, redirect } from '@sveltejs/kit';
import { actionError } from '#lib/server/api.ts';
import { foodPreferencesFrom } from '#lib/server/food.ts';
import { resolve } from '$app/paths';
import { requireUser } from '#lib/server/session.ts';
import { deleteAccount, myData, myGroups, updateProfile } from '#lib/server/users.ts';
import { currentPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

export const load = (async ({ cookies, url }) => {
	const profile = await requireUser(cookies, url);
	const [groups, data] = await Promise.all([myGroups(cookies), myData(cookies)]);
	return { profile, groups, data };
}) satisfies PageServerLoad;

export const actions = {
	deleteAccount: async ({ cookies }) => {
		await deleteAccount(cookies);
		redirect(303, resolve('/'));
	},
	save: async ({ cookies, request, url }) => {
		const data = await request.formData();
		const food = foodPreferencesFrom(data);
		try {
			await updateProfile(cookies, food);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att spara profilen.', ...food });
		}
		return { saved: true };
	}
} satisfies Actions;
