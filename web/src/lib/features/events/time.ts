/**
 * The API sends and takes Swedish wall-clock times without a zone, like 2026-12-03T18:00.
 */
const stockholmClock = new Intl.DateTimeFormat('sv-SE', {
	timeZone: 'Europe/Stockholm',
	dateStyle: 'short',
	timeStyle: 'short'
});

/**
 * The moment a Swedish wall-clock time refers to, or undefined if there is no such time.
 */
export function stockholmTime(local: string) {
	if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(local)) return;
	/**
	 * Match the entered wall time against summer and winter time. The skipped spring hour has no match.
	 */
	for (const offset of ['+02:00', '+01:00']) {
		const date = new Date(local + offset);
		if (
			Number.isFinite(date.getTime()) &&
			stockholmClock.format(date) === local.replace('T', ' ')
		) {
			return date.toISOString();
		}
	}
}

export function localDateTime(iso: string) {
	return stockholmClock.format(new Date(iso)).replace(' ', 'T');
}
