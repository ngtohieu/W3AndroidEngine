package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** The camps the computer player sees for creeps placed along a line, named A, B, C... in the order of placing. */
class CreepCampMakingTest {
	private static final int NEUTRAL_AGGRESSIVE = 24;

	private static final class Creep extends CUnit {
		Creep() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public boolean isInvulnerable() {
			return false;
		}

		@Override
		public boolean isGuarding() {
			return false;
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private final List<CUnit> units = new ArrayList<>();

	@BeforeEach
	void makeGame() {
		TestObjects.set(this.game, "units", this.units);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 28; i++) {
			players.add(TestObjects.allocate(CPlayer.class));
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.ai, "simulation", this.game);
	}

	private String campsAt(final float... places) {
		this.units.clear();
		for (final float x : places) {
			final CUnitType type = TestObjects.allocate(CUnitType.class);
			TestObjects.set(type, "typeId", War3ID.fromString("nogr"));
			TestObjects.set(type, "movementType", MovementType.FOOT);
			final Creep creep = TestObjects.allocate(Creep.class);
			TestObjects.set(creep, "unitType", type);
			TestObjects.set(creep, "life", 100f);
			TestObjects.set(creep, "playerIndex", NEUTRAL_AGGRESSIVE);
			TestObjects.set(creep, "abilities", new ArrayList<CAbility>());
			TestObjects.set(creep, "classifications", java.util.EnumSet.noneOf(CUnitClassification.class));
			TestObjects.set(creep, "x", x);
			this.units.add(creep);
		}
		return camps();
	}

	private String camps() {
		this.ai.campCache = null;
		final StringBuilder names = new StringBuilder();
		for (final AIMapKnowledge.Camp camp : AIMapKnowledge.campsOf(this.ai)) {
			assertEquals(camp.members.get(0), camp.first);
			for (final CUnit member : camp.members) {
				names.append((char) ('A' + this.units.indexOf(member)));
			}
			names.append(' ');
		}
		return names.toString().trim();
	}

	@Test
	void aCreepJoinsByItsDistanceFromTheFirstOne() {
		assertEquals("AB C", campsAt(0, 700, 1400));
	}

	@Test
	void theDistanceIsUnderTwentySixCells() {
		assertEquals("AB", campsAt(0, 831));
		assertEquals("A B", campsAt(0, 832));
		assertEquals("A B", campsAt(0, 833));
	}

	@Test
	void aCreepBetweenTwoCampsJoinsOneAndDoesNotLinkThem() {
		assertEquals("AC B", campsAt(0, 1000, 450));
		assertEquals("A BC", campsAt(0, 1000, 550));
		assertEquals("AC B", campsAt(0, 1000, 500), "the earlier one of two as near");
	}

	@Test
	void aCampHoldsTwelve() {
		assertEquals("ABCDEFGHIJKL M", campsAt(new float[13]));
	}
}
