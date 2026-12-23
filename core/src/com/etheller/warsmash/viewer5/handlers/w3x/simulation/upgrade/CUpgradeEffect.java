package com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

public interface CUpgradeEffect {
	void apply(CSimulation simulation, CUnit unit, int level);

	void unapply(CSimulation simulation, CUnit unit, int level);

	default void apply(CSimulation simulation, int playerIndex, int level) {
	}

	default void unapply(CSimulation simulation, int playerIndex, int level) {
	}

	class Util {
		/** With a bonus past this one a unit's own number and the bonus are no longer a number of the same sign. */
		private static final int LARGEST = 1000000000;

		static int levelValue(int base, int mod, int level) {
			return (int) limited(base + ((long) mod * level));
		}

		static int rounded(final float value) {
			return (int) limited(StrictMath.round(value));
		}

		private static long limited(final long value) {
			return Math.max(-LARGEST, Math.min(LARGEST, value));
		}

		static float levelValue(float base, float mod, int level) {
			return base + (mod * level);
		}
	}
}
