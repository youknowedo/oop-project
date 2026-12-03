import type { Cookies } from '@sveltejs/kit';

// The web server calls the API itself and passes on the visitor's session cookie.
// In production API_URL points at the server over the private network.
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
	if (body !== undefined) headers.set('content-type', 'application/json');

	const response = await fetch(`${apiUrl}/api${path}`, {
		method,
		headers,
		body: body === undefined ? undefined : JSON.stringify(body)
	});
	if (!response.ok) {
		const { error } = await response.json().catch(() => ({ error: response.statusText }));
		throw new ApiError(response.status, error);
	}
	onResponse?.(response);
	return response.status === 204 ? (undefined as T) : response.json();
}
