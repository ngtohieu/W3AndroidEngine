package com.etheller.warsmash.input.touch;

import java.util.Arrays;

/**
 * The cut-outs and the rounded corners of the screen. Nothing to press or to read may lie under one, while the world and
 * the art of the console go on to the edges. What is kept clear is the same on both sides, so that a screen turned
 * round has everything where it was. Lengths are in heights of the window.
 */
public final class ScreenEdges {
	public static final ScreenEdges NONE = new ScreenEdges(0, new float[0]);
	/** Only the outer quarters of the screen have something that hangs from its sides. */
	private static final float SIDE_PART = 0.25f;
	private static final int STEPS = 24;

	private static volatile ScreenEdges current = NONE;

	private final float corner;
	/** For each cut-out how far it reaches in from the nearer side, then how far from the nearer of top and bottom. */
	private final float[] reaches;

	private ScreenEdges(final float corner, final float[] reaches) {
		this.corner = corner;
		this.reaches = reaches;
	}

	/**
	 * @param width the window in pixels
	 * @param corner the radius of its largest rounded corner in pixels
	 * @param cutouts the left, top, right and bottom of each cut-out in pixels of the window, y down
	 */
	public static ScreenEdges of(final int width, final int height, final float corner, final int... cutouts) {
		if ((width <= 0) || (height <= 0)) {
			return NONE;
		}
		final float[] reaches = new float[cutouts.length / 2];
		int count = 0;
		for (int i = 0; i < cutouts.length; i += 4) {
			if ((cutouts[i + 2] > cutouts[i]) && (cutouts[i + 3] > cutouts[i + 1])) {
				reaches[count++] = Math.max(0, Math.min(cutouts[i + 2], width - cutouts[i])) / (float) height;
				reaches[count++] = Math.max(0, Math.min(cutouts[i + 3], height - cutouts[i + 1])) / (float) height;
			}
		}
		return new ScreenEdges(Math.max(0, corner) / height, Arrays.copyOf(reaches, count));
	}

	public static ScreenEdges current() {
		return current;
	}

	/** Set by the platform; the interface is laid out again when they are others than before. */
	public static void show(final ScreenEdges edges) {
		final ScreenEdges before = current;
		if ((edges.corner != before.corner) || !Arrays.equals(edges.reaches, before.reaches)) {
			current = edges;
		}
	}

	/**
	 * The share of its size, up to 1, at which a rectangle in the middle of the screen is clear of everything.
	 *
	 * @param aspect the screen's width over its height
	 */
	public float clearSize(final float aspect, final float width, final float height) {
		return clearSize(aspect, width, height, 0);
	}

	/**
	 * @param rim how far from its top and bottom, or from the screen's where it is taller, the rectangle shows nothing
	 *            that a cut-out may not hide; a share of the screen's height
	 */
	float clearSize(final float aspect, final float width, final float height, final float rim) {
		if (isClear((aspect - width) / 2, (1 - height) / 2, rim)) {
			return 1;
		}
		float clear = 0;
		float covered = 1;
		for (int i = 0; i < STEPS; i++) {
			final float size = (clear + covered) / 2;
			if (isClear((aspect - (size * width)) / 2, (1 - (size * height)) / 2, rim)) {
				clear = size;
			}
			else {
				covered = size;
			}
		}
		return clear;
	}

	/**
	 * As {@link #clearSize(float, float, float)} for a page whose own margins may lie under a corner or a cut-out.
	 *
	 * @param cutoutSide how far from its sides the page shows nothing that a cut-out may not hide
	 * @param cutoutOver the same from its top and bottom
	 * @param cornerSide how far from its sides what stands in its corners begins
	 * @param cornerOver how far from its top and bottom what stands in its corners begins
	 */
	public float pageSize(final float aspect, final float width, final float height, final float cutoutSide,
			final float cutoutOver, final float cornerSide, final float cornerOver) {
		final float besideCutouts = new ScreenEdges(0, this.reaches).clearSize(aspect, width - (2 * cutoutSide),
				height - (2 * cutoutOver));
		final float insideCorners = new ScreenEdges(this.corner, new float[0]).clearSize(aspect,
				width - (2 * cornerSide), height - (2 * cornerOver));
		return Math.min(besideCutouts, insideCorners);
	}

	/** Whether a rectangle this far from the sides and from the top and the bottom has nothing over it. */
	private boolean isClear(final float beside, final float over, final float rim) {
		if (Math.max(0, beside) < cornerReach(Math.max(0, over))) {
			return false;
		}
		for (int i = 0; i < this.reaches.length; i += 2) {
			if ((beside < this.reaches[i]) && ((Math.max(0, over) + rim) < this.reaches[i + 1])) {
				return false;
			}
		}
		return true;
	}

	/** How far a corner reaches in from the side at this distance from the top or the bottom. */
	private float cornerReach(final float over) {
		if (over >= this.corner) {
			return 0;
		}
		final float up = this.corner - over;
		return this.corner - (float) Math.sqrt((this.corner * this.corner) - (up * up));
	}

	/**
	 * How far from both sides that stands which hangs from one of them.
	 *
	 * @param over how near it comes to the top or the bottom
	 */
	public float side(final float aspect, final float over) {
		float side = cornerReach(over);
		for (int i = 0; i < this.reaches.length; i += 2) {
			if ((this.reaches[i] <= (SIDE_PART * aspect)) && (this.reaches[i + 1] > over)) {
				side = Math.max(side, this.reaches[i]);
			}
		}
		return side;
	}
}
