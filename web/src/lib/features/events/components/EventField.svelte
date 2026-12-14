<script lang="ts">
	import type { Snippet } from 'svelte';
	import { Label } from '#lib/components/ui/label/index.ts';

	interface FieldAttributes {
		id: string;
		required: boolean;
		'data-missing': string;
		'aria-invalid': boolean;
		'aria-describedby': string | undefined;
	}

	let {
		id,
		label,
		missing,
		errors,
		required = true,
		class: className = '',
		children
	}: {
		id: string;
		label: string;
		missing: string;
		errors: Record<string, string>;
		required?: boolean;
		class?: string;
		children: Snippet<[FieldAttributes]>;
	} = $props();

	let error = $derived(errors[id]);
</script>

<div class={['grid min-w-0 content-start gap-2', className]}>
	<Label for={id}>
		{label}
		{#if required}<span class="text-destructive" aria-hidden="true">*</span>{/if}
	</Label>
	{@render children({
		id,
		required,
		'data-missing': missing,
		'aria-invalid': !!error,
		'aria-describedby': error ? `${id}-error` : undefined
	})}
	{#if error}
		<p id={`${id}-error`} class="text-sm text-(--danger)">{error}</p>
	{/if}
</div>
