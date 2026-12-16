import { error, redirect, type Cookies } from '@sveltejs/kit';
import type { User } from '#lib/features/users/types.ts';
import { resolve } from '$app/paths';
import { currentPath, withNext } from '#lib/return-path.ts';
import { api, ApiError, loginPath, sessionCookie } from './api.ts';

export async function currentUser(cookies: Cookies): Promise<User | null> {
	if (!cookies.get(sessionCookie)) return null;
	try {
		return await api<User>(cookies, '/me');
	} catch (cause) {
		if (cause instanceof ApiError && cause.status === 401) return null;
		throw cause;
	}
}

export async function requireUser(cookies: Cookies, url: URL): Promise<User> {
	const user = await currentUser(cookies);
	if (!user) redirect(303, loginPath(currentPath(url)));
	// The API refuses everything else until the user has consented.
	if (!user.noticeAccepted) redirect(303, withNext(resolve('/consent'), currentPath(url)));
	return user;
}

export async function requireOrganizer(cookies: Cookies, url: URL): Promise<User> {
	const user = await requireUser(cookies, url);
	if (user.role !== 'ORGANIZER' && user.role !== 'ADMIN')
		error(403, 'Bara arrangörer kan se den här sidan.');
	return user;
}

export async function requireAdmin(cookies: Cookies, url: URL): Promise<User> {
	const user = await requireUser(cookies, url);
	if (user.role !== 'ADMIN') error(403, 'Bara administratörer kan se den här sidan.');
	return user;
}

// The API sets the session cookie on its own response, which only reaches the web server.
// Copy the token into a cookie of our own so the browser keeps the session.
export async function devLogin(cookies: Cookies, userId: string) {
	const apiCookies: { token?: string; maxAge?: number } = {};
	await api(cookies, '/dev/login', {
		method: 'POST',
		body: { userId },
		onResponse: (response) => {
			for (const header of response.headers.getSetCookie()) {
				const token = header.match(new RegExp(`^${sessionCookie}=([^;]+)`))?.[1];
				if (!token) continue;
				apiCookies.token = token;
				apiCookies.maxAge = Number(header.match(/Max-Age=(\d+)/)?.[1]);
			}
		}
	});
	if (!apiCookies.token) throw new Error('The API did not start a session');
	cookies.set(sessionCookie, apiCookies.token, {
		path: '/',
		httpOnly: true,
		sameSite: 'lax',
		maxAge: apiCookies.maxAge
	});
}

export async function logOut(cookies: Cookies) {
	await api(cookies, '/logout', { method: 'POST' });
	cookies.delete(sessionCookie, { path: '/' });
}
