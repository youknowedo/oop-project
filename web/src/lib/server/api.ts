import { redirect, type Cookies } from '@sveltejs/kit';
import { resolve } from '$app/paths';

/**
 * The web server calls the API itself and passes on the visitor's session cookie.
 * In production API_URL points at the server over the private network.
 */
const apiUrl = process.env.API_URL || 'http://localhost:8080';

export const sessionCookie = 'commit_session';

export class ApiError extends Error {
	constructor(
		readonly status: number,
		message: string
	) {
		super(message);
	}
}

/** A file is sent as it is, anything else as JSON. */
export async function api<T>(
	cookies: Cookies,
	path: string,
	{
		method = 'GET',
		body,
		onResponse
	}: { method?: string; body?: unknown; onResponse?: (response: Response) => void } = {}
): Promise<T> {
	const token = cookies.get(sessionCookie);
	const headers = new Headers();
	if (token) headers.set('cookie', `${sessionCookie}=${token}`);
	const file = body instanceof Blob ? body : undefined;
	if (body !== undefined) headers.set('content-type', file ? file.type : 'application/json');

	const response = await fetch(`${apiUrl}/api${path}`, {
		method,
		headers,
		body: file ?? (body === undefined ? undefined : JSON.stringify(body))
	});
	if (!response.ok) {
		const { error } = await response.json().catch(() => ({ error: response.statusText }));
		throw new ApiError(response.status, error);
	}
	onResponse?.(response);
	return response.status === 204 ? (undefined as T) : response.json();
}

/**
 * For form actions: sends the visitor to the login page if the session has ended, and otherwise
 * returns the API's error so the action can show it. Anything else is thrown on.
 */
export function actionError(error: unknown, returnTo: string): ApiError {
	if (!(error instanceof ApiError) || error.status >= 500) throw error;
	if (error.status === 401) redirect(303, loginPath(returnTo));
	return error;
}

/**
 * Whether the server has Gamma login turned on. It answers its login route with a redirect to
 * Gamma only when the Gamma settings are set, and with 404 otherwise.
 */
export async function gammaLoginEnabled(): Promise<boolean> {
	try {
		const response = await fetch(`${apiUrl}/api/login/gamma`, { redirect: 'manual' });
		return response.status === 302;
	} catch {
		return false;
	}
}

/**
 * The API only has POST /api/dev/login when it runs with DEV_LOGIN=true. A GET answers 405 when the
 * route exists and 404 when it does not, without logging anyone in.
 */
export async function devLoginEnabled(): Promise<boolean> {
	try {
		const response = await fetch(`${apiUrl}/api/dev/login`);
		return response.status === 405;
	} catch {
		return false;
	}
}

/**
 * The browser goes to the API itself to log in with Gamma, since the API sets the session cookie.
 * Deployed, /api is on the same domain. In development the API runs on its own port, and cookies
 * are shared between ports, so the session still reaches the web app.
 */
export function gammaLoginUrl(dev: boolean, next: string | null) {
	const base = dev ? `${apiUrl}/api/login/gamma` : '/api/login/gamma';
	return next ? `${base}?next=${encodeURIComponent(next)}` : base;
}

/**
 * Where the browser loads an event's banner from, found the same way as the Gamma login. The
 * banner's ID is in the URL, so a new banner is not hidden by a cached old one.
 */
export function bannerUrl(dev: boolean, eventId: string, bannerId: string) {
	const path = `/api/events/${encodeURIComponent(eventId)}/banner?v=${encodeURIComponent(bannerId)}`;
	return dev ? `${apiUrl}${path}` : path;
}

/**
 * Where the organizer downloads the sign-up list as CSV. Found like the banner, so the session
 * cookie goes along with the request.
 */
export function signUpsCsvUrl(dev: boolean, eventId: string) {
	const path = `/api/events/${encodeURIComponent(eventId)}/signups.csv`;
	return dev ? `${apiUrl}${path}` : path;
}

export function loginPath(returnTo: string) {
	return `${resolve('/login')}?next=${encodeURIComponent(returnTo)}`;
}
