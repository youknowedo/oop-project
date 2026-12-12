export interface User {
	id: string;
	name: string;
	nick: string;
	role: 'STUDENT' | 'ORGANIZER' | 'ADMIN';
	foodPreferences: string[];
	/** Missing for users without a picture, such as the dev users. */
	pictureUrl?: string | null;
}

// A group the user is in according to Gamma.
export interface Group {
	name: string;
	superGroup: string;
	post: string;
}
