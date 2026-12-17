<script lang="ts">
	import { cn } from '#lib/utils.ts';
	import type { HTMLAttributes } from 'svelte/elements';

	let { class: className, children, ...restProps }: HTMLAttributes<HTMLParagraphElement> = $props();
</script>

<p class={cn('mt-4 max-w-[600px] text-[17px] text-(--ui-muted)', className)} {...restProps}>
	{@render children?.()}
</p>
