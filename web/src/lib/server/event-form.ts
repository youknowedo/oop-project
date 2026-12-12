import { fail } from '@sveltejs/kit';
import {
	bannerTypes,
	eventCategories,
	maxBannerBytes,
	type StudentEvent
} from '#lib/features/events/types.ts';
import { localDateTime, stockholmTime } from '#lib/features/events/time.ts';
import { categoryCode, type EventBody } from './events.ts';

export function eventFormValues(event: StudentEvent) {
	return {
		title: event.title,
		summary: event.summary,
		description: event.description.join('\n'),
		category: event.category,
		organizer: event.organizer,
		location: event.location,
		startsAt: localDateTime(event.startsAt),
		endsAt: localDateTime(event.endsAt),
		// Empty when sign-up closes at the start, so the deadline follows a new start time.
		signupDeadline:
			event.registrationDeadline === event.startsAt
				? ''
				: localDateTime(event.registrationDeadline),
		capacity: String(event.capacity),
		price: event.price === null ? '' : String(event.price),
		includesFood: event.includesFood,
		bannerUrl: event.bannerUrl
	};
}

export type EventFormValues = Omit<ReturnType<typeof eventFormValues>, 'category'> & {
	category: string;
};

export function validateEventForm(data: FormData, original?: StudentEvent) {
	const field = (name: string) => {
		const value = data.get(name);
		return typeof value === 'string' ? value.trim() : '';
	};
	const values = {
		title: field('title'),
		summary: field('summary'),
		description: field('description'),
		category: field('category'),
		organizer: field('organizer'),
		location: field('location'),
		startsAt: field('startsAt'),
		endsAt: field('endsAt'),
		signupDeadline: field('signupDeadline'),
		capacity: field('capacity'),
		price: field('price'),
		includesFood: data.get('includesFood') === 'on',
		bannerUrl: original?.bannerUrl
	};
	const invalid = (message: string) => fail(400, { message, values });
	const category = eventCategories.find((item) => item === values.category);
	if (!category) return invalid('Välj en kategori för eventet.');
	for (const key of ['title', 'organizer', 'location'] as const) {
		if (!values[key] || values[key].length > 120) {
			return invalid('Titel, arrangör och plats måste innehålla mellan 1 och 120 tecken vardera.');
		}
	}
	if (!values.summary || values.summary.length > 240 || values.description.length > 4000) {
		return invalid(
			'Skriv en kort sammanfattning på högst 240 tecken. Beskrivningen får vara högst 4 000 tecken.'
		);
	}
	// A file input that was left empty still sends an empty file.
	const upload = data.get('banner');
	const file = upload instanceof File && upload.size > 0 ? upload : undefined;
	if (file && (!bannerTypes.includes(file.type) || file.size > maxBannerBytes))
		return invalid('Bannern måste vara en JPEG-, PNG- eller WebP-bild på högst 2 MB.');
	const banner = file ?? (data.get('removeBanner') === 'on' ? null : undefined);
	const startsAt = stockholmTime(values.startsAt);
	const endsAt = stockholmTime(values.endsAt);
	if (!startsAt || !endsAt || startsAt >= endsAt) {
		return invalid('Ange giltiga tider i svensk tid. Eventet måste sluta efter att det börjar.');
	}
	if (original?.status !== 'DRAFT' && Date.parse(startsAt) <= Date.now())
		return invalid('Välj en starttid i framtiden.');
	// Empty keeps sign-up open until the event starts. A past time closes it right away.
	const deadline = values.signupDeadline ? stockholmTime(values.signupDeadline) : undefined;
	if (values.signupDeadline && !deadline) return invalid('Ange en giltig tid för sista anmälan.');
	if (deadline && Date.parse(deadline) >= Date.parse(startsAt))
		return invalid('Sista anmälan måste vara före att eventet börjar.');
	const capacity = Number(values.capacity);
	// Empty means the price is not decided yet, which is not the same as 0 (free).
	const price = values.price === '' ? null : Number(values.price);
	// The API stores both as 32-bit integers.
	const maxNumber = 2_147_483_647;
	if (!Number.isSafeInteger(capacity) || capacity < 1 || capacity > maxNumber)
		return invalid('Ange minst en plats.');
	if (original && capacity < original.capacity - original.spotsLeft)
		return invalid('Antalet platser måste rymma alla som redan är anmälda.');
	if (price !== null && (!Number.isSafeInteger(price) || price < 0 || price > maxNumber))
		return invalid('Ange priset i hela kronor, minst 0, eller lämna fältet tomt.');

	return {
		body: {
			name: values.title,
			summary: values.summary,
			description: values.description.replace(/\r\n/g, '\n'),
			category: categoryCode(category),
			date: values.startsAt,
			endDate: values.endsAt,
			organizer: values.organizer,
			location: values.location,
			price,
			capacity,
			signupDeadline: values.signupDeadline || null,
			dressCode: original?.dressCode ?? 'Valfri',
			includesFood: values.includesFood
		} satisfies EventBody,
		banner,
		values
	};
}
