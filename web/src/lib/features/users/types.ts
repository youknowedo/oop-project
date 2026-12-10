export interface User {
	id: string;
	name: string;
	nick: string;
	role: 'STUDENT' | 'ORGANIZER';
	foodPreferences: string[];
}
