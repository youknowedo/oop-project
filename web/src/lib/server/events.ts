import { error, type Cookies } from '@sveltejs/kit';
import { dev } from '$app/env';
import {
	canEditEvent,
	canManageEvent,
	eventCategoryLabels,
	type CheckInResult,
	type EventCategory,
	type EventCategoryCode,
	type AllocationMethod,
	type EventStatus,
	type MySignUp,
	type Organizer,
	type Registration,
	type SignUpList,
	type SignUpQuestion,
	type StudentEvent,
	type TicketOption
} from '#lib/features/events/types.ts';
import { stockholmTime } from '#lib/features/events/time.ts';
import { api, ApiError, bannerUrl } from './api.ts';
import { requireOrganizer } from './session.ts';

/**
 * The body of POST /api/events and PUT /api/events/{id}. Times are Swedish wall-clock times.
 */
export interface EventBody {
	name: string;
	summary: string;
	description: string;
	category: EventCategoryCode;
	location: string;
	organizer: string;
	price: number | null;
	dressCode: string;
	includesFood: boolean;
	paymentInstructions: string | null;
	swishNumber: string | null;
	ticketOptions: TicketOption[];
	date: string;
	endDate: string;
	/** Null means no cap on attendees. */
	capacity: number | null;
	allocationStrategy: AllocationMethod;
	signupOpens: string | null;
	signupDeadline: string | null;
}

/** An event as the API returns it. */
interface ApiEvent extends Omit<
	EventBody,
	| 'capacity'
	| 'signupOpens'
	| 'signupDeadline'
	| 'paymentInstructions'
	| 'swishNumber'
	| 'ticketOptions'
> {
	paymentInstructions: string | null;
	swishNumber: string | null;
	ticketOptions: (TicketOption & { id: number })[];
	id: string;
	status: EventStatus;
	signupOpens: string | null;
	signupDeadline: string;
	/** Both are left out when the event has no cap on attendees. */
	capacity?: number | null;
	availableSpots?: number | null;
	attendeeCount: number;
	allocationStrategy: AllocationMethod;
	signupOpen: boolean;
	signupUpcoming: boolean;
	bannerId?: string;
	questions: (SignUpQuestion & { id: number })[];
	organizerIds: string[];
}

export function categoryCode(label: EventCategory) {
	const codes = Object.keys(eventCategoryLabels) as EventCategoryCode[];
	return codes.find((code) => eventCategoryLabels[code] === label)!;
}

/**
 * An event created directly through the API may have seconds, or a time that the clocks skip.
 */
function instant(local: string) {
	const minutes = local.slice(0, 16);
	return stockholmTime(minutes) ?? new Date(minutes).toISOString();
}

function toEvent(event: ApiEvent): StudentEvent {
	return {
		id: event.id,
		status: event.status,
		title: event.name,
		summary: event.summary,
		description: event.description.split('\n').filter(Boolean),
		category: eventCategoryLabels[event.category],
		startsAt: instant(event.date),
		endsAt: instant(event.endDate),
		location: event.location,
		organizer: event.organizer,
		price: event.price,
		registrationStatus: event.signupUpcoming
			? 'upcoming'
			: !event.signupOpen
				? 'closed'
				: event.availableSpots == null || event.availableSpots > 0
					? 'open'
					: 'full',
		capacity: event.capacity ?? null,
		allocationStrategy: event.allocationStrategy,
		spotsLeft: event.availableSpots ?? null,
		attendeeCount: event.attendeeCount,
		registrationOpens: event.signupOpens ? instant(event.signupOpens) : null,
		registrationDeadline: instant(event.signupDeadline),
		dressCode: event.dressCode,
		includesFood: event.includesFood,
		ticketOptions: event.ticketOptions,
		paymentInstructions: event.paymentInstructions ?? undefined,
		swishNumber: event.swishNumber ?? undefined,
		bannerUrl: event.bannerId ? bannerUrl(dev, event.id, event.bannerId) : undefined,
		questions: event.questions,
		organizerIds: event.organizerIds
	};
}

const eventPath = (id: string) => `/events/${encodeURIComponent(id)}`;

async function fetchEventList(cookies: Cookies, path: string, filters?: URLSearchParams) {
	const search = filters?.toString();
	return (await api<ApiEvent[]>(cookies, search ? `${path}?${search}` : path)).map(toEvent);
}

/** Soonest first. Includes the viewer's own drafts, if they are an organizer. */
export function listEvents(cookies: Cookies, filters?: URLSearchParams): Promise<StudentEvent[]> {
	return fetchEventList(cookies, '/events', filters);
}

export async function findEvent(cookies: Cookies, id: string): Promise<StudentEvent | undefined> {
	try {
		return toEvent(await api<ApiEvent>(cookies, eventPath(id)));
	} catch (error) {
		if (error instanceof ApiError && error.status === 404) return undefined;
		throw error;
	}
}

export function listHostEvents(
	cookies: Cookies,
	filters?: URLSearchParams
): Promise<StudentEvent[]> {
	return fetchEventList(cookies, '/me/events', filters);
}

/** Every organizer's events. The API only answers admins. */
export function listAllEvents(
	cookies: Cookies,
	filters?: URLSearchParams
): Promise<StudentEvent[]> {
	return fetchEventList(cookies, '/admin/events', filters);
}

/**
 * For the host pages about one event. Organizers get the events they organize and admins get any
 * event. An event the user cannot manage answers 404, like one that does not exist.
 */
export async function requireManagedEvent(
	cookies: Cookies,
	url: URL,
	id: string
): Promise<StudentEvent> {
	const user = await requireOrganizer(cookies, url);
	const event = await findEvent(cookies, id);
	if (!event || !canManageEvent(event, user))
		error(404, 'Eventet kunde inte hittas bland dina event.');
	return event;
}

/**
 * For the host pages that change one event. Drafts, and published events that have not started,
 * can be edited, and also deleted or cancelled.
 */
export async function requireChangeableEvent(
	cookies: Cookies,
	url: URL,
	id: string,
	lockedMessage: string
): Promise<StudentEvent> {
	const event = await requireManagedEvent(cookies, url, id);
	if (!canEditEvent(event)) error(409, lockedMessage);
	return event;
}

/** A new file replaces the banner, null removes it and undefined leaves it as it is. */
export async function saveBanner(cookies: Cookies, id: string, banner: File | null | undefined) {
	if (banner === undefined) return;
	await api(cookies, `${eventPath(id)}/banner`, {
		method: banner ? 'PUT' : 'DELETE',
		body: banner ?? undefined
	});
}

/**
 * The API creates a draft, which gets its banner and is then published. A draft that cannot be
 * finished is removed again, so a retry does not leave copies behind.
 */
export async function publishEvent(
	cookies: Cookies,
	body: EventBody,
	banner: File | null | undefined,
	questions: SignUpQuestion[]
): Promise<StudentEvent> {
	const { id } = await api<ApiEvent>(cookies, '/events', { method: 'POST', body });
	try {
		await saveBanner(cookies, id, banner);
		await saveQuestions(cookies, id, questions);
		return toEvent(await api<ApiEvent>(cookies, `${eventPath(id)}/publish`, { method: 'POST' }));
	} catch (error) {
		await deleteOrCancelEvent(cookies, id).catch(() => {});
		throw error;
	}
}

/**
 * Replaces all the questions. The API refuses a change once people have signed up, but accepts the
 * questions the event already has.
 */
export async function saveQuestions(cookies: Cookies, id: string, questions: SignUpQuestion[]) {
	const body = {
		questions: questions.map(({ prompt, type, required, options }) => ({
			prompt,
			type,
			required,
			options
		}))
	};
	await api(cookies, `${eventPath(id)}/questions`, { method: 'PUT', body });
}

export function signupReminder(cookies: Cookies, id: string) {
	return api<{ enabled: boolean }>(cookies, `${eventPath(id)}/signup-reminder`);
}

export function setSignupReminder(cookies: Cookies, id: string, enabled: boolean) {
	return api(cookies, `${eventPath(id)}/signup-reminder`, { method: 'PUT', body: { enabled } });
}

export async function updateEvent(cookies: Cookies, id: string, body: EventBody) {
	await api(cookies, eventPath(id), { method: 'PUT', body });
}

export async function closeSignUp(cookies: Cookies, id: string) {
	await api(cookies, `${eventPath(id)}/close-signup`, { method: 'POST' });
}

/** Deletes a draft, but cancels a published event, which stays visible. */
export async function deleteOrCancelEvent(cookies: Cookies, id: string) {
	await api(cookies, eventPath(id), { method: 'DELETE' });
}

/** Every event the current user is attending or queued for, in the API's order. */
export async function listMySignUps(cookies: Cookies): Promise<MySignUp[]> {
	const registrations = await api<(Registration & { event: ApiEvent })[]>(cookies, '/me/signups');
	return registrations.map(({ event, status, queuePosition, ticket, paid }) => ({
		event: toEvent(event),
		registration: { status, queuePosition, ticket, paid }
	}));
}

/**
 * The current user's sign-ups by event id, for the tags on the event cards. Empty for a guest,
 * since the API only answers a logged in user.
 */
export async function mySignUpsById(cookies: Cookies): Promise<Record<string, Registration>> {
	try {
		const signUps = await listMySignUps(cookies);
		return Object.fromEntries(signUps.map(({ event, registration }) => [event.id, registration]));
	} catch {
		return {};
	}
}

export async function findRegistration(
	cookies: Cookies,
	eventId: string
): Promise<Registration | undefined> {
	const signUps = await listMySignUps(cookies);
	return signUps.find(({ event }) => event.id === eventId)?.registration;
}

/** The API only answers the event's organizer. */
export function listSignUps(cookies: Cookies, eventId: string): Promise<SignUpList> {
	return api<SignUpList>(cookies, `${eventPath(eventId)}/signups`);
}

/**
 * The nicks of the attendees, left out for those who opted out. The API only answers a logged in
 * user.
 */
export function listParticipants(cookies: Cookies, eventId: string) {
	return api<{ nick?: string }[]>(cookies, `${eventPath(eventId)}/participants`);
}

/**
 * The answers are the values given to each question, by question id. The ticket option is only
 * given for an event that has some.
 */
export async function signUp(
	cookies: Cookies,
	eventId: string,
	answers: Map<number, string[]>,
	ticketOptionId?: number
) {
	const body = {
		answers: [...answers].map(([questionId, values]) => ({ questionId, values })),
		ticketOptionId
	};
	await api(cookies, `${eventPath(eventId)}/signups`, { method: 'POST', body });
}

/** Marks whether a guest has paid. The API only answers the event's organizers. */
export async function setPaid(cookies: Cookies, eventId: string, userId: string, paid: boolean) {
	await api(cookies, `${eventPath(eventId)}/signups/${encodeURIComponent(userId)}/paid`, {
		method: 'PUT',
		body: { paid }
	});
}

/**
 * Marks an attendee as a no-show. The API only answers the event's organizers, and only after the
 * event has finished.
 */
export async function markNoShow(cookies: Cookies, eventId: string, userId: string) {
	await api(cookies, `${eventPath(eventId)}/signups/${encodeURIComponent(userId)}/no-show`, {
		method: 'POST'
	});
}

export async function undoNoShow(cookies: Cookies, eventId: string, userId: string) {
	await api(cookies, `${eventPath(eventId)}/signups/${encodeURIComponent(userId)}/no-show`, {
		method: 'DELETE'
	});
}

/** Marks everyone with a spot who has not been checked in as a no-show. */
export async function markRemainingNoShow(cookies: Cookies, eventId: string) {
	await api(cookies, `${eventPath(eventId)}/no-shows`, { method: 'POST' });
}

/**
 * Checks an attendee in, or takes the check-in back. Possible once the event has started.
 */
export async function setCheckedIn(
	cookies: Cookies,
	eventId: string,
	userId: string,
	checkedIn: boolean
) {
	await api(cookies, `${eventPath(eventId)}/signups/${encodeURIComponent(userId)}/check-in`, {
		method: 'PUT',
		body: { checkedIn }
	});
}

/**
 * Removes a guest, found by the ID of their registration, from the attendees or from the queue.
 * The API only lets the event's organizers do it.
 */
export async function removeGuest(
	cookies: Cookies,
	eventId: string,
	list: 'attendees' | 'queue',
	registrationId: string
) {
	await api(cookies, `${eventPath(eventId)}/${list}/${encodeURIComponent(registrationId)}`, {
		method: 'DELETE'
	});
}

export async function cancelSignUp(cookies: Cookies, eventId: string) {
	await api(cookies, `${eventPath(eventId)}/signups/me`, { method: 'DELETE' });
}

/** The users who can manage the event. The API only answers them and admins. */
export function listOrganizers(cookies: Cookies, eventId: string): Promise<Organizer[]> {
	return api<Organizer[]>(cookies, `${eventPath(eventId)}/organizers`);
}

/** Users who can be added as organizers and whose name or nick contains the text. */
export function searchOrganizers(cookies: Cookies, text: string): Promise<Organizer[]> {
	return api<Organizer[]>(cookies, `/organizers?q=${encodeURIComponent(text)}`);
}

export async function addOrganizer(cookies: Cookies, eventId: string, userId: string) {
	await api(cookies, `${eventPath(eventId)}/organizers/${encodeURIComponent(userId)}`, {
		method: 'PUT'
	});
}

export async function removeOrganizer(cookies: Cookies, eventId: string, userId: string) {
	await api(cookies, `${eventPath(eventId)}/organizers/${encodeURIComponent(userId)}`, {
		method: 'DELETE'
	});
}

/** Sends the text of a scanned QR code to the API, which checks the guest in if it can. */
export function scanCode(cookies: Cookies, eventId: string, code: string): Promise<CheckInResult> {
	return api<CheckInResult>(cookies, `${eventPath(eventId)}/check-ins`, {
		method: 'POST',
		body: { code }
	});
}
