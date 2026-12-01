export interface User {
	id: string;
	name: string;
	role: 'STUDENT' | 'ORGANIZER';
	foodPreferences: string[];
}
