package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

public interface CBehavior {
	/**
	 * Executes one step of game simulation of the current order, and then returns
	 * the next behavior for the unit after the result of the update cycle.
	 *
	 * @return
	 */
	CBehavior update(CSimulation game);

	void begin(CSimulation game);

	void end(CSimulation game, boolean interrupted);

	int getHighlightOrderId();
	
	boolean interruptable();
	
	CBehaviorCategory getBehaviorCategory();

	/** Whether the unit is in the channel of a spell whose effect is done (it is held in the cast until the channel ends). */
	default boolean isChanneling() {
		return false;
	}

	/** Whether the unit has begun to cast a spell whose effect is still to come. */
	default boolean isInCastTime() {
		return false;
	}

	/**
	 * False in the step in which the cast was ordered, also when it already turns or has begun: a second order for
	 * the spell in that step replaces the first.
	 */
	default boolean isTakenUp(final CSimulation game) {
		return true;
	}

	/** Whether the unit is in range of the target of a spell and only turns to it before it begins to cast. */
	default boolean isAboutToCast() {
		return false;
	}

	/** Whether the unit took this order up by itself (autocast) rather than by an order it was given. */
	default boolean isAutoOrder() {
		return false;
	}

	/** The ability whose cast this behavior runs, or null when it is not a spell cast. */
	default CAbility getCastAbility() {
		return null;
	}

	/**
	 * Whether the spell's effect is done and only the backswing of its cast is left, which any new order cuts short
	 * without taking anything from the spell.
	 */
	default boolean isInBackswing() {
		return false;
	}

	/**
	 * Whether the unit keeps the animation it has when this behavior ends by itself and leaves it idle: a spell with no
	 * channel, whose caster plays its cast animation, or the one a script set, to the end.
	 */
	default boolean leavesAnimation() {
		return false;
	}

	/**
	 * Whether the unit shows a work animation, which a pause by a script puts to a stand; the work asks for the animation
	 * again with its first step after the pause.
	 */
	default boolean showsWork() {
		return false;
	}

	/** Whether it holds something outside its unit, so that it also ends when the unit is removed from the game. */
	default boolean endsOnRemoval() {
		return getCastAbility() != null;
	}

	public <T> T visit(CBehaviorVisitor<T> visitor);
}
