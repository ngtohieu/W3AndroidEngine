package com.etheller.warsmash.util;

/**
 * Decides from readings of the system's memory state when the game gives memory back: when the system becomes short of
 * it, and again after a while when that did not help.
 */
public final class LowMemoryAlarm {
	private static final long REPEAT_MILLIS = 60_000;

	private boolean low;
	private long raisedAtMillis;

	/**
	 * @param low whether the system says now that it is short of memory
	 * @param nowMillis the time of the reading on a clock that only runs forward
	 * @return whether to give memory back now
	 */
	public boolean read(final boolean low, final long nowMillis) {
		final boolean raised = low && (!this.low || ((nowMillis - this.raisedAtMillis) >= REPEAT_MILLIS));
		this.low = low;
		if (raised) {
			this.raisedAtMillis = nowMillis;
		}
		return raised;
	}
}
