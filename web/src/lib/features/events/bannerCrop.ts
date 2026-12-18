import { bannerHeight, bannerWidth } from './types.ts';

export interface CropSettings {
	angle: number;
	zoom: number;
	center: { x: number; y: number };
}

/**
 * The frame stays horizontal. Only manual zoom changes how much of the image it spans.
 * Dragging stops at the rotated photo's bounding box, leaving uncovered corners visible.
 */
export function cropGeometry(image: ImageBitmap, angle: number, zoom: number) {
	const radians = (angle * Math.PI) / 180;
	const cos = Math.abs(Math.cos(radians));
	const sin = Math.abs(Math.sin(radians));
	const scale = Math.min(image.width / bannerWidth, image.height / bannerHeight) / zoom;
	const cropWidth = bannerWidth * scale;
	const cropHeight = bannerHeight * scale;

	const limitX = Math.max(0, (image.width * cos + image.height * sin - cropWidth) / 2);
	const limitY = Math.max(0, (image.width * sin + image.height * cos - cropHeight) / 2);
	return {
		radians,
		scale,
		cropWidth,
		cropHeight,
		clamp(x: number, y: number) {
			return {
				x: Math.max(-limitX, Math.min(limitX, x)),
				y: Math.max(-limitY, Math.min(limitY, y))
			};
		}
	};
}
