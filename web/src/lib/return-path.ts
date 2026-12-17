/**
 * Only paths on this site are followed, so a crafted link cannot send someone elsewhere.
 */
const onThisSite = /^\/(?![/\\])[\w\-./%?=&+~:,@!*'()#]*$/;

/**
 * Where to send the user back to after logging in, saving and so on. The page to return to travels
 * in ?next=, through the pages and form actions in between.
 */
export function nextPath(url: { searchParams: Pick<URLSearchParams, 'get'> }): string | null {
	const next = url.searchParams.get('next');
	return next && onThisSite.test(next) ? next : null;
}

export const returnPath = (url: Parameters<typeof nextPath>[0], fallback: string) =>
	nextPath(url) ?? fallback;

/**
 * The page at the URL, with its query. A form action posts to ?/name, which is not part of the page.
 */
export function currentPath(url: Pick<URL, 'pathname' | 'search'>): string {
	const params = new URLSearchParams(url.search);
	for (const key of [...params.keys()]) if (key.startsWith('/')) params.delete(key);
	const search = params.toString();
	return search ? `${url.pathname}?${search}` : url.pathname;
}

/**
 * Adds ?next= to a link or a form action, which may already have a query or be only a query.
 */
export function withNext(href: string, next: string | null): string {
	if (!next) return href;
	return `${href}${href.includes('?') ? '&' : '?'}next=${encodeURIComponent(next)}`;
}

/** A list of events opens scrolled to the event that was changed. */
export function atEvent(path: string, id: string): string {
	const list = path.split(/[?#]/)[0];
	return ['/', '/host', '/admin', '/signups'].includes(list)
		? `${path.split('#')[0]}#event-${id}`
		: path;
}
