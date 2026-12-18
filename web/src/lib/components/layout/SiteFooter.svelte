<script lang="ts">
	import { resolve } from '$app/paths';
	import Container from '#lib/components/layout/Container.svelte';

	const link =
		'inline-flex items-center justify-end gap-[5px] text-(--ink) no-underline hover:underline max-[560px]:justify-start';
	import ArrowUpRight from '@lucide/svelte/icons/arrow-up-right';
</script>

<footer class="mt-auto border-t border-(--ui-border)">
	<Container class="flex justify-between gap-6 py-8 text-[13px] max-[560px]:flex-col">
		<div>
			<strong class="text-[19px] tracking-[-0.7px]">commit.</strong>
			<p class="mt-[7px] text-(--ui-muted)">Lite mer liv mellan föreläsningarna.</p>
		</div>
		<div class="grid gap-2 text-right text-(--ui-muted) max-[560px]:text-left">
			<span>En prototyp för IT på Chalmers</span><a class={link} href={resolve('/privacy')}
				>Personuppgifter</a
			><a class={link} href="https://chalmers.it/"
				>Till sektionens hemsida <ArrowUpRight size={16} /></a
			>
		</div>
	</Container>
</footer>
