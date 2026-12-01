import { error, redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { findHostEvent, updateHostEvent } from '#lib/server/events.ts';
import { eventFormValues, validateEventForm } from '#lib/server/event-form.ts';
import { canEditEvent } from '#lib/features/events/types.ts';
import type { Actions, PageServerLoad } from './$types';

function ownedEvent(slug: string, owner: string | undefined) {
	const event = owner && findHostEvent(slug, owner);
	if (!event || !owner) error(404, 'Eventet kunde inte hittas bland dina event.');
	if (!canEditEvent(event)) error(409, 'Eventets tillstånd tillåter inte redigering.');
	return { event, owner };
}

export const load = (({ params, cookies }) => {
	const { event } = ownedEvent(params.slug, cookies.get('prototype_host'));
	return { values: eventFormValues(event) };
}) satisfies PageServerLoad;

export const actions = {
	default: async ({ params, cookies, request }) => {
		const data = await request.formData();
		const { event, owner } = ownedEvent(params.slug, cookies.get('prototype_host'));
		const result = validateEventForm(data, event);
		if (!('details' in result)) return result;
		if (!updateHostEvent({ ...event, ...result.details }, owner))
			error(409, 'Eventet har ändrats. Öppna Mina event igen.');
		redirect(303, `${resolve('/host')}#event-${event.slug}`);
	}
} satisfies Actions;
