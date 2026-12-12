<script lang="ts">
	import { onMount } from 'svelte';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { maxScrambledAnswerLength } from '../types.ts';

	let {
		name,
		required = false,
		label
	}: { name: string; required?: boolean; label: string } = $props();

	const characters = [
		...'abcdefghijklmnopqrstuvwxyzåäö',
		...'ABCDEFGHIJKLMNOPQRSTUVWXYZÅÄÖ',
		...'0123456789',
		' ',
		...'.,!?-_:;@#&()'
	];

	function shuffled(): string[] {
		const copy = [...characters];
		for (let i = copy.length - 1; i > 0; i--) {
			const j = Math.floor(Math.random() * (i + 1));
			[copy[i], copy[j]] = [copy[j], copy[i]];
		}
		return copy;
	}

	// Every dropdown has its own order. They are made in the browser, so the server and the
	// browser do not render different orders.
	let slots = $state<{ key: number; options: string[]; value: string }[]>([]);
	let nextKey = 0;
	const answer = $derived(slots.map((slot) => slot.value).join(''));

	function add() {
		slots.push({ key: nextKey++, options: shuffled(), value: '' });
	}

	onMount(add);

	const show = (character: string) => (character === ' ' ? '␣ (mellanslag)' : character);
</script>

<input type="hidden" {name} value={answer} />
<!-- Stops the form from being sent without an answer when the question is required. -->
<input
	class="sr-only"
	tabindex="-1"
	aria-hidden="true"
	value={answer}
	{required}
	oninput={() => {}}
/>
<div class="flex flex-wrap items-center gap-2">
	{#each slots as slot, index (slot.key)}
		<select
			class="h-10 w-16 rounded-md border bg-background px-2 text-center"
			aria-label={`${label}, bokstav ${index + 1}`}
			bind:value={slot.value}
		>
			<option value="">?</option>
			{#each slot.options as character (character)}
				<option value={character}>{show(character)}</option>
			{/each}
		</select>
	{/each}
	<Button
		type="button"
		variant="outline"
		size="sm"
		disabled={slots.length >= maxScrambledAnswerLength}
		onclick={add}>+ Bokstav</Button
	>
	<Button
		type="button"
		variant="outline"
		size="sm"
		disabled={slots.length <= 1}
		onclick={() => slots.pop()}>Ta bort</Button
	>
</div>
<span class="text-xs text-(--ui-muted)">
	Välj en bokstav i taget. Rullgardinerna är blandade, så sök noga.
</span>
