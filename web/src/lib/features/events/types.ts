import type { SortOrder } from './sort';

export const eventCategoryLabels = {
	SITTNING: 'Sittning',
	PUB: 'Pub & häng',
	STUDY_LIFE: 'Studieliv'
} as const;

export const eventCategories = Object.values(eventCategoryLabels);
export type EventCategoryCode = keyof typeof eventCategoryLabels;
export type EventCategory = (typeof eventCategories)[number];

export interface EventFilters {
	q: string;
	category: string;
	from: string;
	to: string;
	sort: SortOrder;
}

/**
 * 'full' means that new sign-ups join the queue.
 * 'upcoming' means that sign-up has not opened yet.
 */
export type RegistrationStatus = 'upcoming' | 'open' | 'full' | 'closed';
export type EventStatus = 'DRAFT' | 'PUBLISHED' | 'CANCELLED' | 'FINISHED';
export type AllocationMethod = 'FIRST_COME_FIRST_SERVED' | 'WEIGHTED';

/** Mirrors EventStatus.canEdit in the server's model. */
export function canEditEvent(event: StudentEvent): boolean {
	return (
		event.status === 'DRAFT' ||
		(event.status === 'PUBLISHED' && Date.now() < Date.parse(event.startsAt))
	);
}

/**
 * Whether the user can change the event: an admin can change every event, an organizer the ones
 * they organize, by name or through the organizing group. Mirrors Event.isManagedBy in the server.
 */
export function canManageEvent(
	event: StudentEvent,
	user:
		| {
				id: string;
				role: 'STUDENT' | 'ORGANIZER' | 'ADMIN';
				canOrganize: boolean;
				groups: string[];
		  }
		| null
		| undefined
): boolean {
	if (!user) return false;
	return (
		user.role === 'ADMIN' ||
		(user.canOrganize &&
			(event.organizerIds.includes(user.id) || user.groups.includes(event.organizer)))
	);
}

/** Mirrors EventBanner in the server's model. */
export const bannerTypes = ['image/jpeg', 'image/png', 'image/webp'];
export const maxBannerBytes = 2 * 1024 * 1024;
/** Both the event page and the event cards display a 3:1 banner. */
export const bannerWidth = 1200;
export const bannerHeight = 400;

/** One kind of ticket. The ID is only set once the server has stored it. */
export interface TicketOption {
	id?: number;
	name: string;
	price: number;
}

export const questionTypeLabels = {
	TEXT: 'Fritext',
	SINGLE_CHOICE: 'Ett alternativ',
	MULTIPLE_CHOICE: 'Flera alternativ',
	SCALE: 'Skala 1–5',
	SCRAMBLED: 'Bokstavsvalet (roligt)'
} as const;
export type QuestionType = keyof typeof questionTypeLabels;

/** Mirrors SignUpQuestion in the server's model. */
export const maxQuestions = 20;
export const maxPromptLength = 200;
export const maxOptionLength = 100;
export const maxOptions = 20;
export const maxTextAnswerLength = 1000;
export const maxScrambledAnswerLength = 100;
export const scaleValues = ['1', '2', '3', '4', '5'];

/**
 * A question the organizer asks when people sign up. Only choice questions have options. The id is
 * not set for a question that is not saved yet.
 */
export interface SignUpQuestion {
	id?: number;
	prompt: string;
	type: QuestionType;
	required: boolean;
	options: string[];
}

export interface StudentEvent {
	id: string;
	status: EventStatus;
	title: string;
	summary: string;
	description: string[];
	category: EventCategory;
	startsAt: string;
	endsAt: string;
	location: string;
	organizer: string;
	price: number | null;
	registrationStatus: RegistrationStatus;
	/** Both are null when the event has no cap on attendees. */
	capacity: number | null;
	allocationStrategy: AllocationMethod;
	spotsLeft: number | null;
	attendeeCount: number;
	/** Null when sign-up opens as soon as the event is published. */
	registrationOpens: string | null;
	registrationDeadline: string;
	dressCode: string;
	includesFood: boolean;
	/** When there are ticket options, the price above is the lowest of them. */
	ticketOptions: (TicketOption & { id: number })[];
	paymentInstructions?: string;
	/** Digits only. Lets guests open Swish with the amount and message filled in. */
	swishNumber?: string;
	bannerUrl?: string;
	questions: SignUpQuestion[];
	/** The ids of the users who organize the event. */
	organizerIds: string[];
}

/** The current user's own sign-up. The queue position is only set while queued. */
export interface Registration {
	status: 'ATTENDING' | 'QUEUED';
	queuePosition?: number;
	ticket?: TicketOption;
	paid: boolean;
}

/** An event the current user is attending or queued for. */
export interface MySignUp {
	event: StudentEvent;
	registration: Registration;
}

/** One person on an organizer's sign-up list. */
export interface Participant {
	/** The ID of the registration, which is what removing a guest goes by. */
	registrationId: string;
	userId: string;
	userName: string;
	userNick: string;
	ticket?: TicketOption;
	paid: boolean;
	checkedIn: boolean;
	/** Set by the event page for the people in SignUpList.noShows. */
	noShow?: boolean;
	foodPreferences: string[];
	/** The values they gave, by question id. A question they did not answer is left out. */
	answers: Record<string, string[]>;
}

/**
 * What the API answered to a scanned QR code. The guest is missing if the code led to no sign-up.
 */
export interface CheckInResult {
	outcome: 'CHECKED_IN' | 'ALREADY_CHECKED_IN' | 'QUEUED' | 'NOT_SIGNED_UP' | 'EXPIRED' | 'INVALID';
	guest?: Participant;
	/** When the guest was checked in, as a Swedish wall-clock time. */
	checkedInAt?: string;
}

/** The queue is in the order people will get a spot. */
export interface SignUpList {
	attendees: Participant[];
	/** Had a spot, but were marked as not having shown up. */
	noShows: Participant[];
	queue: Participant[];
	questions: SignUpQuestion[];
}

/** A user who can manage an event, or who can be added to it. */
export interface Organizer {
	id: string;
	name: string;
	nick: string;
	/** The one who created the event. They cannot be removed. */
	creator: boolean;
	/**
	 * The organizing group, if they organize the event by being in it. They cannot be removed either.
	 */
	group: string | null;
}
