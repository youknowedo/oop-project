<script lang="ts">
	import { Checkbox } from '#lib/components/ui/checkbox/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import { foodOptions, splitFoodPreferences } from '../food.ts';

	let { preferences }: { preferences: string[] } = $props();
	// Only the starting values. After that the form is the one that knows what is ticked.
	// svelte-ignore state_referenced_locally
	const split = splitFoodPreferences(preferences);
	const options = split.options;
	let other = $state(split.other);
</script>

<fieldset class="grid gap-3">
	<legend class="mb-1 text-sm font-medium">
		Matpreferenser <span class="ml-1 font-normal text-(--ui-muted)">(valfritt)</span>
	</legend>
	<div class="grid">
		{#each foodOptions as option (option)}
			<Label class="flex h-8 items-center gap-2.5 font-normal">
				<Checkbox name="foodOption" value={option} checked={options.includes(option)} />
				{option}
			</Label>
		{/each}
		<!-- Every row is the same height, so the spacing is even. Övrigt is ticked by having something written next to it, so its box cannot be clicked. -->
		<div class="flex h-8 items-center gap-2.5">
			<Checkbox
				disabled
				checked={other.trim() !== ''}
				class="disabled:opacity-100"
				aria-labelledby="foodOtherLabel"
			/>
			<Label id="foodOtherLabel" for="foodOther" class="font-normal peer-disabled:opacity-100"
				>Övrigt</Label
			>
			<Input
				id="foodOther"
				name="foodOther"
				class="h-8 min-w-0 flex-1 bg-card text-sm"
				maxlength={200}
				placeholder="Till exempel nötallergi (flera med komma emellan)"
				bind:value={other}
			/>
		</div>
	</div>
	<p class="text-xs text-(--ui-muted)">Sparas till nästa gång.</p>
</fieldset>
