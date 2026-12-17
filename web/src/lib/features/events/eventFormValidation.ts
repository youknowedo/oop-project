import { maxOptionLength, maxOptions } from './types.ts';
import { stockholmTime } from './time.ts';

type Field = HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement;

function fieldError(field: Field) {
	const value = field.value.trim();
	if (field.required && !value) return field.dataset.missing;

	if (field.id.startsWith('options-') && value) {
		const options = value
			.split('\n')
			.map((line) => line.trim())
			.filter(Boolean);
		if (options.length < 2 || options.length > maxOptions)
			return `Skriv 2–${maxOptions} svarsalternativ, ett per rad.`;
		if (new Set(options).size !== options.length) return 'Skriv olika svarsalternativ.';
		if (options.some((option) => option.length > maxOptionLength))
			return `Använd högst ${maxOptionLength} tecken per alternativ.`;
	}

	if (field.type === 'datetime-local' && value) {
		const time = stockholmTime(value);
		if (!time) return 'Ange ett giltigt datum och klockslag i svensk tid.';
		if (field.id === 'startsAt' && Date.parse(time) <= Date.now())
			return 'Välj en starttid i framtiden.';
		if (field.id === 'endsAt' && field.validity.rangeUnderflow)
			return 'Välj en sluttid efter eventets start.';
	}
	if (!field.validity.valid) {
		if (field.name === 'capacity') return 'Ange ett heltal på minst 1.';
		if (field.name === 'ticketPrice') return 'Ange priset i hela kronor, minst 0.';
		return field.validationMessage;
	}
}

/** Collect every error in form order, including fields added for tickets and questions. */
export function eventFieldErrors(form: HTMLFormElement) {
	const errors: Record<string, string> = {};
	for (const field of form.querySelectorAll<Field>('[data-missing]')) {
		if (!field.willValidate) continue;
		const message = fieldError(field);
		if (message) errors[field.id] = message;
	}
	return errors;
}
