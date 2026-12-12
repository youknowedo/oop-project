<script lang="ts">
	import { onMount } from 'svelte';

	const endpoint = '/api/me/notification-preferences';
	let newTickets = $state(false);
	let loaded = $state(false);
	let saving = $state(false);
	let message = $state('');

	onMount(() => {
		void loadPreference();
	});

	async function loadPreference() {
		try {
			const response = await fetch(endpoint);
			if (response.status === 401) {
				message = 'Logga in för att ändra dina aviseringar.';
				return;
			}
			if (!response.ok) throw new Error('Could not load preference');

			const preference = await response.json();
			newTickets = preference.newTickets;
			loaded = true;
		} catch {
			message = 'Kunde inte läsa inställningen.';
		}
	}

	async function savePreference() {
		saving = true;
		message = '';
		try {
			const response = await fetch(endpoint, {
				method: 'PUT',
				headers: { 'Content-Type': 'application/json' },
				body: JSON.stringify({ newTickets })
			});
			if (!response.ok) throw new Error('Could not save preference');

			message = 'Inställningen sparades.';
		} catch {
			message = 'Kunde inte spara inställningen.';
		} finally {
			saving = false;
		}
	}
</script>

<h1>Aviseringar</h1>

{#if loaded}
	<label>
		<input type="checkbox" bind:checked={newTickets} disabled={saving} />
		Meddela mig när anmälan öppnar
	</label>

	<button type="button" onclick={savePreference} disabled={saving}>Spara</button>
{/if}

<p role="status">{message}</p>
