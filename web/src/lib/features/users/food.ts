/**
 * The food preferences everyone can tick. They match the options of the sign-up form that the
 * section used before this site. Anything else a person writes is saved as a preference of its own.
 */
export const foodOptions = ['Vegetariskt', 'Veganskt', 'Laktosfritt', 'Gluten'] as const;

/** Splits saved preferences into the ticked options and the text for "Övrigt". */
export function splitFoodPreferences(preferences: string[]) {
	const options = preferences.filter((item) => (foodOptions as readonly string[]).includes(item));
	const other = preferences.filter((item) => !options.includes(item)).join(', ');
	return { options, other };
}

/**
 * The other way round, from the ticked options and the "Övrigt" text. Commas and line breaks
 * separate the extra preferences.
 */
export function joinFoodPreferences(options: string[], other: string) {
	const extra = other
		.split(/[,\n]/)
		.map((item) => item.trim())
		.filter(Boolean);
	return [
		...new Set([
			...options.filter((item) => (foodOptions as readonly string[]).includes(item)),
			...extra
		])
	];
}
