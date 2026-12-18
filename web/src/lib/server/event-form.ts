import { fail } from '@sveltejs/kit';
import {
	bannerTypes,
	eventCategories,
	maxBannerBytes,
	maxOptionLength,
	maxOptions,
	maxPromptLength,
	maxQuestions,
	questionTypeLabels,
	type AllocationMethod,
	type QuestionType,
	type SignUpQuestion,
	type StudentEvent
} from '#lib/features/events/types.ts';
import { localDateTime, stockholmTime } from '#lib/features/events/time.ts';
import { categoryCode, type EventBody } from './events.ts';

/**
 * The questions come as JSON in one form field, from the questions editor. Returns undefined if
 * they are not valid. Mirrors SignUpQuestion in the server's model, which checks them again.
 */
function parseQuestions(raw: string): SignUpQuestion[] | undefined {
	let list: unknown;
	try {
		list = JSON.parse(raw || '[]');
	} catch {
		return undefined;
	}
	if (!Array.isArray(list) || list.length > maxQuestions) return undefined;
	const questions: SignUpQuestion[] = [];
	for (const item of list) {
		if (typeof item !== 'object' || item === null) return undefined;
		const { prompt, type, required, options } = item as Record<string, unknown>;
		if (typeof prompt !== 'string' || !prompt.trim() || prompt.trim().length > maxPromptLength)
			return undefined;
		if (typeof type !== 'string' || !(type in questionTypeLabels)) return undefined;
		const choices = type === 'SINGLE_CHOICE' || type === 'MULTIPLE_CHOICE';
		const labels = choices
			? (Array.isArray(options) ? options : []).map((option) =>
					typeof option === 'string' ? option.trim() : ''
				)
			: [];
		if (
			choices &&
			(labels.length < 2 ||
				labels.length > maxOptions ||
				new Set(labels).size !== labels.length ||
				labels.some((label) => !label || label.length > maxOptionLength))
		)
			return undefined;
		questions.push({
			prompt: prompt.trim(),
			type: type as QuestionType,
			required: required === true,
			options: labels
		});
	}
	return questions;
}

/**
 * Questions cannot change once someone has signed up.
 *
 * Empty when sign-up closes at the start, so the deadline follows a new start time.
 */
export function eventFormValues(event: StudentEvent) {
	return {
		title: event.title,
		allocationStrategy: event.allocationStrategy,
		summary: event.summary,
		description: event.description.join('\n'),
		category: event.category,
		organizer: event.organizer,
		location: event.location,
		dressCode: event.dressCode,
		startsAt: localDateTime(event.startsAt),
		endsAt: localDateTime(event.endsAt),
		signupOpens: event.registrationOpens ? localDateTime(event.registrationOpens) : '',
		signupDeadline:
			event.registrationDeadline === event.startsAt
				? ''
				: localDateTime(event.registrationDeadline),
		capacity: event.capacity === null ? '' : String(event.capacity),
		price: event.price === null ? '' : String(event.price),
		includesFood: event.includesFood,
		paymentInstructions: event.paymentInstructions ?? '',
		swishNumber: event.swishNumber ?? '',
		ticketOptions: event.ticketOptions.map(({ id, name, price }) => ({
			id: String(id),
			name,
			price: String(price)
		})),
		bannerUrl: event.bannerUrl,
		questions: event.questions,
		hasSignUps: event.attendeeCount > 0
	};
}

export type EventFormValues = Omit<ReturnType<typeof eventFormValues>, 'category'> & {
	category: string;
};

/** A row of ticket fields, as typed. The ID is empty for a new ticket option. */
export interface TicketRow {
	id: string;
	name: string;
	price: string;
}

/** The ticket fields come in as parallel lists, one entry per row. */
function ticketRows(data: FormData): TicketRow[] {
	const list = (name: string) => data.getAll(name).map((value) => String(value).trim());
	const [ids, names, prices] = [list('ticketId'), list('ticketName'), list('ticketPrice')];
	return names.map((name, index) => ({ id: ids[index] ?? '', name, price: prices[index] ?? '' }));
}

/**
 * A row left completely empty is ignored.
 *
 * The API stores both as 32-bit integers.
 *
 * Empty means the price is not decided yet, which is not the same as 0 (free).
 *
 * Empty means no cap on attendees.
 *
 * Empty opens sign-up as soon as the event is published.
 *
 * Empty keeps sign-up open until the event starts. A past time closes it right away.
 *
 * A file input that was left empty still sends an empty file.
 */
export function validateEventForm(data: FormData, original?: StudentEvent) {
	const field = (name: string) => {
		const value = data.get(name);
		return typeof value === 'string' ? value.trim() : '';
	};
	const questions = parseQuestions(field('questions'));
	const values = {
		title: field('title'),
		allocationStrategy: (field('allocationStrategy') ||
			'FIRST_COME_FIRST_SERVED') as AllocationMethod,
		summary: field('summary'),
		description: field('description'),
		category: field('category'),
		organizer: field('organizer'),
		location: field('location'),
		dressCode: field('dressCode'),
		startsAt: field('startsAt'),
		endsAt: field('endsAt'),
		signupOpens: field('signupOpens'),
		signupDeadline: field('signupDeadline'),
		capacity: field('capacity'),
		price: field('price'),
		includesFood: data.get('includesFood') === 'on',
		paymentInstructions: field('paymentInstructions'),
		swishNumber: field('swishNumber'),
		ticketOptions: ticketRows(data),
		bannerUrl: original?.bannerUrl,
		questions: questions ?? original?.questions ?? [],
		hasSignUps: original ? original.attendeeCount > 0 : false
	};
	const invalid = (message: string) => fail(400, { message, values });
	const category = eventCategories.find((item) => item === values.category);
	if (!category) return invalid('Välj en kategori för eventet.');
	if (!['FIRST_COME_FIRST_SERVED', 'WEIGHTED'].includes(values.allocationStrategy))
		return invalid('Välj en giltig turordning för anmälan.');
	for (const key of ['title', 'organizer', 'location'] as const) {
		if (!values[key] || values[key].length > 120) {
			return invalid('Titel, arrangör och plats måste innehålla mellan 1 och 120 tecken vardera.');
		}
	}
	if (values.dressCode.length > 120) return invalid('Klädkoden får vara högst 120 tecken.');
	if (!values.summary || values.summary.length > 240 || values.description.length > 4000) {
		return invalid(
			'Skriv en kort sammanfattning på högst 240 tecken. Beskrivningen får vara högst 4 000 tecken.'
		);
	}
	if (!questions)
		return invalid(
			`Kontrollera frågorna: varje fråga behöver en text, och val-frågor behöver 2–${maxOptions} olika alternativ. Högst ${maxQuestions} frågor.`
		);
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
	if (Date.parse(startsAt) <= Date.now()) return invalid('Välj en starttid i framtiden.');
	const deadline = values.signupDeadline ? stockholmTime(values.signupDeadline) : undefined;
	if (values.signupDeadline && !deadline) return invalid('Ange en giltig tid för sista anmälan.');
	if (deadline && Date.parse(deadline) >= Date.parse(startsAt))
		return invalid('Sista anmälan måste vara före att eventet börjar.');
	const opens = values.signupOpens ? stockholmTime(values.signupOpens) : undefined;
	if (values.signupOpens && !opens) return invalid('Ange en giltig tid för när anmälan öppnar.');
	if (opens && Date.parse(opens) >= Date.parse(deadline ?? startsAt))
		return invalid('Anmälan måste öppna före sista anmälan.');
	const capacity = values.capacity === '' ? null : Number(values.capacity);
	const price = values.price === '' ? null : Number(values.price);
	const maxNumber = 2_147_483_647;
	if (
		capacity !== null &&
		(!Number.isSafeInteger(capacity) || capacity < 1 || capacity > maxNumber)
	)
		return invalid('Ange minst en plats, eller lämna fältet tomt för obegränsat antal.');
	if (original && capacity !== null && capacity < original.attendeeCount)
		return invalid('Antalet platser måste rymma alla som redan är anmälda.');
	if (price !== null && (!Number.isSafeInteger(price) || price < 0 || price > maxNumber))
		return invalid('Ange priset i hela kronor, minst 0, eller lämna fältet tomt.');

	const tickets = values.ticketOptions.filter((row) => row.name || row.price);
	if (tickets.some((row) => !row.name || row.name.length > 120))
		return invalid('Varje biljett behöver ett namn på högst 120 tecken.');
	if (
		tickets.some((row) => {
			const value = Number(row.price);
			return row.price === '' || !Number.isSafeInteger(value) || value < 0 || value > maxNumber;
		})
	)
		return invalid('Ange biljettpriset i hela kronor, minst 0.');
	if (values.swishNumber && !/^\+?[\d\s-]{7,20}$/.test(values.swishNumber))
		return invalid('Swish-numret får bara innehålla siffror, mellanslag och bindestreck.');
	if (values.paymentInstructions.length > 1000)
		return invalid('Betalningsinformationen får vara högst 1 000 tecken.');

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
			allocationStrategy: values.allocationStrategy as 'FIRST_COME_FIRST_SERVED' | 'WEIGHTED',
			signupOpens: values.signupOpens || null,
			signupDeadline: values.signupDeadline || null,
			dressCode: values.dressCode,
			includesFood: values.includesFood,
			paymentInstructions: values.paymentInstructions || null,
			swishNumber: values.swishNumber || null,
			ticketOptions: tickets.map((row) => ({
				id: row.id ? Number(row.id) : undefined,
				name: row.name,
				price: Number(row.price)
			}))
		} satisfies EventBody,
		banner,
		questions,
		values
	};
}
