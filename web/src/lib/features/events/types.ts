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

// 'full' means that new sign-ups join the queue.
export type RegistrationStatus = 'open' | 'full' | 'closed';
export type EventStatus = 'DRAFT' | 'PUBLISHED' | 'CANCELLED' | 'FINISHED';

// Mirrors EventStatus.canEdit in the server's model.
export function canEditEvent(event: StudentEvent): boolean {
	return (
		event.status === 'DRAFT' ||
		(event.status === 'PUBLISHED' && Date.now() < Date.parse(event.startsAt))
	);
}

// Mirrors EventBanner in the server's model.
export const bannerTypes = ['image/jpeg', 'image/png', 'image/webp'];
export const maxBannerBytes = 2 * 1024 * 1024;

// One kind of ticket. The ID is only set once the server has stored it.
export interface TicketOption {
	id?: number;
	name: string;
	price: number;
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
	capacity: number;
	spotsLeft: number;
	registrationDeadline: string;
	dressCode: string;
	includesFood: boolean;
	// When there are ticket options, the price above is the lowest of them.
	ticketOptions: (TicketOption & { id: number })[];
	paymentInstructions?: string;
	bannerUrl?: string;
}

// The current user's own sign-up. The queue position is only set while queued.
export interface Registration {
	status: 'ATTENDING' | 'QUEUED';
	queuePosition?: number;
	ticket?: TicketOption;
	paid: boolean;
}

// An event the current user is attending or queued for.
export interface MySignUp {
	event: StudentEvent;
	registration: Registration;
}

// One person on an organizer's sign-up list.
export interface Participant {
	userId: string;
	userName: string;
	userNick: string;
	ticket?: TicketOption;
	paid: boolean;
}

// The queue is in the order people will get a spot.
export interface SignUpList {
	attendees: Participant[];
	queue: Participant[];
}

// A user who can manage an event, or who can be added to it.
export interface Organizer {
	id: string;
	name: string;
	nick: string;
	// The one who created the event. They cannot be removed.
	creator: boolean;
}
