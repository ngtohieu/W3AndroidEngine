package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * Lets what holds the simulation from a frame do so once per step instead of on every frame: nothing it asks changes
 * between two steps but the finger, whose way is looked at again after a step's time also while the game stands still.
 */
final class StepGate {
	static final long STEP_MILLIS = 50;

	private boolean passed;
	private int tick;
	private long millis;

	/** Whether to look now; {@link #passed} says that the look was made. */
	boolean isDue(final int tick, final long now) {
		return !this.passed || (tick != this.tick) || ((now - this.millis) >= STEP_MILLIS);
	}

	void passed(final int tick, final long now) {
		this.passed = true;
		this.tick = tick;
		this.millis = now;
	}

	/** The next question is a new one. */
	void reset() {
		this.passed = false;
	}
}
