import type { Cookies } from '@sveltejs/kit';
import type { User } from '#lib/features/users/types.ts';
import { api } from './api.ts';

export interface ProfileUpdate {
	name: string;
	foodPreferences: string[];
}

export function updateProfile(cookies: Cookies, update: ProfileUpdate): Promise<User> {
	return api<User>(cookies, '/me', { method: 'PUT', body: update });
}
