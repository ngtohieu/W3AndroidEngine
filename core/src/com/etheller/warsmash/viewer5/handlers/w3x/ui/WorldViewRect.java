package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.math.Rectangle;

/** Where on the screen the world is drawn. The rectangles count from the bottom left corner, in screen pixels. */
final class WorldViewRect {
	private WorldViewRect() {
	}

	/**
	 * The part of the screen under a frame of the interface.
	 *
	 * @param view what the interface's camera shows, in interface units: on a screen wider than the 4:3 design its left
	 *             edge lies left of the design's zero
	 * @param out  takes the part and is returned
	 * @return the whole screen when the frame is empty or lies outside of it
	 */
	static Rectangle ofFrame(final float left, final float right, final float bottom, final float top,
			final Rectangle view, final int screenWidth, final int screenHeight, final Rectangle out) {
		if ((right > left) && (top > bottom) && (view.width > 0) && (view.height > 0)) {
			final float scaleX = screenWidth / view.width;
			final float scaleY = screenHeight / view.height;
			final int x0 = Math.max(0, Math.round((left - view.x) * scaleX));
			final int y0 = Math.max(0, Math.round((bottom - view.y) * scaleY));
			final int x1 = Math.min(screenWidth, Math.round((right - view.x) * scaleX));
			final int y1 = Math.min(screenHeight, Math.round((top - view.y) * scaleY));
			if ((x1 > x0) && (y1 > y0)) {
				return out.set(x0, y0, x1 - x0, y1 - y0);
			}
		}
		return out.set(0, 0, screenWidth, screenHeight);
	}

	/** Whether a point as the camera's worldToScreen gives it, counted from the top left corner, is in the world's view. */
	static boolean contains(final Rectangle view, final int screenHeight, final float x, final float y) {
		final float viewTop = screenHeight - view.y - view.height;
		return (x >= view.x) && (x <= (view.x + view.width)) && (y >= viewTop) && (y <= (viewTop + view.height));
	}
}
