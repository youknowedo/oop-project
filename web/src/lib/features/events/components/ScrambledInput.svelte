<!--
@component
Stops the form from being sent without an answer when the question is required.
-->

<script lang="ts">
	import { onMount } from 'svelte';
	import * as Select from '#lib/components/ui/select/index.ts';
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

	/**
	 * Every dropdown has its own order. They are made in the browser, so the server and the
	 * browser do not render different orders.
	 */
	let slots = $state<{ key: number; options: string[]; value: string }[]>([]);
	let nextKey = 0;
	const answer = $derived(slots.map((slot) => slot.value).join(''));

	function add() {
		slots.push({ key: nextKey++, options: shuffled(), value: '' });
	}

	onMount(add);

	const show = (character: string) => (character === ' ' ? '␣' : character);
</script>

<input type="hidden" {name} value={answer} />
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
		<Select.Root type="single" bind:value={slot.value}>
			<Select.Trigger class="w-16 justify-center" aria-label={`${label}, bokstav ${index + 1}`}>
				{slot.value ? show(slot.value) : '?'}
			</Select.Trigger>
			<Select.Content class="max-h-72">
				{#each slot.options as character (character)}
					<Select.Item value={character} label={show(character)} />
				{/each}
			</Select.Content>
		</Select.Root>
	{/each}
	<Button
		type="button"
		variant="outline"
		disabled={slots.length >= maxScrambledAnswerLength}
		aria-label="Lägg till bokstav"
		onclick={add}>+</Button
	>
	<Button type="button" variant="outline" disabled={slots.length <= 1} onclick={() => slots.pop()}
		>Ta bort</Button
	>
</div>
<span class="text-xs text-(--ui-muted)">
	Välj en bokstav i taget. Rullgardinerna är blandade, så sök noga.
</span>
