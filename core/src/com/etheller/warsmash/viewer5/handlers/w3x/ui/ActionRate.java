package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Arrays;

/**
 * How many actions the player made in the last minute. What one press gives (a selection and its order, the same order
 * to every selected unit) comes in one frame and is one action. Orders come from whichever thread has the simulation.
 */
final class ActionRate {
	private static final int SECONDS = 60;

	private final int[] counts = new int[SECONDS];
	private final long[] seconds = new long[SECONDS];
	private long lastFrame = -1;

	ActionRate() {
		Arrays.fill(this.seconds, Long.MIN_VALUE);
	}

	synchronized void acted(final long frame, final long nowNanos) {
		if (frame == this.lastFrame) {
			return;
		}
		this.lastFrame = frame;
		final long second = Math.floorDiv(nowNanos, 1_000_000_000L);
		final int slot = (int) Math.floorMod(second, (long) SECONDS);
		if (this.seconds[slot] != second) {
			this.seconds[slot] = second;
			this.counts[slot] = 0;
		}
		this.counts[slot]++;
	}

	synchronized int perMinute(final long nowNanos) {
		final long oldest = Math.floorDiv(nowNanos, 1_000_000_000L) - SECONDS;
		int sum = 0;
		for (int i = 0; i < SECONDS; i++) {
			if (this.seconds[i] > oldest) {
				sum += this.counts[i];
			}
		}
		return sum;
	}
}
