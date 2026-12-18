<script lang="ts">
	import * as Card from '#lib/components/ui/card/index.ts';
	import { cn } from '#lib/utils.ts';
	import type { ComponentProps } from 'svelte';

	/** A card for a whole section of a page, roomier than the default card. */
	let { class: className, ...restProps }: ComponentProps<typeof Card.Root> = $props();
</script>

<Card.Root
	class={cn(
		'block overflow-visible rounded-[8px] border border-(--ui-border) bg-(--surface) p-7 text-[1rem] leading-[normal] text-(--ink) ring-0 max-[640px]:p-[22px]',
		className
	)}
	{...restProps}
/>
