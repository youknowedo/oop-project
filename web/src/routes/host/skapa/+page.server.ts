import { redirect } from '@sveltejs/kit';
import { resolve } from '$app/paths';
import { publishEvent } from '#lib/server/events.ts';
import { validateEventForm } from '#lib/server/event-form.ts';
import type { Actions } from './$types';

export const actions = {
	default: async ({ request, cookies, url }) => {
		const result = validateEventForm(await request.formData());
		if (!('details' in result)) return result;
		let owner = cookies.get('prototype_host');
		if (!owner) {
			owner = crypto.randomUUID();
			cookies.set('prototype_host', owner, {
				path: '/',
				httpOnly: true,
				sameSite: 'lax',
				secure: url.protocol === 'https:',
				maxAge: 60 * 60 * 24 * 365
			});
		}
		const event = publishEvent(result.details, owner);
		redirect(303, `${resolve('/host')}#event-${event.slug}`);
	}
} satisfies Actions;
