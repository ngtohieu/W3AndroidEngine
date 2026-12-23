package com.etheller.warsmash.input.touch;

/**
 * Scrolls the camera while a finger drags near the edge of the world view: a selection box, an aimed command or a
 * building ghost keeps following the finger while the map moves under it. The speed grows with how deep the finger is
 * in the zone and ramps up after the finger enters it, so nothing jumps; a long frame moves the camera no further than a
 * short one.
 */
public final class EdgeScroll {
	public static final float DEFAULT_ZONE_DP = 44;
	/** Fraction of the camera's own scroll speed reached at the very edge. */
	public static final float DEFAULT_SPEED = 1;
	/** Seconds the finger must stay in a zone to reach the full speed of its depth. */
	public static final float RAMP_SECONDS = 0.2f;
	/** The longest frame time that counts, for the ramp and for the camera move. */
	public static final float MAX_DT = 0.05f;

	/** What the finger in a drag is doing; only some drags scroll. */
	public enum Kind {
		NONE(false), BOX(true), AIM(true), BUILDING(true), ITEM(false), INTERFACE(false), PAN(false);

		public final boolean scrolls;

		Kind(final boolean scrolls) {
			this.scrolls = scrolls;
		}
	}

	private float zonePx;
	private final float speed;
	private Kind kind = Kind.NONE;
	private float ramp;
	private float outX;
	private float outY;

	public EdgeScroll(final float zonePx, final float speed) {
		this.zonePx = zonePx;
		this.speed = speed;
	}

	void setZonePx(final float zonePx) {
		this.zonePx = zonePx;
	}

	public void setKind(final Kind kind) {
		this.kind = kind;
		if (!kind.scrolls) {
			reset();
		}
	}

	public Kind kind() {
		return this.kind;
	}

	/** Forgets the ramp and stops scrolling. */
	public void reset() {
		this.ramp = 0;
		this.outX = 0;
		this.outY = 0;
	}

	/** @return the right (positive) or left scroll, as a fraction of the camera's full speed */
	public float x() {
		return this.outX;
	}

	/** @return the up (positive) or down scroll, as a fraction of the camera's full speed */
	public float y() {
		return this.outY;
	}

	public boolean isScrolling() {
		return (this.outX != 0) || (this.outY != 0);
	}

	/**
	 * @param x the finger, in screen pixels with y down
	 * @param left the world view's edges in the same pixels; bottom is where the interface console begins, a finger
	 *            below it is on the interface and never scrolls
	 * @param dt seconds since the last call
	 * @return whether the camera scrolls
	 */
	public boolean update(final float x, final float y, final float left, final float top, final float right,
			final float bottom, final float dt) {
		this.outX = 0;
		this.outY = 0;
		if (!this.kind.scrolls || (this.zonePx <= 0) || (y > bottom)) {
			this.ramp = 0;
			return false;
		}
		final float sideways = Math.min(1, depth(right - x)) - Math.min(1, depth(x - left));
		final float upDown = Math.min(1, depth(y - top)) - Math.min(1, depth(bottom - y));
		if ((sideways == 0) && (upDown == 0)) {
			this.ramp = 0;
			return false;
		}
		this.ramp = Math.min(1, this.ramp + (Math.max(0, Math.min(dt, MAX_DT)) / RAMP_SECONDS));
		final float factor = this.ramp * this.speed;
		this.outX = sideways * factor;
		this.outY = upDown * factor;
		return true;
	}

	/** Zero at the edge of the zone, one at the screen edge and beyond it. */
	private float depth(final float distanceFromEdge) {
		return Math.max(0, (this.zonePx - distanceFromEdge) / this.zonePx);
	}
}
