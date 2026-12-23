package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** How near a passenger walks to its shore point while the ship is under way: 500 and its own collision. */
class BoardWaitDistanceTest {
	private static boolean stands(final float distance, final float collisionSize, final boolean transportMoving)
			throws ReflectiveOperationException {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", collisionSize);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		final CBehaviorBoard board = new CBehaviorBoard(unit);
		TestObjects.set(board, "walkPoint", new AbilityPointTarget(distance, 0));
		TestObjects.set(board, "plannedWhileTransportMoving", transportMoving);
		final Method atEnd = CBehaviorBoard.class.getDeclaredMethod("isAtWalkEnd");
		atEnd.setAccessible(true);
		return (Boolean) atEnd.invoke(board);
	}

	@Test
	void waitsWithinFiveHundredOfItsEdge() throws ReflectiveOperationException {
		assertEquals(true, stands(480, 16, true));
		assertEquals(true, stands(516, 16, true));
		assertEquals(false, stands(517, 16, true));
		assertEquals(false, stands(700, 16, true));
		assertEquals(true, stands(508, 8, true));
		assertEquals(false, stands(509, 8, true));
		assertEquals(true, stands(548, 48, true));
	}

	@Test
	void walksUpToATransportThatStands() throws ReflectiveOperationException {
		assertEquals(false, stands(480, 16, false));
		assertEquals(false, stands(17, 16, false));
		assertEquals(true, stands(16, 16, false));
	}
}
