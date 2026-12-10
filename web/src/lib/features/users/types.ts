export interface User {
	id: string;
	name: string;
	role: 'STUDENT' | 'ORGANIZER';
	foodPreferences: string[];
}

// A group the user is in according to Gamma.
export interface Group {
	name: string;
	superGroup: string;
	post: string;
}
