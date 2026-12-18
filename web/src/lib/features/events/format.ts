import type { RegistrationStatus } from './types';

/** Use the same timezone during SSR and in the browser. */
const timeZone = 'Europe/Stockholm';
const dateFormatter = new Intl.DateTimeFormat('sv-SE', {
	day: 'numeric',
	month: 'long',
	year: 'numeric',
	timeZone
});
const shortDateFormatter = new Intl.DateTimeFormat('sv-SE', {
	day: 'numeric',
	month: 'short',
	timeZone
});
const dayFormatter = new Intl.DateTimeFormat('sv-SE', { day: '2-digit', timeZone });
const monthFormatter = new Intl.DateTimeFormat('sv-SE', { month: 'short', timeZone });
const timeFormatter = new Intl.DateTimeFormat('sv-SE', {
	hour: '2-digit',
	minute: '2-digit',
	timeZone
});
const priceFormatter = new Intl.NumberFormat('sv-SE', {
	style: 'currency',
	currency: 'SEK',
	maximumFractionDigits: 0
});

export const formatDate = (value: string) => dateFormatter.format(new Date(value));
export const formatShortDate = (value: string) =>
	shortDateFormatter.format(new Date(value)).replace('.', '');
export const formatDay = (value: string) => dayFormatter.format(new Date(value));
export const formatMonth = (value: string) =>
	monthFormatter.format(new Date(value)).replace('.', '');
export const formatTime = (value: string) => timeFormatter.format(new Date(value));
export const formatPrice = (price: number | null) =>
	price === null ? 'Pris ej bestämt' : price === 0 ? 'Gratis' : priceFormatter.format(price);

/** A link that opens Swish with the receiver, amount and message filled in and locked. */
export const swishLink = (number: string, amount: number, message: string) =>
	`https://app.swish.nu/1/p/sw/?${new URLSearchParams({
		sw: number,
		amt: String(amount),
		cur: 'SEK',
		msg: message.slice(0, 50)
	})}`;

/**
 * The text of a QR code that the scanner in the Swish app reads. It holds the same payment as
 * `swishLink`: receiver, amount and message, and the final 0 locks all three. Semicolons separate
 * the fields, so the message cannot contain any.
 */
export const swishQrText = (number: string, amount: number, message: string) =>
	`C${number};${amount};${message.replaceAll(';', ' ').slice(0, 50)};0`;

/** "100–324 kr" when the ticket options differ in price, otherwise the plain price. */
export const formatPriceRange = (price: number | null, options: { price: number }[]) => {
	const prices = options.map((option) => option.price);
	if (price === null || prices.length === 0) return formatPrice(price);
	const low = Math.min(price, ...prices);
	const high = Math.max(price, ...prices);
	return low === high ? formatPrice(low) : priceFormatter.formatRange(low, high);
};

export const registrationLabels: Record<RegistrationStatus, string> = {
	upcoming: 'Anmälan har inte öppnat än',
	open: 'Anmälan öppen',
	full: 'Fullbokat',
	closed: 'Anmälan stängd'
};
