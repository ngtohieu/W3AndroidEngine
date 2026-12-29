package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorFinishTransformation;

/** A morph and the climb or landing that belongs to it last the whole steps of their seconds, as every timer does. */
class MorphStepsTest {
	private static final class Flyer extends CUnit {
		private MovementType movement;

		private Flyer() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public MovementType getMovementType() {
			return this.movement;
		}

		@Override
		public float getFlyHeight() {
			return 0;
		}
	}

	private static Flyer unit(final MovementType movement) {
		final Flyer unit = TestObjects.allocate(Flyer.class);
		unit.movement = movement;
		return unit;
	}

	private static int climbSteps(final float seconds) {
		return (int) TestObjects.get(new AltitudeAdjustmentTimer(null, unit(MovementType.FLY), 100, seconds), "durTicks");
	}

	private static int morphSteps(final float seconds, final float landing) {
		final CUnitType walker = TestObjects.allocate(CUnitType.class);
		TestObjects.set(walker, "movementType", MovementType.FOOT);
		return (int) TestObjects.get(new CBehaviorFinishTransformation(null, null,
				unit(landing > 0 ? MovementType.FLY : MovementType.FOOT), null, walker, false, null, false, 0, false, 0,
				seconds, 0, 0, landing, false, false, null, null, false), "transformationTickDuration");
	}

	@Test
	void theClimbLastsItsWholeSteps() {
		assertEquals(20, climbSteps(1f));
		assertEquals(13, climbSteps(0.65f));
		assertEquals(9, climbSteps(0.48f));
		assertEquals(1, climbSteps(0));
	}

	@Test
	void theMorphLastsItsWholeStepsLessTheOneItsStartTakes() {
		assertEquals(29, morphSteps(1.5f, 0));
		assertEquals(29, morphSteps(1.533f, 0));
		assertEquals(29 + 20, morphSteps(1.5f, 1));
		assertEquals(29 + 9, morphSteps(1.5f, 0.48f));
	}
}
