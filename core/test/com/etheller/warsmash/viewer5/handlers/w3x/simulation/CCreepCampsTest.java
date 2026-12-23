package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** How the camps of the computer players' creeps change while the game goes on. */
class CCreepCampsTest {
	private static final int CREEPS = 1;

	static final class TestSimulation extends CSimulation {
		TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public boolean isNeutralAggressive(final int playerIndex) {
			return playerIndex == CREEPS;
		}
	}

	private TestSimulation game;
	private final List<CUnit> made = new ArrayList<>();

	@BeforeEach
	void setUp() {
		this.game = TestObjects.allocate(TestSimulation.class);
		TestObjects.set(this.game, "creepCamps", new CCreepCamps());
		this.made.clear();
	}

	private CUnit make(final float x) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "playerIndex", CREEPS);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(unit, "x", x);
		this.made.add(unit);
		this.game.joinCreepCamps(unit);
		return unit;
	}

	private void give(final CUnit unit, final int playerIndex) {
		this.game.leaveCreepCamps(unit);
		TestObjects.set(unit, "playerIndex", playerIndex);
		this.game.joinCreepCamps(unit);
	}

	private String camps() {
		final StringBuilder names = new StringBuilder();
		for (int i = 0; i < this.game.creepCamps().size(); i++) {
			for (final CUnit member : this.game.creepCamps().living(this.game, i)) {
				names.append((char) ('A' + this.made.indexOf(member)));
			}
			names.append(' ');
		}
		return names.toString().trim();
	}

	@Test
	void theFirstLivingCreepStandsForTheCamp() {
		final CUnit a = make(0);
		make(700);
		TestObjects.set(a, "life", 0f);
		make(800);
		make(1500);
		assertEquals("BCD", camps());
	}

	@Test
	void theCampIsWhereItsFirstCreepIsNow() {
		final CUnit a = make(0);
		make(100);
		TestObjects.set(a, "x", 2000f);
		make(100);
		make(2100);
		assertEquals("ABD C", camps());
	}

	@Test
	void aDeadCreepKeepsItsPlaceUntilItIsGone() {
		final CUnit a = make(0);
		final CUnit b = make(100);
		TestObjects.set(a, "life", 0f);
		TestObjects.set(a, "life", 50f);
		this.game.joinCreepCamps(a);
		assertEquals("AB", camps());
		TestObjects.set(a, "life", 0f);
		TestObjects.set(a, "removedFromGame", true);
		make(100);
		assertEquals("CB", camps(), "it took the free place");
		TestObjects.set(b, "removedFromGame", true);
		assertEquals("C", camps());
	}

	@Test
	void aCampWithoutALivingCreepTakesNobody() {
		TestObjects.set(make(0), "life", 0f);
		make(10);
		assertEquals("B", camps());
		assertEquals(2, this.game.creepCamps().size());
	}

	@Test
	void aCreepGivenAwayLeavesAndOneGivenJoins() {
		final CUnit a = make(0);
		make(100);
		make(2000);
		give(a, 0);
		assertEquals("B C", camps());
		TestObjects.set(a, "x", 2100f);
		give(a, CREEPS);
		assertEquals("B CA", camps());
	}

	@Test
	void summonedCreepsAreInNoCamp() {
		final CUnit summoned = make(0);
		summoned.addClassification(CUnitClassification.SUMMONED);
		make(10);
		assertEquals("B", camps());
	}

	@Test
	void aSaveWithoutCampsMakesThemFromItsUnits() {
		TestObjects.set(this.game, "creepCamps", new CCreepCamps());
		final List<CUnit> units = new ArrayList<>();
		units.add(make(0));
		units.add(make(700));
		units.add(make(1400));
		TestObjects.set(this.game, "units", units);
		TestObjects.set(this.game, "creepCamps", null);
		assertEquals("AB C", camps());
		make(1500);
		assertEquals("AB CD", camps());
	}
}
