<script lang="ts">
	import { cn } from '#lib/utils.ts';
	import type { HTMLAttributes } from 'svelte/elements';

	/** The centered column that the pages, the header and the footer share. */
	let {
		as = 'div',
		narrow = false,
		page = false,
		class: className,
		children,
		...restProps
	}: HTMLAttributes<HTMLElement> & {
		as?: 'div' | 'section';
		/** A narrow single column, for forms and text pages. */
		narrow?: boolean;
		/** The space above and below the content of a page. */
		page?: boolean;
	} = $props();
</script>

<svelte:element
	this={as}
	class={cn(
		'mx-auto max-[640px]:w-[calc(100%-40px)]',
		narrow ? 'w-[min(640px,calc(100%-64px))]' : 'w-[min(1120px,calc(100%-64px))]',
		page && 'pt-10 pb-20 max-[640px]:pt-7 max-[640px]:pb-14',
		className
	)}
	{...restProps}
>
	{@render children?.()}
</svelte:element>
