package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.PointKind;
import com.etheller.warsmash.input.touch.TapOrders;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** With the Hero Arena controls a hero gets through a Way Gate, by the stick and by a tap. */
class ArenaStickGateTest {
	private static final int CELLS = 128;
	private static final float WEST = 1000;
	private static final float EAST = 1500;
	private static final float Y = 1000;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final List<CUnit> units = new ArrayList<>();
	private final Map<Integer, CUnit> byHandle = new HashMap<>();
	private final ArenaStickGate stick = new ArenaStickGate();
	private CUnit west;
	private CUnit east;

	/** Two gates that lead to each other, 500 apart. */
	@BeforeEach
	void makeGates() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "handleIdToUnit", this.byHandle);
		this.west = gate(WEST, EAST);
		this.east = gate(EAST, WEST);
	}

	private CUnit unit(final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "movementType", PathingGrid.MovementType.FOOT);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "handleId", this.units.size() + 1);
		TestObjects.set(unit, "abilities", new ArrayList<>());
		TestObjects.set(unit, "life", 100f);
		put(unit, x);
		this.units.add(unit);
		this.byHandle.put(unit.getHandleId(), unit);
		return unit;
	}

	private CUnit gate(final float x, final float toX) {
		final CUnit gate = unit(x);
		final CAbilityWayGate ability = new CAbilityWayGate(100 + this.units.size(), War3ID.fromString("Awrp"));
		TestObjects.set(ability, "teleportAreaWidth", 128f);
		TestObjects.set(ability, "teleportAreaHeight", 128f);
		ability.setDestination(new AbilityPointTarget(toX, Y));
		ability.setGateEnabled(true);
		TestObjects.set(gate, "abilities", new ArrayList<>(Collections.singletonList(ability)));
		return gate;
	}

	private static void put(final CUnit unit, final float x) {
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", Y);
	}

	private int[] lean(final float dx, final CUnit... walkers) {
		final int[] handles = new int[walkers.length];
		for (int i = 0; i < handles.length; i++) {
			handles[i] = walkers[i].getHandleId();
		}
		return this.stick.ahead(this.game, handles, handles.length, dx, 0);
	}

	/** The order is given again several times on the way to the gate, and a point order in between gives the gate up. */
	@Test
	void aGateWithItsExitCloseByIsNamedUntilTheUnitIsThrough() {
		final CUnit hero = unit(WEST - 240);
		for (float x = WEST - 240; x < (WEST - 60); x += 90) {
			put(hero, x);
			assertArrayEquals(new int[] { this.west.getHandleId() }, lean(1, hero), "at " + x);
		}
		put(hero, EAST);
		assertArrayEquals(new int[] { 0 }, lean(1, hero), "not straight back");
		assertArrayEquals(new int[] { 0 }, lean(-1, hero), "nor when it turns round");
		this.stick.release();
		assertArrayEquals(new int[] { this.east.getHandleId() }, lean(-1, hero), "but after the stick was let go");
	}

	/** Come from the side of the exit, the unit is nearer to that than to the gate at first. */
	@Test
	void aGateIsNamedAlsoFromTheSideOfItsExit() {
		final CUnit hero = unit(WEST + 260);
		for (float x = WEST + 260; x > (WEST + 60); x -= 90) {
			put(hero, x);
			assertArrayEquals(new int[] { this.west.getHandleId() }, lean(-1, hero), "at " + x);
		}
	}

	@Test
	void ofSeveralUnitsEachGoesThroughInItsOwnTime() {
		final CUnit first = unit(WEST - 100);
		final CUnit second = unit(WEST - 240);
		final int gate = this.west.getHandleId();
		assertArrayEquals(new int[] { gate, gate }, lean(1, first, second));
		put(first, EAST);
		put(second, WEST - 140);
		assertArrayEquals(new int[] { 0, gate }, lean(1, first, second), "the second is not left behind");
		put(first, EAST + 100);
		put(second, EAST);
		assertArrayEquals(new int[] { 0, 0 }, lean(1, first, second));
	}

	@Test
	void aLeanIntoAGateCloseByTakesIt() {
		assertTrue(ArenaStickGate.leansInto(1, 0, 150, 40, 64));
		assertTrue(ArenaStickGate.leansInto(0, -3, 0, -260, 64));
		assertFalse(ArenaStickGate.leansInto(1, 0, 400, 0, 64), "far ahead");
		assertFalse(ArenaStickGate.leansInto(1, 0, -100, 0, 64), "behind");
		assertFalse(ArenaStickGate.leansInto(1, 0, 150, 200, 64), "beside");
		assertFalse(ArenaStickGate.leansInto(0, 0, 10, 0, 64), "no lean");
	}

	@Test
	void aTapOnAGateOrdersThroughIt() {
		assertEquals(TapOrders.Action.SMART,
				TapOrders.chooseArena(PointKind.OTHER, false, TapOrders.MOVABLE, true));
		assertEquals(TapOrders.Action.HERO_SMART, TapOrders.chooseArena(PointKind.OTHER, false, 0, true));
		assertEquals(TapOrders.Action.SELECT,
				TapOrders.chooseArena(PointKind.OTHER, false, TapOrders.MOVABLE, false));
	}
}
