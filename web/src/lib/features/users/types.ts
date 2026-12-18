export interface User {
	id: string;
	name: string;
	nick: string;
	role: 'STUDENT' | 'ORGANIZER' | 'ADMIN';
	/** Organizers, admins and everyone who is in a group in Gamma. */
	canOrganize: boolean;
	/** The names of the user's groups in Gamma, which they can organize events as. */
	groups: string[];
	foodPreferences: string[];
	/** Missing for users without a picture, such as the dev users. */
	pictureUrl?: string | null;
	/** False until the user has accepted how their data is handled. */
	noticeAccepted: boolean;
	/** Whether the user agreed to their food preferences being saved. */
	foodConsent: boolean;
	/** Whether other users see the nick in the participant lists of events the user attends. */
	showInParticipantLists: boolean;
}

/** Everything stored about the user, from GET /api/me/data. */
export interface MyData {
	id: string;
	name: string;
	nick: string;
	email: string | null;
	cid: string | null;
	pictureUrl: string | null;
	role: User['role'];
	groups: string[];
	foodPreferences: string[];
	consentedAt: string | null;
	acceptedNoticeVersion: number | null;
	currentNoticeVersion: number;
	foodConsent: boolean;
	showInParticipantLists: boolean;
	registrations: {
		eventId: string;
		eventName: string;
		status: 'ATTENDING' | 'QUEUED';
		checkedInAt: string | null;
	}[];
	organizedEvents: { eventId: string; eventName: string; creator: boolean }[];
}

/** A group the user is in according to Gamma. */
export interface Group {
	name: string;
	superGroup: string;
	post: string;
}
