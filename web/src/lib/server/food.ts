import { joinFoodPreferences } from '#lib/features/users/food.ts';

// The preferences from a form that has the food preferences field: the ticked options and "Övrigt".
// Without the consent box ticked nothing is saved, and the API removes what was saved before.
export function foodPreferencesFrom(data: FormData) {
	const foodConsent = data.get('foodConsent') !== null;
	const options = data.getAll('foodOption').map(String);
	const foodPreferences = foodConsent
		? joinFoodPreferences(options, String(data.get('foodOther') ?? ''))
		: [];
	return { foodPreferences, foodConsent };
}
