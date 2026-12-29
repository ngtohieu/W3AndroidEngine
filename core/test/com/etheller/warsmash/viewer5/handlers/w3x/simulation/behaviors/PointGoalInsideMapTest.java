package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A unit ordered to a point at the edge of the map or beyond it walks to a point inside. */
class PointGoalInsideMapTest {
	@Test
	void aMoveToThePointAtTheEdgeStopsShortOfIt() throws Exception {
		final short[] pathing = new short[32 * 32];
		Arrays.fill(pathing, (short) 0);
		final WalkingWorld world = new WalkingWorld(32, pathing);
		final CUnit unit = world.unit(512, 512, 0, 270, 16, 0.6f, 1f);
		new CAbilityMove(1).begin(world.simulation, unit, 0, OrderIds.move, false, new AbilityPointTarget(0, 2000));
		final CBehaviorMove move = unit.getMoveBehavior();
		assertEquals(128f, move.getPointGoal().x, 0f);
		assertEquals(896f, move.getPointGoal().y, 0f);
	}
}
