package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** How far a unit walks for a move to a point, measured for units of two speeds and three distances. */
class CBehaviorMoveArrivalTest {
	private static final float START = 512f;

	private static float walked(final int speed, final float way, final boolean pathing) throws IOException {
		final WalkingWorld world = new WalkingWorld(64, new short[64 * 64]);
		final CUnit unit = world.unit(START, START, 0f, speed, 16f, 0.6f, 1.05f);
		unit.setPathingDisabled(!pathing);
		world.order(unit, new AbilityPointTarget(START + way, START));
		for (int i = 0; (i < 200) && world.isWalking(unit); i++) {
			world.step();
		}
		assertFalse(world.isWalking(unit));
		assertEquals(START, unit.getY(), 0.01f);
		return unit.getX() - START;
	}

	@Test
	void aMoveEndsAtTheFirstWholeStepWithinReachOfThePoint() throws IOException {
		assertEquals(267.3f, walked(270, 275.04f, false), 0.01f);
		assertEquals(534.6f, walked(270, 550.07f, false), 0.01f);
		assertEquals(285.0f, walked(190, 300f, true), 0.01f);
		assertEquals(291.6f, walked(270, 300f, true), 0.01f);
	}
}
