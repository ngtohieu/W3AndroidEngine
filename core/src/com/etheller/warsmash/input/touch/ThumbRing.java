package com.etheller.warsmash.input.touch;

/**
 * The ring under the left thumb of the Hero Arena scheme. A finger that lands on it is held by the ring and never
 * reaches gesture recognition: the lean is measured from where the finger landed, so a thumb that rests anywhere on the
 * ring leans nowhere until it moves, and a short touch that does not move is a tap.
 */
public final class ThumbRing {
	/** How far past the ring's edge a finger still lands on it, as a part of the radius. */
	static final float GRAB_MARGIN = 0.25f;
	/** The reach over the minimap of a ring that lies over it, as a part of the radius: a thumb short of the ring must not move the camera. */
	static final float MINIMAP_MARGIN = 0.5f;
	/** The part of the radius round the middle in which the finger gives no push, unless the settings say otherwise. */
	static final float DEFAULT_DEAD_ZONE = 0.12f;
	static final float CURVE = 1.5f;
	static final long DEFAULT_TAP_MAX_MS = 250;

	private float centerX;
	private float centerY;
	private float radius;
	private float tapSlopPx;
	private volatile float deadZone = DEFAULT_DEAD_ZONE;
	private volatile long tapMaxMs = DEFAULT_TAP_MAX_MS;
	private int pointerId = -1;
	private long downMs;
	private float downX;
	private float downY;
	private float x;
	private float y;
	private boolean dragging;

	/** @param tapSlopPx how far a finger may move in a tap */
	public ThumbRing(final float tapSlopPx) {
		this.tapSlopPx = tapSlopPx;
	}

	void setTapSlopPx(final float tapSlopPx) {
		this.tapSlopPx = tapSlopPx;
	}

	public void setDeadZone(final float deadZone) {
		this.deadZone = Math.max(0, Math.min(0.9f, deadZone));
	}

	/** How long a finger may rest on the ring without moving and still tap it. */
	public void setTapMaxMs(final long tapMaxMs) {
		this.tapMaxMs = tapMaxMs;
	}

	/** Where the ring is now, in screen pixels with y down. */
	public void place(final float centerX, final float centerY, final float radius) {
		this.centerX = centerX;
		this.centerY = centerY;
		this.radius = radius;
	}

	public boolean contains(final float px, final float py) {
		return isWithin(px, py, 1 + GRAB_MARGIN);
	}

	/** Whether the point is on the drawn ring and not only on the margin round it, where a button may stand. */
	public boolean isDrawnAt(final float px, final float py) {
		return isWithin(px, py, 1);
	}

	private boolean isWithin(final float px, final float py, final float radii) {
		final float reach = this.radius * radii;
		final float dx = px - this.centerX;
		final float dy = py - this.centerY;
		return (this.radius > 0) && (((dx * dx) + (dy * dy)) <= (reach * reach));
	}

	private final float[] minimap = new float[4];

	/**
	 * Whether a finger that lands there is the ring's: on the drawn ring whatever lies under it, on the margin round it
	 * unless a button stands there, and, where the ring lies over the minimap, a little farther out on the minimap.
	 */
	public boolean takes(final float px, final float py, final TouchTarget target) {
		if (contains(px, py)
				&& (isDrawnAt(px, py) || !target.isOverClickableUi(Math.round(px), Math.round(py)))) {
			return true;
		}
		if (!isWithin(px, py, 1 + MINIMAP_MARGIN) || !target.touchMinimapBox(this.minimap)
				|| (px < this.minimap[0]) || (px > this.minimap[2]) || (py < this.minimap[1])
				|| (py > this.minimap[3])) {
			return false;
		}
		return isDrawnAt(Math.max(this.minimap[0], Math.min(this.minimap[2], this.centerX)),
				Math.max(this.minimap[1], Math.min(this.minimap[3], this.centerY)));
	}

	public float fingerX() {
		return this.x;
	}

	public float fingerY() {
		return this.y;
	}

	public boolean isHeld() {
		return this.pointerId != -1;
	}

	public int pointerId() {
		return this.pointerId;
	}

	/** Takes a finger that landed on the ring. */
	public void down(final int pointer, final float px, final float py, final long timeMs) {
		this.pointerId = pointer;
		this.downMs = timeMs;
		this.downX = px;
		this.downY = py;
		this.x = px;
		this.y = py;
		this.dragging = false;
	}

	public void move(final float px, final float py) {
		this.x = px;
		this.y = py;
		if (!this.dragging) {
			final float dx = px - this.downX;
			final float dy = py - this.downY;
			this.dragging = ((dx * dx) + (dy * dy)) > (this.tapSlopPx * this.tapSlopPx);
		}
	}

	/**
	 * The finger left the ring.
	 *
	 * @return whether it was a tap: short, and not moved past the slop
	 */
	public boolean up(final float px, final float py, final long timeMs) {
		move(px, py);
		final boolean tap = !this.dragging && ((timeMs - this.downMs) <= this.tapMaxMs);
		cancel();
		return tap;
	}

	public void cancel() {
		this.pointerId = -1;
		this.dragging = false;
	}

	/** Whether the finger pushes the camera now: it has moved on, or rests longer than a tap lasts. */
	public boolean pushes(final long nowMs) {
		return isHeld() && (this.dragging || ((nowMs - this.downMs) > this.tapMaxMs));
	}

	/** The push to the right, -1 to 1 of the camera's speed. */
	public float right() {
		return push(this.x - this.downX);
	}

	/** The push up, -1 to 1 of the camera's speed. */
	public float up() {
		return push(this.downY - this.y);
	}

	/** Where the knob is drawn: as far from the ring's middle as the finger is from where it landed. */
	public float knobX() {
		return this.centerX + (this.x - this.downX);
	}

	public float knobY() {
		return this.centerY + (this.y - this.downY);
	}

	private float push(final float offset) {
		if (this.radius <= 0) {
			return 0;
		}
		final float dx = this.x - this.downX;
		final float dy = this.y - this.downY;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		final float lean = Math.min(1f, length / this.radius);
		final float dead = this.deadZone;
		if (lean <= dead) {
			return 0;
		}
		final float strength = (float) Math.pow((lean - dead) / (1 - dead), CURVE);
		return strength * (offset / length);
	}
}
