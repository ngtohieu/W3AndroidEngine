package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;

public interface CRangedBehavior extends CBehavior {
	boolean isWithinRange(final CSimulation simulation);

	/** Asked where the way ends: also true for what looks for its range only now and then on the way. */
	default boolean isWithinRangeAtEndOfWay(final CSimulation simulation) {
		return isWithinRange(simulation);
	}

	/** True when the walk to the target is pointless because the target is gone for good; the walk then ends. */
	default boolean isTargetTaken(final CSimulation simulation) {
		return false;
	}

	/**
	 * The walk is held up and brings the unit no nearer. True when it can act from where it stands; then
	 * {@link #isWithinRange} is true as well.
	 */
	default boolean actsWhereHeldUp(final CSimulation simulation) {
		return false;
	}

	/** The walk ends before the target was in range because no way leads there; {@link #endMove} follows. */
	default void onWalkGivenUp(final CSimulation simulation) {
	}

	void endMove(CSimulation game, boolean interrupted);
	
	AbilityTarget getTarget();
}
