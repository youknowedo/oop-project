<script lang="ts">
	import ArrowDown from '@lucide/svelte/icons/arrow-down';
	import ArrowUp from '@lucide/svelte/icons/arrow-up';
	import Plus from '@lucide/svelte/icons/plus';
	import Trash2 from '@lucide/svelte/icons/trash-2';
	import { Button } from '#lib/components/ui/button/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import * as NativeSelect from '#lib/components/ui/native-select/index.ts';
	import { Textarea } from '#lib/components/ui/textarea/index.ts';
	import EventField from './EventField.svelte';
	import {
		maxOptionLength,
		maxPromptLength,
		maxQuestions,
		questionTypeLabels,
		type QuestionType,
		type SignUpQuestion
	} from '../types.ts';

	let {
		errors,
		initial,
		locked = false
	}: {
		errors: Record<string, string>;
		initial: SignUpQuestion[];
		/** The questions cannot change once someone has signed up. */
		locked?: boolean;
	} = $props();

	/** One alternative per line while editing. */
	interface Draft {
		key: number;
		prompt: string;
		type: QuestionType;
		required: boolean;
		optionsText: string;
	}
	let nextKey = 0;
	const draftOf = (question?: SignUpQuestion): Draft => ({
		key: nextKey++,
		prompt: question?.prompt ?? '',
		type: question?.type ?? 'TEXT',
		required: question?.required ?? false,
		optionsText: question?.options.join('\n') ?? ''
	});
	// svelte-ignore state_referenced_locally
	let drafts = $state(initial.map(draftOf));

	const types = Object.keys(questionTypeLabels) as QuestionType[];
	const hasOptions = (type: QuestionType) => type === 'SINGLE_CHOICE' || type === 'MULTIPLE_CHOICE';

	/** What the form sends. The server checks it again. */
	let json = $derived(
		JSON.stringify(
			drafts.map(({ prompt, type, required, optionsText }) => ({
				prompt,
				type,
				required,
				options: hasOptions(type)
					? optionsText
							.split('\n')
							.map((line) => line.trim())
							.filter(Boolean)
					: []
			}))
		)
	);

	function move(index: number, by: -1 | 1) {
		const target = index + by;
		if (target < 0 || target >= drafts.length) return;
		[drafts[index], drafts[target]] = [drafts[target], drafts[index]];
	}
</script>

<fieldset class="grid gap-4 sm:col-span-2">
	<legend class="mb-1 text-base font-medium">Egna frågor vid anmälan</legend>
	<p class="text-xs text-(--ui-muted)">
		{#if locked}
			Frågorna kan inte ändras efter att någon har anmält sig.
		{:else}
			Den som anmäler sig svarar på frågorna. Frågorna kan inte ändras efter att någon har anmält
			sig.
		{/if}
	</p>
	<input type="hidden" name="questions" value={json} />
	{#each drafts as draft, index (draft.key)}
		<div class="grid gap-3 rounded-lg border p-3.5">
			<EventField
				id={`question-${draft.key}`}
				label={`Fråga ${index + 1}`}
				missing="Skriv frågan som deltagarna ska svara på."
				{errors}
				required={!locked}
			>
				{#snippet children(field)}
					<Input
						{...field}
						class="h-11"
						maxlength={maxPromptLength}
						bind:value={draft.prompt}
						disabled={locked}
					/>
				{/snippet}
			</EventField>
			<div class="grid gap-3 sm:grid-cols-2">
				<EventField
					id={`type-${draft.key}`}
					label="Typ av svar"
					missing="Välj hur deltagarna ska svara."
					{errors}
					required={!locked}
				>
					{#snippet children(field)}
						<NativeSelect.Root
							{...field}
							class="w-full [&>select]:h-11"
							bind:value={draft.type}
							disabled={locked}
						>
							{#each types as type (type)}<NativeSelect.Option value={type}
									>{questionTypeLabels[type]}</NativeSelect.Option
								>{/each}
						</NativeSelect.Root>
					{/snippet}
				</EventField>
				<Label class="self-end pb-3"
					><input
						type="checkbox"
						class="size-4 accent-primary"
						bind:checked={draft.required}
						disabled={locked}
					/>Måste besvaras</Label
				>
			</div>
			{#if hasOptions(draft.type)}
				<EventField
					id={`options-${draft.key}`}
					label="Alternativ (ett per rad, minst två)"
					missing="Skriv minst två olika svarsalternativ, ett per rad."
					{errors}
					required={!locked}
				>
					{#snippet children(field)}
						<Textarea {...field} rows={3} bind:value={draft.optionsText} disabled={locked} />
						<span class="text-xs text-(--ui-muted)"
							>Varje alternativ får vara högst {maxOptionLength} tecken.</span
						>
					{/snippet}
				</EventField>
			{/if}
			{#if !locked}
				<div class="flex gap-2">
					<Button
						type="button"
						variant="outline"
						size="sm"
						aria-label="Flytta upp frågan"
						disabled={index === 0}
						onclick={() => move(index, -1)}><ArrowUp size={16} /></Button
					>
					<Button
						type="button"
						variant="outline"
						size="sm"
						aria-label="Flytta ner frågan"
						disabled={index === drafts.length - 1}
						onclick={() => move(index, 1)}><ArrowDown size={16} /></Button
					>
					<Button type="button" variant="outline" size="sm" onclick={() => drafts.splice(index, 1)}
						><Trash2 size={16} />Ta bort</Button
					>
				</div>
			{/if}
		</div>
	{/each}
	{#if !locked}
		<Button
			type="button"
			variant="outline"
			class="justify-self-start"
			disabled={drafts.length >= maxQuestions}
			onclick={() => drafts.push(draftOf())}><Plus size={16} />Lägg till fråga</Button
		>
	{/if}
</fieldset>
