<script lang="ts">
	import Icon from '#lib/components/ui/Icon.svelte';
	import { formatDate, formatTime, formatPriceRange } from '../format';
	import type { StudentEvent } from '../types';
	let { event }: { event: StudentEvent } = $props();
	let facts = $derived([
		['calendar', 'Datum', formatDate(event.startsAt)],
		['clock', 'Tid', `${formatTime(event.startsAt)}–${formatTime(event.endsAt)}`],
		['pin', 'Plats', event.location],
		['ticket', 'Pris', formatPriceRange(event.price, event.ticketOptions)]
	] as const);
</script>

<dl class="m-0 divide-y divide-border text-sm">
	{#each facts as [icon, term, value] (term)}
		<div class="grid grid-cols-[88px_1fr] gap-4 py-4">
			<dt class="flex items-center gap-2.5 text-(--ui-muted)">
				<Icon name={icon} size={18} />{term}
			</dt>
			<dd class="m-0 text-right font-medium">{value}</dd>
		</div>
	{/each}
</dl>
