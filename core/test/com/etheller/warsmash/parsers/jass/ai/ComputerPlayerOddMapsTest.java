package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEconomyTest.Match;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Maps on which a computer player cannot have what its script asks for. The script goes on, no unit gets the same order
 * over and over, and the computer player's own step stays as cheap as in any match. With -Dendurance.oddMaps=300 the
 * matches are that many seconds long and a line for each is printed.
 */
class ComputerPlayerOddMapsTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;
	/** The town is at 1200, 1200. */
	private static final int TOWN_CELL = 1200 / 32;
	private static final short SHUT = PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE;

	private interface Change {
		void make(Match match);
	}

	private static void allowNone(final Match match, final String... types) {
		for (final String type : types) {
			match.game.getPlayer(0).setTechtreeMaxAllowed(War3ID.fromString(type), 0);
		}
	}

	private static List<CUnit> unitsOf(final Match match, final String type) {
		final List<CUnit> units = new ArrayList<>();
		for (final CUnit unit : match.game.getUnits()) {
			if (unit.getTypeId().toString().equals(type) && !unit.isDead()
					&& ((unit.getPlayerIndex() == 0) || "mine".equals(type))) {
				units.add(unit);
			}
		}
		return units;
	}

	private static void lose(final Match match, final String type) {
		for (final CUnit unit : unitsOf(match, type)) {
			unit.setLife(match.game, 0);
		}
	}

	private static void removeMines(final Match match) {
		for (final CUnit mine : unitsOf(match, "mine")) {
			match.game.removeUnit(mine);
		}
	}

	/** Shuts the cells from one distance of the town to the other. */
	private static void shut(final Match match, final int from, final int to) {
		for (int y = 0; y < ComputerPlayersEnduranceTest.CELLS; y++) {
			for (int x = 0; x < ComputerPlayersEnduranceTest.CELLS; x++) {
				final double distance = Math.hypot(x - TOWN_CELL, y - TOWN_CELL);
				if ((distance >= from) && (distance < to)) {
					match.game.getPathingGrid().setCellPathing(x, y, SHUT);
				}
			}
		}
	}

	private static void assertGoesOn(final String name, final Change early, final Change late) throws Exception {
		final Match match = new Match(0, false);
		match.newStarts = false;
		match.game.getPlayer(1).setAiScript(null);
		match.game.update();
		early.make(match);
		// Its steps are made here, to be measured apart from the match's.
		match.game.getPlayer(0).setAiScript(null);
		final AIController ai = match.sides[0].ai;
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long id = Thread.currentThread().getId();
		final Integer seconds = Integer.getInteger("endurance.oddMaps");
		final int steps = (seconds == null ? 61 : seconds) * SECOND;
		final int stepsBefore = ai.ticks;
		long time = 0;
		long bytes = 0;
		long matchTime = 0;
		for (int i = 0; i < steps; i++) {
			if (i == (5 * SECOND)) {
				late.make(match);
			}
			match.scriptStep();
			final long start = System.nanoTime();
			match.game.update();
			final long before = threads.getThreadAllocatedBytes(id);
			final long between = System.nanoTime();
			ai.update();
			time += System.nanoTime() - between;
			bytes += threads.getThreadAllocatedBytes(id) - before;
			matchTime += between - start;
			if ((i % (30 * SECOND)) == 0) {
				match.watchOrders(match.sides[0]);
			}
		}
		if (seconds != null) {
			System.out.println("ODDMAP " + name + ": computer player " + (time / steps / 100) / 10f + " us and "
					+ (bytes / steps) + " B a step, the match besides " + (matchTime / steps / 1000) + " us");
		}
		assertEquals(Collections.emptyList(), match.findings, name);
		assertTrue((bytes / steps) < 2000, name + ": " + (bytes / steps) + " B a step");
		assertEquals(steps, ai.ticks - stepsBefore, name);
	}

	@Test
	void withEverythingForComparison() throws Exception {
		assertGoesOn("everything", (match) -> {
		}, (match) -> {
		});
	}

	@Test
	void workersOrHallNotAllowed() throws Exception {
		assertGoesOn("no more workers allowed", (match) -> allowNone(match, "work"), (match) -> lose(match, "work"));
		assertGoesOn("no hall allowed, the hall lost", (match) -> allowNone(match, "hall"), (match) -> lose(match, "hall"));
		assertGoesOn("nothing allowed", (match) -> allowNone(match, "work", "hall", "farm", "barr", "altr", "Hero", "ha01"),
				(match) -> lose(match, "hall"));
	}

	@Test
	void anUpgradeTheWorkersAndTheHallNeedIsNotThere() throws Exception {
		assertGoesOn("requirement never met", (match) -> {
			final List<CUnitTypeRequirement> needs = Collections
					.singletonList(new CUnitTypeRequirement(
							War3ID.fromString("Rnev"), 1));
			for (final String type : new String[] { "work", "hall" }) {
				TestObjects.set(
						match.game.getUnitData().getUnitType(War3ID.fromString(type)), "requirements", needs);
			}
		}, (match) -> lose(match, "hall"));
	}

	@Test
	void noGoldMine() throws Exception {
		assertGoesOn("no mine", ComputerPlayerOddMapsTest::removeMines, (match) -> {
		});
		assertGoesOn("no mine and no trees", (match) -> {
			removeMines(match);
			for (final CDestructable tree : match.game.getDestructables()) {
				tree.setLife(match.game, 0);
			}
		}, (match) -> {
		});
	}

	@Test
	void poorAndWithoutAHall() throws Exception {
		assertGoesOn("without money and hall", (match) -> {
			final CPlayer player = match.game.getPlayer(0);
			player.setGold(0);
			player.setLumber(0);
		}, (match) -> lose(match, "hall"));
	}

	@Test
	void startInWaterOrWalledIn() throws Exception {
		assertGoesOn("in water", (match) -> shut(match, 0, 60), (match) -> {
		});
		assertGoesOn("walled in", (match) -> shut(match, 24, 27), (match) -> {
		});
	}

	/** Units of the start are trained again when they fall; these a computer player can only hire. */
	@Test
	void aHundredFallenUnitsNobodyTrains() throws Exception {
		assertGoesOn("a hundred fallen", (match) -> {
			for (int i = 0; i < 100; i++) {
				ComputerPlayerNativesTest.unit(match.game, "merc", 0, 1700 + ((i % 10) * 70), 1700 + ((i / 10) * 70));
			}
		}, (match) -> lose(match, "merc"));
	}
}
