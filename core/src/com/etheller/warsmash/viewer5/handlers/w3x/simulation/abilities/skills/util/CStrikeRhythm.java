package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import java.util.Random;

import com.etheller.warsmash.util.WarsmashConstants;

/**
 * The waits of a spell that strikes every unit in its area on a clock of the unit's own (Starfall, Monsoon), in
 * simulation steps. The missile of a strike appears up to a second early within its interval and lands 0.1 to 1.1
 * seconds later; the waits are rounded so that the time between two strikes is neither longer nor shorter on average.
 */
public final class CStrikeRhythm {
	private static final float LANDING_DELAY = 0.1f;

	private CStrikeRhythm() {
	}

	/** From a unit's entering the area to its first missile. */
	public static int firstMissile(final Random random, final float interval) {
		return StrictMath.round(steps(random.nextFloat())) + nextMissile(random, interval);
	}

	/** From a strike to the next missile. */
	public static int nextMissile(final Random random, final float interval) {
		return Math.max(0, (int) StrictMath.floor(steps(interval - random.nextFloat())));
	}

	/** From a missile's appearing to its strike. */
	public static int landing(final Random random) {
		return (int) StrictMath.ceil(steps(LANDING_DELAY + random.nextFloat()));
	}

	private static float steps(final float seconds) {
		return seconds / WarsmashConstants.SIMULATION_STEP_TIME;
	}
}
