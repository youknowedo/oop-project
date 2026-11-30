// These three Node imports support the local SQLite database. Once all event operations
// use the backend API, remove them along with database and eventDatabase().
import { mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { demoEvents } from './data/events.ts';
import { canEditEvent, type StudentEvent } from '#lib/features/events/types.ts';

// This module runs on the SvelteKit server. The prototype uses SQLite and demo events.
// After migration, this module will call the Spring Boot API with fetch(), and Spring Boot
// will read from and write to PostgreSQL. To keep existing prototype events, migrate them
// separately from .data/events.sqlite. The endpoint paths below are examples until the
// backend API is defined.
let database: DatabaseSync | undefined;

function eventDatabase() {
	if (!database) {
		mkdirSync('.data', { recursive: true });
		const db = new DatabaseSync(join('.data', 'events.sqlite'));
		db.exec('BEGIN IMMEDIATE');
		try {
			db.exec(
				'CREATE TABLE IF NOT EXISTS events (slug TEXT PRIMARY KEY, payload TEXT NOT NULL, owner TEXT)'
			);
			// Events published before host ownership was introduced remain visible to guests.
			if (
				!db
					.prepare('PRAGMA table_info(events)')
					.all()
					.some((column) => column.name === 'owner')
			) {
				db.exec('ALTER TABLE events ADD COLUMN owner TEXT');
			}
			db.exec('COMMIT');
		} catch (error) {
			db.close();
			throw error;
		}
		database = db;
	}
	return database;
}

// Replace local UUID generation and INSERT with POST /api/events. Send the event details
// as JSON and return the saved event, including the id and slug from the response.
// Make this function async and use await publishEvent(...) in the form action.
export function publishEvent(
	details: Omit<StudentEvent, 'id' | 'slug' | 'status'>,
	owner: string
): StudentEvent {
	const id = crypto.randomUUID();
	const event: StudentEvent = { ...details, id, slug: id, status: 'PUBLISHED' };
	eventDatabase()
		.prepare('INSERT INTO events (slug, payload, owner) VALUES (?, ?, ?)')
		.run(id, JSON.stringify(event), owner);
	return event;
}

// Parse the event stored in a SQLite row and mark registration as closed once the deadline
// passes. Remove this helper once the API returns the current registration status.
function readPublishedEvent(payload: string): StudentEvent {
	const event: StudentEvent = JSON.parse(payload);
	// Older rows were created exclusively by the publish action.
	event.status ??= 'PUBLISHED';
	if (event.status === 'PUBLISHED' && Date.parse(event.endsAt) <= Date.now())
		event.status = 'FINISHED';
	if (event.status !== 'PUBLISHED' || Date.parse(event.registrationDeadline) <= Date.now())
		event.registrationStatus = 'closed';
	return event;
}

// The guest view gets its event card data here. Replace the SELECT query
// and the merge with demoEvents with a GET /api/events request. Check response.ok,
// await response.json(), and map the result to StudentEvent[]. Keep the startsAt sort
// if the API returns an unsorted list.
export async function listEvents(): Promise<StudentEvent[]> {
	const rows = eventDatabase().prepare('SELECT payload FROM events').all();
	const published = rows.map((row) => readPublishedEvent(String(row.payload)));
	return [...demoEvents, ...published.filter((event) => event.status !== 'DRAFT')].sort(
		(a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt)
	);
}

// The detail and registration pages use the slug from the event card link to look up an event.
// Replace the demoEvents lookup and SELECT query with GET /api/events/{slug} and map the
// response to StudentEvent. Remove the demoEvents import once both lookups use the API.
// Return undefined on a 404 so the page can show its own 404 response. Propagate other API errors.
export async function findEvent(slug: string): Promise<StudentEvent | undefined> {
	const example = demoEvents.find((event) => event.slug === slug);
	if (example) return example;
	const row = eventDatabase().prepare('SELECT payload FROM events WHERE slug = ?').get(slug);
	const event = row && readPublishedEvent(String(row.payload));
	return event?.status === 'DRAFT' ? undefined : event;
}

// With an authenticated API, scope the host list, detail lookup and update to the signed-in host.
export function listHostEvents(owner: string): StudentEvent[] {
	const rows = eventDatabase().prepare('SELECT payload FROM events WHERE owner = ?').all(owner);
	return rows
		.map((row) => readPublishedEvent(String(row.payload)))
		.sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt));
}

export function findHostEvent(slug: string, owner: string): StudentEvent | undefined {
	const row = eventDatabase()
		.prepare('SELECT payload FROM events WHERE slug = ? AND owner = ?')
		.get(slug, owner);
	return row ? readPublishedEvent(String(row.payload)) : undefined;
}

export function updateHostEvent(event: StudentEvent, owner: string): boolean {
	const db = eventDatabase();
	const row = db
		.prepare('SELECT payload FROM events WHERE slug = ? AND owner = ?')
		.get(event.slug, owner);
	if (!row) return false;
	const stored = String(row.payload);
	const current = readPublishedEvent(stored);
	if (!canEditEvent(current)) return false;
	const result = db
		.prepare('UPDATE events SET payload = ? WHERE slug = ? AND owner = ? AND payload = ?')
		.run(JSON.stringify({ ...event, status: current.status }), event.slug, owner, stored);
	return result.changes === 1;
}
