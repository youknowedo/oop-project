<script lang="ts">
	import { Checkbox } from '#lib/components/ui/checkbox/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import * as RadioGroup from '#lib/components/ui/radio-group/index.ts';
	import { Textarea } from '#lib/components/ui/textarea/index.ts';
	import { maxTextAnswerLength, scaleValues, type SignUpQuestion } from '../types.ts';

	import ScrambledInput from './ScrambledInput.svelte';

	let { questions }: { questions: SignUpQuestion[] } = $props();
</script>

{#each questions as question (question.id)}
	{@const name = `question-${question.id}`}
	<fieldset class="grid gap-2">
		<legend class="mb-1 text-sm font-medium">
			{question.prompt}{#if !question.required}<span class="ml-1 font-normal text-(--ui-muted)"
					>(valfritt)</span
				>{/if}
		</legend>
		{#if question.type === 'TEXT'}
			<Textarea
				{name}
				rows={2}
				maxlength={maxTextAnswerLength}
				required={question.required}
				aria-label={question.prompt}
			/>
		{:else if question.type === 'SCRAMBLED'}
			<ScrambledInput {name} required={question.required} label={question.prompt} />
		{:else if question.type === 'SCALE'}
			<div class="flex flex-wrap gap-2">
				{#each scaleValues as value (value)}
					<Label
						class="flex h-10 min-w-10 items-center justify-center gap-1.5 rounded-md border px-3 font-normal has-checked:border-primary has-checked:bg-primary/10"
						><input
							type="radio"
							{name}
							{value}
							required={question.required}
							class="size-4 accent-primary"
						/>{value}</Label
					>
				{/each}
			</div>
			<span class="text-xs text-(--ui-muted)">1 är lägst och 5 är högst.</span>
		{:else if question.type === 'SINGLE_CHOICE'}
			<RadioGroup.Root {name} required={question.required} class="gap-0">
				{#each question.options as option (option)}
					<Label class="flex h-8 items-center gap-2.5 font-normal"
						><RadioGroup.Item value={option} />{option}</Label
					>
				{/each}
			</RadioGroup.Root>
		{:else}
			{#each question.options as option (option)}
				<Label class="flex h-8 items-center gap-2.5 font-normal"
					><Checkbox {name} value={option} />{option}</Label
				>
			{/each}
		{/if}
	</fieldset>
{/each}
