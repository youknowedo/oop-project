import { joinFoodPreferences } from '#lib/features/users/food.ts';

// The preferences from a form that has the food preferences field: the ticked options and "Övrigt".
export function foodPreferencesFrom(data: FormData) {
	const options = data.getAll('foodOption').map(String);
	return joinFoodPreferences(options, String(data.get('foodOther') ?? ''));
}
