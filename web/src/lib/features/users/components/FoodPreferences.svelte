<!--
@component
Every row is the same height, so the spacing is even. Övrigt is ticked by having something written next to it, so its box cannot be clicked.
-->

<script lang="ts">
	import { Checkbox } from '#lib/components/ui/checkbox/index.ts';
	import { Input } from '#lib/components/ui/input/index.ts';
	import { Label } from '#lib/components/ui/label/index.ts';
	import { foodOptions, splitFoodPreferences } from '../food.ts';

	let { preferences }: { preferences: string[] } = $props();
	/** Only the starting values. After that the form is the one that knows what is ticked. */
	// svelte-ignore state_referenced_locally
	const split = splitFoodPreferences(preferences);
	const options = split.options;
	let other = $state(split.other);
</script>

<fieldset class="grid gap-3">
	<legend class="mb-1 text-sm font-medium">
		Matpreferenser<span class="ml-1 font-normal text-(--ui-muted)">(valfritt)</span>
	</legend>
	<div class="grid">
		{#each foodOptions as option (option)}
			<Label class="flex h-8 items-center gap-2.5 font-normal">
				<Checkbox name="foodOption" value={option} checked={options.includes(option)} />
				{option}
			</Label>
		{/each}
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
	<p class="text-xs text-(--ui-muted)">
		Genom att spara matpreferenser samtycker du till att de sparas på din profil och visas för
		arrangörerna av event du anmäler dig till, även event du redan är anmäld till. De kan avslöja
		hälsa eller religion. Du kan ta tillbaka samtycket när som helst genom att ta bort alla val och
		spara på din profil, då raderas de och syns inte längre för arrangörerna.
	</p>
</fieldset>
