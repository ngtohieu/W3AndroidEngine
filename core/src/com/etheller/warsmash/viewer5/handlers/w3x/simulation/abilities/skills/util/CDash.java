package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;

/** A caster that rushes over the ground in a straight line, step by step. */
public final class CDash {
	private CDash() {
	}

	/** Turns the caster to the target and tells where the dash ends: there, or at the end of its range. */
	public static AbilityPointTarget begin(final CUnit caster, final AbilityTarget target, final float range) {
		final float dx = target.getX() - caster.getX();
		final float dy = target.getY() - caster.getY();
		final float distance = (float) StrictMath.sqrt((dx * dx) + (dy * dy));
		final float length = Math.min(distance, range);
		final float scale = distance > 0 ? length / distance : 0;
		caster.setFacing((float) StrictMath.toDegrees(StrictMath.atan2(dy, dx)));
		return new AbilityPointTarget(caster.getX() + (dx * scale), caster.getY() + (dy * scale));
	}

	public enum Step {
		/** Something is in the way; the caster stays where it is. */
		BLOCKED, MOVED, ARRIVED;
	}

	public static Step step(final CSimulation simulation, final CUnit caster, final float targetX, final float targetY,
			final float speed) {
		final float dx = targetX - caster.getX();
		final float dy = targetY - caster.getY();
		final float remaining = (float) StrictMath.sqrt((dx * dx) + (dy * dy));
		final float step = speed * WarsmashConstants.SIMULATION_STEP_TIME;
		final boolean arriving = remaining <= step;
		final float nextX = arriving ? targetX : caster.getX() + ((dx / remaining) * step);
		final float nextY = arriving ? targetY : caster.getY() + ((dy / remaining) * step);
		if (!simulation.getPathingGrid().isPathable(nextX, nextY, caster.getMovementType())) {
			return Step.BLOCKED;
		}
		caster.setPointAndCheckUnstuck(nextX, nextY, simulation);
		return arriving ? Step.ARRIVED : Step.MOVED;
	}
}
