import { resolve } from '$app/paths';

/**
 * The pages under /host that change an event are used from two lists: the organizer's own events and
 * the admin's list of all events. ?from=admin remembers which one to go back to.
 */
export type ManageList = 'host' | 'admin';

export const manageList = (url: { searchParams: Pick<URLSearchParams, 'get'> }): ManageList =>
	url.searchParams.get('from') === 'admin' ? 'admin' : 'host';

export const listPath = (list: ManageList) =>
	list === 'admin' ? resolve('/admin') : resolve('/host');

export const fromQuery = (list: ManageList) => (list === 'admin' ? '?from=admin' : '');
