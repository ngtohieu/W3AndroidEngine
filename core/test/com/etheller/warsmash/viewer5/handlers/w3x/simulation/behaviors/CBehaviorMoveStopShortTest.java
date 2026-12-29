package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.ABBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.testing.TestObjects;

/**
 * A cast on a unit whose way stops short of it, after a few steps only: the last point of that way may be within reach,
 * as the corner of a Sacrificial Pit is for an Acolyte that started a little further out.
 */
class CBehaviorMoveStopShortTest {
	@Test
	void aWayThatEndsWithinReachStartsTheCast() throws IOException, ReflectiveOperationException {
		final WalkingWorld world = new WalkingWorld(64, new short[64 * 64]);
		final CUnit unit = world.unit(512f, 512f, 0f, 270, 16f, 0.6f, 1.05f);
		final CUnit target = world.unit(700f, 512f, 0f, 270, 16f, 0.6f, 1.05f);
		final CBehaviorMove move = unit.getMoveBehavior();
		move.reset(OrderIds.smart, target);
		final CBehavior cast = (CBehavior) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CBehavior.class }, (proxy, method, args) -> null);
		final Object ranged = Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CRangedBehavior.class, ABBehavior.class },
				(proxy, method, args) -> method.getName().startsWith("isWithinRange") ? (Object) Boolean.TRUE
						: method.getName().equals("update") ? cast : null);
		TestObjects.set(move, "rangedBehavior", ranged);

		final Method end = CBehaviorMove.class.getDeclaredMethod("endOfPartialPath", CSimulation.class,
				PathingGrid.MovementType.class, float.class);
		end.setAccessible(true);
		assertSame(cast, end.invoke(move, TestObjects.get(world, "simulation"), PathingGrid.MovementType.FOOT, 16f));
	}
}
