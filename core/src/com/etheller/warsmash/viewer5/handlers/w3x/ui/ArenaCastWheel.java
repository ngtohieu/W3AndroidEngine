package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.math.Rectangle;

/**
 * The wheel a finger drags in when it aims a skill from its button: how far the finger has gone from where it came
 * down, as a push of 0 to 1 in each direction of the screen, and the point of the ground that push stands for. The rim
 * of the wheel is the skill's range. Nothing here knows the game; lengths are in any one unit.
 */
final class ArenaCastWheel {
	/** The least travel from the middle to the rim, in slops, when the edge of the screen is close. */
	private static final float LEAST_REACH = 2.5f;

	private float centerX;
	private float centerY;
	private float radius;
	private float slop;
	private float downX;
	private float downY;
	private float left;
	private float bottom;
	private float right;
	private float top;
	private boolean armed;
	private boolean dragging;
	private float pushX;
	private float pushY;
	private float cancelZone;
	private boolean back;

	/**
	 * A finger came down on a button.
	 *
	 * @param radius from the middle of the wheel to its rim
	 * @param slop how far a finger may move in a tap
	 */
	void down(final float centerX, final float centerY, final float radius, final float slop, final float x,
			final float y) {
		this.centerX = centerX;
		this.centerY = centerY;
		this.radius = radius;
		this.slop = slop;
		this.downX = x;
		this.downY = y;
		this.armed = true;
		this.dragging = false;
		this.pushX = 0;
		this.pushY = 0;
		this.cancelZone = 0;
		this.back = false;
	}

	/**
	 * The push is then measured from the middle of the button: a finger within the radius of it calls the aim off,
	 * and the range starts at that radius. 0 keeps the push measured from where the finger came down.
	 */
	void cancelZone(final float radius) {
		this.cancelZone = radius;
	}

	/** The part of the screen a finger can reach: near its edge the rim is reached with a shorter drag. */
	void screen(final float left, final float bottom, final float right, final float top) {
		this.left = left;
		this.bottom = bottom;
		this.right = right;
		this.top = top;
	}

	void move(final float x, final float y) {
		if (!this.armed) {
			return;
		}
		float dx = x - this.downX;
		float dy = y - this.downY;
		float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		this.dragging |= length > this.slop;
		if (this.cancelZone > 0) {
			dx = x - this.centerX;
			dy = y - this.centerY;
			length = (float) Math.sqrt((dx * dx) + (dy * dy));
			moveFromButton(dx, dy, length);
			return;
		}
		if (!this.dragging || (length <= this.slop)) {
			this.pushX = 0;
			this.pushY = 0;
			return;
		}
		final float ux = dx / length;
		final float uy = dy / length;
		final float reach = reach(this.downX, this.downY, ux, uy);
		final float strength = Math.min(1f, (length - this.slop) / (reach - this.slop));
		this.pushX = ux * strength;
		this.pushY = uy * strength;
	}

	private void moveFromButton(final float dx, final float dy, final float length) {
		this.pushX = 0;
		this.pushY = 0;
		this.back = false;
		if (!this.dragging) {
			return;
		}
		if (length <= 0) {
			this.back = true;
			return;
		}
		final float ux = dx / length;
		final float uy = dy / length;
		final float reach = reach(this.centerX, this.centerY, ux, uy);
		// Close to the screen's edge the zone gives way, so that the range can still be told apart there.
		final float zone = Math.min(this.cancelZone, reach / 2);
		if (length <= zone) {
			this.back = true;
			return;
		}
		final float strength = Math.min(1f, (length - zone) / (reach - zone));
		this.pushX = ux * strength;
		this.pushY = uy * strength;
	}

	/** Whether a finger that left the tap behind is back on its button, where letting go casts nothing. */
	boolean isBack() {
		return this.back;
	}

	/** How far the finger goes in the direction for the whole range. */
	private float reach(final float fromX, final float fromY, final float ux, final float uy) {
		float room = this.radius;
		if (ux > 0) {
			room = Math.min(room, (this.right - fromX) / ux);
		}
		else if (ux < 0) {
			room = Math.min(room, (this.left - fromX) / ux);
		}
		if (uy > 0) {
			room = Math.min(room, (this.top - fromY) / uy);
		}
		else if (uy < 0) {
			room = Math.min(room, (this.bottom - fromY) / uy);
		}
		return Math.max(this.slop * LEAST_REACH, room);
	}

	void cancel() {
		this.armed = false;
		this.dragging = false;
		this.back = false;
		this.pushX = 0;
		this.pushY = 0;
	}

	/** Whether a finger that came down on a skill with a target is still down. */
	boolean isArmed() {
		return this.armed;
	}

	/** Whether that finger has left the tap behind: it aims, also when it comes back to where it was. */
	boolean isDragging() {
		return this.dragging;
	}

	float centerX() {
		return this.centerX;
	}

	float centerY() {
		return this.centerY;
	}

	float radius() {
		return this.radius;
	}

	/** The push to the right, -1 to 1 of the range. */
	float pushX() {
		return this.pushX;
	}

	/** The push up the screen, -1 to 1 of the range. */
	float pushY() {
		return this.pushY;
	}

	/**
	 * The point of the ground a push stands for: the rim is the range whatever way the camera looks, from straight
	 * above or from the side.
	 *
	 * @param rightX the direction on the ground that runs to the right of the screen, any length
	 * @param area what the point may not leave: it then stands where the line from the hero meets the edge; null for none
	 */
	static void ground(final float heroX, final float heroY, final float rightX, final float rightY,
			final float pushX, final float pushY, final float range, final Rectangle area, final float[] out) {
		final float length = (float) Math.sqrt((rightX * rightX) + (rightY * rightY));
		final float rx = length > 0 ? rightX / length : 1f;
		final float ry = length > 0 ? rightY / length : 0f;
		// Up the screen is a quarter turn to the left of its right.
		float dx = ((rx * pushX) - (ry * pushY)) * range;
		float dy = ((ry * pushX) + (rx * pushY)) * range;
		if (area != null) {
			final float part = Math.min(inside(heroX, dx, area.x, area.x + area.width),
					inside(heroY, dy, area.y, area.y + area.height));
			dx *= part;
			dy *= part;
		}
		out[0] = heroX + dx;
		out[1] = heroY + dy;
	}

	/** The part of the way from a place that stays between the two limits. */
	private static float inside(final float from, final float way, final float low, final float high) {
		if (((way > 0) && ((from + way) > high))) {
			return Math.max(0f, (high - from) / way);
		}
		if ((way < 0) && ((from + way) < low)) {
			return Math.max(0f, (low - from) / way);
		}
		return 1f;
	}
}
