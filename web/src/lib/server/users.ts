import type { Cookies } from '@sveltejs/kit';
import type { Group, User } from '#lib/features/users/types.ts';
import { api, ApiError } from './api.ts';

export interface ProfileUpdate {
	name: string;
	foodPreferences: string[];
}

export function updateProfile(cookies: Cookies, update: ProfileUpdate): Promise<User> {
	return api<User>(cookies, '/me', { method: 'PUT', body: update });
}

// null if Gamma cannot be reached, so the rest of the profile still works.
export async function myGroups(cookies: Cookies): Promise<Group[] | null> {
	try {
		return await api<Group[]>(cookies, '/me/groups');
	} catch (error) {
		if (!(error instanceof ApiError) || error.status !== 502) throw error;
		return null;
	}
}
