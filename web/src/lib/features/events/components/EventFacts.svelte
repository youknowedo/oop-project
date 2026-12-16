<script lang="ts">
	import Calendar from '@lucide/svelte/icons/calendar';
	import Clock from '@lucide/svelte/icons/clock';
	import MapPin from '@lucide/svelte/icons/map-pin';
	import Ticket from '@lucide/svelte/icons/ticket';
	import { formatDate, formatTime, formatPriceRange } from '../format';
	import type { StudentEvent } from '../types';
	let { event }: { event: StudentEvent } = $props();
	let facts = $derived([
		[Calendar, 'Datum', formatDate(event.startsAt)],
		[Clock, 'Tid', `${formatTime(event.startsAt)}–${formatTime(event.endsAt)}`],
		[MapPin, 'Plats', event.location],
		[Ticket, 'Pris', formatPriceRange(event.price, event.ticketOptions)]
	] as const);
</script>

<dl class="m-0 divide-y divide-border text-sm">
	{#each facts as [FactIcon, term, value] (term)}
		<div class="grid grid-cols-[88px_1fr] gap-4 py-4">
			<dt class="flex items-center gap-2.5 text-(--ui-muted)">
				<FactIcon size={18} />{term}
			</dt>
			<dd class="m-0 text-right font-medium">{value}</dd>
		</div>
	{/each}
</dl>
