package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.parsers.fdf.GameUI;

/** The part of the interface's design space the screen shows, in the design's own units (0.8 across, 0.6 high). */
final class HudScreen {
	/** How many numbers {@link #bounds} gives. */
	static final int SIZE = 9;

	private HudScreen() {
	}

	/**
	 * @param out left and right edge of the visible screen and the top the interface hangs from, then the bottom and the
	 *            top of the band between the console and the top bar, then the bottom and the top edge of the visible
	 *            screen: one narrower than the design shows some more under and over it; then the left and right between
	 *            which the buttons at the sides stand, clear of the cut-outs and the corners
	 */
	static void bounds(final Viewport viewport, final boolean packageInterface, final float[] out) {
		final ExtendViewport extend = (ExtendViewport) viewport;
		final float minWidth = extend.getMinWorldWidth();
		final float minHeight = extend.getMinWorldHeight();
		out[0] = ((minWidth - viewport.getWorldWidth()) / 2 / minWidth) * TouchHudGeometry.DESIGN_WIDTH;
		out[1] = ((minWidth + viewport.getWorldWidth()) / 2 / minWidth) * TouchHudGeometry.DESIGN_WIDTH;
		final float height = (viewport.getWorldHeight() / minHeight) * TouchHudGeometry.DESIGN_HEIGHT;
		out[2] = Math.min(TouchHudGeometry.DESIGN_HEIGHT, height);
		out[3] = TouchHudGeometry.freeBottom(packageInterface);
		out[4] = TouchHudGeometry.freeTop(out[2], packageInterface);
		out[5] = (out[2] - height) / 2;
		out[6] = (out[2] + height) / 2;
		final float side = sideShare(viewport) * (out[1] - out[0]);
		out[7] = out[0] + side;
		out[8] = out[1] - side;
	}

	/** The share of the screen's width that cut-outs and corners take from each side for what hangs from it. */
	static float sideShare(final Viewport viewport) {
		return viewport instanceof HudViewport ? ((HudViewport) viewport).getSideShare() : 0;
	}

	/** The same in the interface's units. */
	static float side(final Viewport viewport) {
		return sideShare(viewport) * viewport.getWorldWidth();
	}

	/** How far what stands in a corner of the screen keeps from its side, in the interface's units. */
	public static float corner(final Viewport viewport) {
		return viewport instanceof HudViewport ? ((HudViewport) viewport).getCornerShare() * viewport.getWorldWidth() : 0;
	}

	/**
	 * How high the on-screen keyboard reaches in the interface's units, with a little room over it, or negative infinity
	 * without one. It covers the screen from its lower edge, which is not the design's on a screen narrower than that.
	 */
	static float keyboardTop(final Viewport viewport) {
		final int covered = OnscreenKeyboard.getCoveredHeightPixels();
		final int screenHeight = Gdx.graphics.getHeight();
		if ((covered <= 0) || (screenHeight <= 0)) {
			return Float.NEGATIVE_INFINITY;
		}
		final float height = viewport.getWorldHeight();
		return (viewport.getCamera().position.y - (height / 2)) + ((height * covered) / screenHeight)
				+ GameUI.convertY(viewport, 0.01f);
	}
}
