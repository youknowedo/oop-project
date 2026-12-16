<script lang="ts">
	import { cn } from '#lib/utils.ts';
	import type { HTMLAttributes } from 'svelte/elements';

	let { class: className, children, ...restProps }: HTMLAttributes<HTMLHeadingElement> = $props();
</script>

<h1
	class={cn('text-[clamp(32px,5vw,48px)] leading-[1.12] tracking-[-0.045em]', className)}
	{...restProps}
>
	{@render children?.()}
</h1>
