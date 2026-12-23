package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * The reach of a finger on the interface: a tap that misses the buttons goes to the nearest one a little way off.
 * What a press was moved by is kept until its release, which so ends on the button the press began on.
 */
final class TouchReach {
	/** Whether a frame that takes clicks is at a point of the screen. */
	interface Clickable {
		boolean at(int screenX, int screenY);
	}

	/** How far a finger reaches, in density independent pixels. */
	private static final float REACH_DP = 6;
	private static final int DIRECTIONS = 16;

	private int offsetX;
	private int offsetY;

	static int radius(final float density) {
		return Math.round(REACH_DP * density);
	}

	/** A new press goes where it is. */
	void clear() {
		this.offsetX = 0;
		this.offsetY = 0;
	}

	/** Moves the press at the point to the nearest clickable frame in the radius; it stays where it is without one. */
	void press(final int screenX, final int screenY, final int radius, final Clickable clickable) {
		clear();
		int nearest = Integer.MAX_VALUE;
		for (int ring = 1; (ring <= radius) && (nearest == Integer.MAX_VALUE); ring++) {
			for (int direction = 0; direction < DIRECTIONS; direction++) {
				final double angle = (2 * Math.PI * direction) / DIRECTIONS;
				final int dx = (int) Math.round(ring * Math.cos(angle));
				final int dy = (int) Math.round(ring * Math.sin(angle));
				// the points of a ring are whole pixels, some a little farther out than others
				final int distance = (dx * dx) + (dy * dy);
				if ((distance < nearest) && clickable.at(screenX + dx, screenY + dy)) {
					nearest = distance;
					this.offsetX = dx;
					this.offsetY = dy;
				}
			}
		}
	}

	int x(final int screenX) {
		return screenX + this.offsetX;
	}

	int y(final int screenY) {
		return screenY + this.offsetY;
	}
}
