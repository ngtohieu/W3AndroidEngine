package com.etheller.warsmash.viewer5.handlers.w3x.camera;

/**
 * The last places something happened at, for the key that jumps to them. Pressed again within a second it goes one
 * place further back, from the oldest one round to the newest; after a longer pause, and after a new place, it begins
 * at the newest.
 */
final class QuickPositions {
	static final int SIZE = 8;
	private static final long STEP_BACK_MILLIS = 1000;

	private final float[] x = new float[SIZE];
	private final float[] y = new float[SIZE];
	private int count;
	private int newest = -1;
	/** How many places before the newest one the last press went to. */
	private int back;
	private boolean stepping;
	private long lastPressMillis;

	void add(final float x, final float y) {
		this.newest = (this.newest + 1) % SIZE;
		this.x[this.newest] = x;
		this.y[this.newest] = y;
		this.count = Math.min(this.count + 1, SIZE);
		this.stepping = false;
	}

	/** @return the index of the place this press goes to, -1 when there is none */
	int press(final long nowMillis) {
		if (this.count == 0) {
			return -1;
		}
		this.back = this.stepping && ((nowMillis - this.lastPressMillis) <= STEP_BACK_MILLIS)
				? (this.back + 1) % this.count : 0;
		this.stepping = true;
		this.lastPressMillis = nowMillis;
		return Math.floorMod(this.newest - this.back, SIZE);
	}

	/** The places for a saved game, x and y of each, oldest first. */
	float[] capture() {
		final float[] places = new float[this.count * 2];
		for (int i = 0; i < this.count; i++) {
			final int index = Math.floorMod((this.newest - this.count) + 1 + i, SIZE);
			places[i * 2] = this.x[index];
			places[(i * 2) + 1] = this.y[index];
		}
		return places;
	}

	void restore(final float[] places) {
		this.count = 0;
		for (int i = 0; i < places.length; i += 2) {
			add(places[i], places[i + 1]);
		}
	}

	float x(final int index) {
		return this.x[index];
	}

	float y(final int index) {
		return this.y[index];
	}
}
