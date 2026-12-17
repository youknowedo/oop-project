import { joinFoodPreferences } from '#lib/features/users/food.ts';

/**
 * The preferences from a form that has the food preferences field: the ticked options and "Övrigt".
 * Saving them is the consent, so any preference means consent. With none, nothing is saved and
 * the API removes what was saved before.
 */
export function foodPreferencesFrom(data: FormData) {
	const options = data.getAll('foodOption').map(String);
	const foodPreferences = joinFoodPreferences(options, String(data.get('foodOther') ?? ''));
	return { foodPreferences, foodConsent: foodPreferences.length > 0 };
}
