import { dev } from '$app/env';
import { fail } from '@sveltejs/kit';
import { ApiError, actionError, signUpsCsvUrl } from '#lib/server/api.ts';
import {
	closeSignUp,
	signupReminder,
	setSignupReminder,
	listParticipants,
	listSignUps,
	markNoShow,
	markRemainingNoShow,
	removeGuest,
	setCheckedIn,
	setPaid,
	undoNoShow
} from '#lib/server/events.ts';
import { currentPath } from '#lib/return-path.ts';
import type { Actions, PageServerLoad } from './$types';

/**
 * The sign-up list is for the people who run the event. The API answers 403 or 404 for everyone
 * else, so those get no list and the page leaves the section out. Having the list is also how the
 * page knows the viewer runs the event. A draft has no list, but only its organizer can open it.
 * Other signed-in users see attendee nicknames instead.
 */
export const load = (async ({ parent, cookies }) => {
	const { event, user } = await parent();
	if (!user) return { signUps: undefined, canManage: false };
	const reminder =
		event.registrationStatus === 'upcoming' && (await signupReminder(cookies, event.id)).enabled;
	const guestView = async () => ({
		signUps: undefined,
		reminder,
		participants: await listParticipants(cookies, event.id),
		canManage: false
	});
	if (!user.canOrganize) return guestView();
	if (event.status === 'DRAFT') return { signUps: undefined, canManage: true };
	try {
		return {
			reminder,
			signUps: await listSignUps(cookies, event.id),
			signUpsCsvUrl: signUpsCsvUrl(dev, event.id),
			canManage: true
		};
	} catch (error) {
		if (error instanceof ApiError && (error.status === 403 || error.status === 404))
			return guestView();
		throw error;
	}
}) satisfies PageServerLoad;

export const actions = {
	reminder: async ({ params, cookies, request, url }) => {
		const data = await request.formData();
		try {
			await setSignupReminder(cookies, params.id, data.get('enabled') === 'true');
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, {
				reminderError: 'Det gick inte att ändra påminnelsen. Ladda om sidan och försök igen.'
			});
		}
	},

	/** Only event organizers can change a guest’s payment status. */
	paid: async ({ params, cookies, request, url }) => {
		const data = await request.formData();
		const userId = data.get('userId');
		if (typeof userId !== 'string' || !userId) return fail(400, { message: 'Välj en deltagare.' });
		try {
			await setPaid(cookies, params.id, userId, data.get('paid') === 'true');
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att ändra betalningsstatusen.' });
		}
	},
	/**
	 * Closes the sign-up and stays on the event page. The lists have their own version that goes back
	 * to the list.
	 */
	closeSignUp: async ({ params, cookies, url }) => {
		try {
			await closeSignUp(cookies, params.id);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Anmälan kunde inte stängas. Försök igen.' });
		}
	},
	/**
	 * Takes a guest off the list, or out of the queue. A freed spot goes to the next in the queue.
	 */
	removeGuest: async ({ params, cookies, request, url }) => {
		const data = await request.formData();
		const registrationId = data.get('registrationId');
		const list = data.get('list');
		if (
			typeof registrationId !== 'string' ||
			!registrationId ||
			(list !== 'attendees' && list !== 'queue')
		)
			return fail(400, { message: 'Välj en deltagare.' });
		try {
			await removeGuest(cookies, params.id, list, registrationId);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att ta bort deltagaren.' });
		}
	},
	checkIn: async ({ params, cookies, request, url }) => {
		const data = await request.formData();
		const userId = data.get('userId');
		if (typeof userId !== 'string' || !userId) return fail(400, { message: 'Välj en deltagare.' });
		try {
			await setCheckedIn(cookies, params.id, userId, data.get('checkedIn') === 'true');
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att ändra närvaron.' });
		}
	},
	undoNoShow: async ({ params, cookies, request, url }) => {
		const userId = (await request.formData()).get('userId');
		if (typeof userId !== 'string' || !userId) return fail(400, { message: 'Välj en deltagare.' });
		try {
			await undoNoShow(cookies, params.id, userId);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att ångra markeringen.' });
		}
	},
	markRemainingNoShow: async ({ params, cookies, url }) => {
		try {
			await markRemainingNoShow(cookies, params.id);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att markera deltagarna som uteblivna.' });
		}
	},
	/** Marks an attendee as a no-show, which weighs on their place in later queues. */
	noShow: async ({ params, cookies, request, url }) => {
		const userId = (await request.formData()).get('userId');
		if (typeof userId !== 'string' || !userId) return fail(400, { message: 'Välj en deltagare.' });
		try {
			await markNoShow(cookies, params.id, userId);
		} catch (cause) {
			const { status } = actionError(cause, currentPath(url));
			return fail(status, { message: 'Det gick inte att markera deltagaren som uteblivande.' });
		}
	}
} satisfies Actions;
