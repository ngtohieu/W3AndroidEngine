package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.util.Vector4;

/** What of the ground the camera has in view, for the marks on it. */
public final class MarkView {
	/** Heights in the shader come out of maps of half the precision, and what lies at the edge may be rounded into it. */
	private static final float MARGIN = 16;

	private Vector4[] planes;
	private float lowest;
	private float highest;

	/** @param lowest the height nothing of the ground or the water lies below, and highest the one nothing lies above */
	public MarkView set(final Vector4[] planes, final float lowest, final float highest) {
		this.planes = planes;
		this.lowest = lowest;
		this.highest = highest;
		return this;
	}

	/** Whether a mark that lies on the ground, so far above it, may be seen. */
	boolean mayShow(final float x0, final float y0, final float x1, final float y1, final float above) {
		return mayShow(x0, y0, x1, y1, this.lowest + above, this.highest + above);
	}

	/** Whether anything in the box may be seen. */
	boolean mayShow(final float x0, final float y0, final float x1, final float y1, final float z0, final float z1) {
		for (final Vector4 plane : this.planes) {
			final float x = plane.x >= 0 ? x1 : x0;
			final float y = plane.y >= 0 ? y1 : y0;
			final float z = plane.z >= 0 ? z1 : z0;
			if (((plane.x * x) + (plane.y * y) + (plane.z * z) + plane.w) < -MARGIN) {
				return false;
			}
		}
		return true;
	}
}
