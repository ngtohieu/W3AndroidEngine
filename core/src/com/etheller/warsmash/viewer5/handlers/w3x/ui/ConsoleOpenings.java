package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.math.Rectangle;

/**
 * The places of a screen wider than the console where the world is seen down to the bottom edge, in the units of the
 * interface's 4:3 design unless said otherwise.
 */
final class ConsoleOpenings {
	/** Less than this is rounding, not a place to see the world through. */
	private static final float SLACK = 0.001f;

	private ConsoleOpenings() {
	}

	/** The x of the first opaque column of the left edge piece, which ends at 0. */
	static float leftEdge(final int firstColumn, final int columns, final float pieceWidth) {
		return -pieceWidth * (Math.max(0, columns - firstColumn) / (float) columns);
	}

	/** The x behind the last opaque column of the right edge piece, which begins at {@code pieceLeft}. */
	static float rightEdge(final int lastColumn, final int columns, final float pieceLeft, final float pieceWidth) {
		return pieceLeft + (pieceWidth * (Math.max(0, lastColumn + 1) / (float) columns));
	}

	static boolean openBeside(final float screenLeft, final float screenRight, final float artLeft,
			final float artRight) {
		return (screenLeft < (artLeft - SLACK)) || (screenRight > (artRight + SLACK));
	}

	/**
	 * The part of the screen in pixels under the framed world that the console covers whole, so that the world need not
	 * be drawn there.
	 *
	 * @param solidLeft where the console is solid from, and {@code solidRight} to
	 * @param below how many pixels of the screen lie under the framed world
	 */
	static Rectangle covered(final float screenLeft, final float screenRight, final float solidLeft,
			final float solidRight, final int screenWidth, final float below, final Rectangle out) {
		final float perUnit = screenWidth / (screenRight - screenLeft);
		// Rounded inwards, so that the world has no seam beside the console.
		final int from = Math.max(0, (int) Math.ceil((solidLeft - screenLeft) * perUnit));
		final int to = Math.min(screenWidth, (int) Math.floor((solidRight - screenLeft) * perUnit));
		return out.set(from, 0, Math.max(0, to - from), below);
	}
}
