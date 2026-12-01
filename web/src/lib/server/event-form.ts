import { fail } from '@sveltejs/kit';
import { eventCategories, type StudentEvent } from '#lib/features/events/types.ts';

const stockholmClock = new Intl.DateTimeFormat('sv-SE', {
	timeZone: 'Europe/Stockholm',
	dateStyle: 'short',
	timeStyle: 'short'
});

function stockholmTime(local: string) {
	if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(local)) return;
	// Match the entered wall time against summer and winter time. The skipped spring hour has no match.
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

function localDateTime(iso: string) {
	return stockholmClock.format(new Date(iso)).replace(' ', 'T');
}

export function eventFormValues(event: StudentEvent) {
	return {
		title: event.title,
		summary: event.summary,
		description: event.description.join('\n'),
		category: event.category ?? '',
		organizer: event.organizer,
		location: event.location,
		startsAt: localDateTime(event.startsAt),
		endsAt: localDateTime(event.endsAt),
		capacity: String(event.spotsLeft),
		price: String(event.price),
		includesFood: event.includesFood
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
		capacity: field('capacity'),
		price: field('price'),
		includesFood: data.get('includesFood') === 'on'
	};
	const invalid = (message: string) => fail(400, { message, values });
	const category = eventCategories.find((item) => item === values.category);
	if (values.category && !category) return invalid('Välj en giltig kategori för eventet.');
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
	const startsAt =
		original && values.startsAt === localDateTime(original.startsAt)
			? original.startsAt
			: stockholmTime(values.startsAt);
	const endsAt =
		original && values.endsAt === localDateTime(original.endsAt)
			? original.endsAt
			: stockholmTime(values.endsAt);
	if (!startsAt || !endsAt || startsAt >= endsAt) {
		return invalid('Ange giltiga tider i svensk tid. Eventet måste sluta efter att det börjar.');
	}
	if (original?.status !== 'DRAFT' && Date.parse(startsAt) <= Date.now())
		return invalid('Välj en starttid i framtiden.');
	const spotsLeft = Number(values.capacity);
	const price = Number(values.price);
	if (!Number.isSafeInteger(spotsLeft) || spotsLeft < 1) return invalid('Ange minst en plats.');
	if (!values.price || !Number.isSafeInteger(price) || price < 0)
		return invalid('Ange priset i hela kronor, minst 0.');

	return {
		details: {
			title: values.title,
			summary: values.summary,
			description: values.description.split(/\r?\n/).filter(Boolean),
			category,
			startsAt,
			endsAt,
			organizer: values.organizer,
			location: values.location,
			price,
			spotsLeft,
			registrationStatus: original?.registrationStatus ?? 'open',
			registrationDeadline:
				original && original.registrationDeadline !== original.startsAt
					? original.registrationDeadline
					: startsAt,
			dressCode: original?.dressCode ?? 'Valfri',
			includesFood: values.includesFood
		} satisfies Omit<StudentEvent, 'id' | 'slug' | 'status'>
	};
}
