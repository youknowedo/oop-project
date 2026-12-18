import type { Attachment } from 'svelte/attachments';

/**
 * Cards in a row are equally tall, but a card without a countdown banner must not grow into the
 * banner's height. CSS cannot tell which cards share a row, so that is measured here: a card
 * without a banner gets a top margin as tall as the banner next to it, and its image lines up
 * with the neighbour's.
 *
 * Put it on the grid with {@attach alignBanners()}. It looks for the banner (class "countdown")
 * in each child of the grid. By default the child itself is moved down. If the child holds more
 * than the card, say a label above it, pass a selector for the part that should move.
 *
 * Runs again when the window is resized, and when cards or banners come and go.
 *
 * The action menu sits below the card's own banner, on the card itself.
 *
 * Read every position before changing any, since a margin moves the rows below.
 */
export function alignBanners(moveSelector?: string): Attachment<HTMLElement> {
	return (grid) => {
		function align() {
			const items = [...grid.children] as HTMLElement[];
			const moved = (item: HTMLElement) =>
				(moveSelector && item.querySelector<HTMLElement>(moveSelector)) || item;
			for (const item of items) moved(item).style.marginTop = '';

			const bannerHeights = new Map<number, number>();
			for (const item of items) {
				const banner = item.querySelector<HTMLElement>('.countdown');
				if (banner) bannerHeights.set(item.offsetTop, banner.offsetHeight);
			}

			const margins = items.map((item) =>
				item.querySelector('.countdown') ? 0 : (bannerHeights.get(item.offsetTop) ?? 0)
			);
			items.forEach((item, i) => {
				if (margins[i]) moved(item).style.marginTop = `${margins[i]}px`;
				const banner = item.querySelector<HTMLElement>('.countdown');
				item.style.setProperty('--banner', `${banner?.offsetHeight ?? 0}px`);
			});
		}

		const resizes = new ResizeObserver(align);
		resizes.observe(grid);
		const changes = new MutationObserver(align);
		changes.observe(grid, { childList: true, subtree: true });

		return () => {
			resizes.disconnect();
			changes.disconnect();
		};
	};
}
