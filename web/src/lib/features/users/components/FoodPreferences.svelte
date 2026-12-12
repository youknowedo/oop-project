<script lang="ts">
	import { Checkbox } from '#lib/components/ui/checkbox/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import { foodOptions, splitFoodPreferences } from '../food.ts';

	let { preferences }: { preferences: string[] } = $props();
	// Only the starting values. After that the form is the one that knows what is ticked.
	// svelte-ignore state_referenced_locally
	const { options, other } = splitFoodPreferences(preferences);
</script>

<fieldset class="grid gap-3">
	<legend class="mb-1 text-sm font-medium">Matpreferenser (valfritt)</legend>
	<div class="grid gap-2.5 sm:grid-cols-2">
		{#each foodOptions as option (option)}
			<Label class="flex items-center gap-2.5 font-normal">
				<Checkbox name="foodOption" value={option} checked={options.includes(option)} />
				{option}
			</Label>
		{/each}
	</div>
	<div class="grid gap-2">
		<Label for="foodOther" class="font-normal">Övrigt</Label>
		<Input
			id="foodOther"
			name="foodOther"
			class="bg-card"
			maxlength={200}
			placeholder="Till exempel nötallergi (flera med komma emellan)"
			value={other}
		/>
	</div>
	<p class="text-xs text-(--ui-muted)">Sparas till nästa gång.</p>
</fieldset>
