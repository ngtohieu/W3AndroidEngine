package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import com.etheller.warsmash.util.WarsmashConstants;

/**
 * How fast the shown building gets on with what it builds, seen from its progress itself: whatever makes it faster (more
 * workers) or stops it (nobody builds, no food, a stun, a pause) is in it.
 */
final class WorkRate {
	/** Rates are whole parts of this; the progress is too coarse a number to tell finer ones apart. */
	private static final float STEPS = 100;
	/** A progress not looked at for longer says nothing of the rate now. */
	private static final int LONGEST_GAP = 40;

	private long unit;
	private int tick;
	private float progress;
	private float rate;

	/** @return the seconds from the progress to the duration, 0 while there is no progress */
	float secondsLeft(final long unitKey, final int gameTick, final float newProgress, final float duration) {
		final int ticks = gameTick - this.tick;
		if ((unitKey != this.unit) || (ticks < 0) || (ticks > LONGEST_GAP)) {
			this.rate = 0;
		}
		else if ((ticks > 0) && (newProgress >= this.progress)) {
			this.rate = Math.round(((newProgress - this.progress) * STEPS) / (ticks * WarsmashConstants.SIMULATION_STEP_TIME))
					/ STEPS;
		}
		// Less progress than before is the next entry's, which begins at the same rate.
		this.unit = unitKey;
		this.tick = gameTick;
		this.progress = newProgress;
		return this.rate > 0 ? Math.max(0, duration - newProgress) / this.rate : 0;
	}
}
