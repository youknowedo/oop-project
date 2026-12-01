export const eventCategoryLabels = {
	sittning: 'Sittning',
	'pub-hang': 'Pub & häng',
	studieliv: 'Studieliv',
	'spel-hobby': 'Spel & hobby',
	'idrott-halsa': 'Idrott & hälsa',
	ovrigt: 'Övrigt'
} as const;

export const eventCategories = Object.values(eventCategoryLabels);
export type EventCategory = (typeof eventCategories)[number];
export type RegistrationStatus = 'open' | 'full' | 'closed';
export type EventStatus = 'DRAFT' | 'PUBLISHED' | 'CANCELLED' | 'FINISHED';

// Mirrors EventStatus.canEdit in the Spring Boot event model.
export function canEditEvent(event: StudentEvent): boolean {
	return (
		event.status === 'DRAFT' ||
		(event.status === 'PUBLISHED' && Date.now() < Date.parse(event.startsAt))
	);
}

export interface StudentEvent {
	id: string;
	slug: string;
	status: EventStatus;
	title: string;
	summary: string;
	description: string[];
	category?: EventCategory;
	startsAt: string;
	endsAt: string;
	location: string;
	organizer: string;
	price: number;
	registrationStatus: RegistrationStatus;
	spotsLeft: number;
	registrationDeadline: string;
	dressCode: string;
	includesFood: boolean;
}
