import type { Cookies } from '@sveltejs/kit';
import type { Group, MyData, User } from '#lib/features/users/types.ts';
import { api, ApiError, sessionCookie } from './api.ts';

export interface ProfileUpdate {
	foodPreferences: string[];
	foodConsent: boolean;
	/** Left out on the sign-up form, which only saves food preferences. */
	showInParticipantLists?: boolean;
}

export function updateProfile(cookies: Cookies, update: ProfileUpdate): Promise<User> {
	return api<User>(cookies, '/me', { method: 'PUT', body: update });
}

/** null if Gamma cannot be reached, so the rest of the profile still works. */
export async function myGroups(cookies: Cookies): Promise<Group[] | null> {
	try {
		return await api<Group[]>(cookies, '/me/groups');
	} catch (error) {
		if (!(error instanceof ApiError) || error.status !== 502) throw error;
		return null;
	}
}

export function giveConsent(cookies: Cookies): Promise<User> {
	return api<User>(cookies, '/me/consent', { method: 'POST' });
}

export function myData(cookies: Cookies): Promise<MyData> {
	return api<MyData>(cookies, '/me/data');
}

/**
 * Deletes the account and everything tied to it. The browser's session cookie is removed too, since
 * the API's own Set-Cookie only reaches the web server.
 */
export async function deleteAccount(cookies: Cookies) {
	await api(cookies, '/me', { method: 'DELETE' });
	cookies.delete(sessionCookie, { path: '/' });
}
