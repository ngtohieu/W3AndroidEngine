package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;

/**
 * The place of a frame hung by one, two or three of its points. Its left points are put at x 100, its middle ones at 400
 * and its right ones at 650; its bottom points at y 50, its middle ones at 300 and its top ones at 500.
 */
class FramePointPairsTest {
	private static final FramePoint[] POINTS = { FramePoint.TOPLEFT, FramePoint.TOP, FramePoint.TOPRIGHT,
			FramePoint.LEFT, FramePoint.CENTER, FramePoint.RIGHT, FramePoint.BOTTOMLEFT, FramePoint.BOTTOM,
			FramePoint.BOTTOMRIGHT };
	private static final float[] XS = { 100, 400, 650 };
	private static final float[] YS = { 50, 300, 500 };

	/** Which of the three places of its axis a point has: 0 left or bottom, 1 middle, 2 right or top. */
	private static int column(final FramePoint point) {
		final String name = point.name();
		return name.endsWith("LEFT") ? 0 : name.endsWith("RIGHT") ? 2 : 1;
	}

	private static int row(final FramePoint point) {
		final String name = point.name();
		return name.startsWith("BOTTOM") ? 0 : name.startsWith("TOP") ? 2 : 1;
	}

	private static Rectangle place(final float width, final float height, final FramePoint... points) {
		final SimpleFrame root = new SimpleFrame("root", null);
		final SimpleFrame frame = new SimpleFrame("frame", root);
		if (width != 0) {
			frame.setWidth(width);
		}
		if (height != 0) {
			frame.setHeight(height);
		}
		for (final FramePoint point : points) {
			frame.addSetPoint(new SetPoint(point, root, FramePoint.BOTTOMLEFT, XS[column(point)], YS[row(point)]));
		}
		frame.positionBounds(null, null);
		final Rectangle first = new Rectangle(frame.getRenderBounds());
		frame.positionBounds(null, null);
		assertEquals(first, frame.getRenderBounds(), "laid out again");
		return first;
	}

	/** Start and size along one axis, for the smaller and the larger of the two places the points have on it. */
	private static float[] expected(final int one, final int other, final float size, final float[] places) {
		final int low = Math.min(one, other);
		final int high = Math.max(one, other);
		float expectedSize = size;
		if (size == 0) {
			if (low != high) {
				expectedSize = (places[high] - places[low]) * ((low == 0) && (high == 2) ? 1 : 2);
			}
		}
		if (low == 0) {
			return new float[] { places[0], expectedSize };
		}
		if (high == 2) {
			return new float[] { places[2] - expectedSize, expectedSize };
		}
		return new float[] { places[1] - (expectedSize / 2), expectedSize };
	}

	private static void checkAllPairs(final float width, final float height) {
		for (final FramePoint one : POINTS) {
			for (final FramePoint other : POINTS) {
				final float[] x = expected(column(one), column(other), width, XS);
				final float[] y = expected(row(one), row(other), height, YS);
				assertEquals(new Rectangle(x[0], y[0], x[1], y[1]), place(width, height, one, other),
						one + " and " + other + ", size " + width + " x " + height);
			}
		}
	}

	@Test
	void twoPointsGiveTheSizeOfAFrameThatHasNone() {
		checkAllPairs(0, 0);
	}

	@Test
	void aFrameWithASizeKeepsItAndHangsOnItsEdge() {
		checkAllPairs(200, 60);
		checkAllPairs(200, 0);
		checkAllPairs(0, 60);
	}

	@Test
	void aTopPointBetweenALeftAndARightOne() {
		assertEquals(new Rectangle(100, 100, 550, 400), place(0, 0, FramePoint.TOP, FramePoint.LEFT, FramePoint.RIGHT));
		assertEquals(new Rectangle(100, 440, 550, 60), place(0, 60, FramePoint.TOP, FramePoint.LEFT, FramePoint.RIGHT));
		assertEquals(new Rectangle(100, 50, 550, 500),
				place(0, 0, FramePoint.BOTTOM, FramePoint.LEFT, FramePoint.RIGHT));
	}

	@Test
	void aRightPointBetweenATopAndABottomOne() {
		assertEquals(new Rectangle(150, 50, 500, 450), place(0, 0, FramePoint.RIGHT, FramePoint.TOP, FramePoint.BOTTOM));
		assertEquals(new Rectangle(100, 50, 600, 450), place(0, 0, FramePoint.LEFT, FramePoint.TOP, FramePoint.BOTTOM));
	}
}
