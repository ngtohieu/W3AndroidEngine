package com.etheller.warsmash.input.touch;

/**
 * The steps of a mouse wheel. Most wheels tell of whole ones, each of which counts once however fast the wheel turns; a
 * fine one tells of small parts of a step, which make one step together.
 */
final class WheelSteps {
	/** Half of the smallest part that wheels tell of, for parts that do not add up to a whole step exactly. */
	private static final float ROUNDING = 1 / 240f;

	private float part;

	/** @return 1, -1 or 0: the step this much of a turn completes */
	int turned(final float amount) {
		if (Math.abs(amount) >= 1) {
			this.part = 0;
			return (int) Math.signum(amount);
		}
		if ((amount * this.part) < 0) {
			this.part = 0;
		}
		this.part += amount;
		if (Math.abs(this.part) < (1 - ROUNDING)) {
			return 0;
		}
		final int step = (int) Math.signum(this.part);
		this.part -= step;
		return step;
	}
}
