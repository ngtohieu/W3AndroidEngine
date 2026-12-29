package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.id;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.integer;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.orderOf;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.run;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.settled;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEconomyTest.orders;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.Script;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEconomyTest.Match;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/**
 * A computer player whose units, town or friends change under its hands, by triggers or by the fortunes of war.
 */
class ComputerPlayerSituationsTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;
	/** A player without a script whose units nobody fights. */
	private static final int NOBODY = 15;

	private static void give(final CSimulation game, final CUnit unit, final int player) {
		unit.changeOwner(game, player, true);
	}

	@Test
	void theCaptainLeavesUnitsGivenAwayInTheSameStepAlone() throws Exception {
		final Script script = settled(4);
		script.call("SetAmphibious");
		for (final String command : new String[] { "TeleportCaptain", "CaptainAttack", "CaptainGoHome" }) {
			script.call("InitAssault");
			script.call("AddAssault", integer(4), id("ha01"));
			final CUnit given = script.ai.attackCaptain.getMembers().get(0);
			give(script.game, given, 1);
			final float x = given.getX();
			if ("CaptainGoHome".equals(command)) {
				script.call(command);
			}
			else {
				script.call(command, RealJassValue.of(2200), RealJassValue.of(1000));
			}
			assertEquals("none", orderOf(given), command);
			assertEquals(x, given.getX(), 0f, command);
			run(script.game, SECOND);
		}
		final CUnit given = script.ai.attackCaptain.getMembers().get(0);
		give(script.game, given, 1);
		assertFalse(script.isTrue("AddAssault", integer(1), id("ha01")), "one given away does not count");
	}

	@Test
	void withPathingDisabledNoWaterKeepsTheCaptainFromATarget() throws Exception {
		final Script script = settled(4);
		assertFalse(script.ai.amphibious);
		script.call("DisablePathing");
		assertTrue(script.ai.amphibious);
	}

	@Test
	void aZeppelinGivenAwayCarriesNoWave() throws Exception {
		final Script script = settled(4);
		final CUnit ship = unit(script.game, "ship", 0, 1700, 1300);
		run(script.game, 5 * SECOND);
		script.call("InitAssault");
		script.call("AddAssault", integer(4), id("ha01"));
		script.call("LoadZepWave", integer(4000), integer(4000));
		assertEquals(1, script.ai.zepWaves.size());
		give(script.game, ship, 1);
		run(script.game, SECOND);
		assertEquals("none", orderOf(ship));
		assertTrue(script.ai.zepWaves.isEmpty());
	}

	@Test
	void aPassengerGivenAwayIsNotTakenAboard() throws Exception {
		final Script script = settled(2);
		final CUnit ship = unit(script.game, "ship", 0, 1700, 1300);
		run(script.game, 5 * SECOND);
		script.call("InitAssault");
		script.call("AddAssault", integer(2), id("ha01"));
		final CUnit given = script.ai.attackCaptain.getMembers().get(0);
		final CUnit kept = script.ai.attackCaptain.getMembers().get(1);
		script.call("LoadZepWave", integer(3500), integer(1300));
		give(script.game, given, 1);
		boolean aboard = false;
		for (int i = 0; i < (20 * SECOND); i++) {
			script.game.update();
			assertFalse(ship.getCargoData().contains(given));
			aboard |= ship.getCargoData().contains(kept);
		}
		assertTrue(aboard);
		assertTrue(script.ai.zepWaves.isEmpty());
	}

	@Test
	void aBuilderGivenAwayHoldsUpNoOtherBuilding() throws Exception {
		final Script script = settled(0);
		script.game.getPlayer(0).setGold(5000);
		script.game.getPlayer(0).setLumber(5000);
		assertTrue(script.isTrue("SetProduce", integer(1), id("farm"), integer(-1)));
		final CUnit builder = script.ai.buildJobs.get(0).getWorker();
		assertFalse(script.isTrue("SetProduce", integer(1), id("barr"), integer(-1)), "one builder at a time");
		give(script.game, builder, 1);
		run(script.game, SECOND);
		assertEquals(0, script.count("GetUnitCount", id("farm")));
		assertTrue(script.isTrue("SetProduce", integer(1), id("barr"), integer(-1)));
	}

	@Test
	void theSameHarvestCallOverAndOverIsKeptOnce() throws Exception {
		final Script script = settled(0);
		for (int i = 0; i < 1000; i++) {
			script.call("HarvestGold", integer(0), integer(2));
		}
		assertEquals(1, script.ai.harvestRequests.size());
		run(script.game, 2 * SECOND);
		assertEquals(5, script.ai.harvestJobs.size());
	}

	/**
	 * Ten minutes of calls for gold and wood in turns that are never cleared, beside a match in which every one of them
	 * is kept as well: every unit has the same place and order in every step.
	 */
	@Test
	void harvestCallsInTurnsAreKeptOnceAndSendTheSameWorkers() throws Exception {
		final Script script = settled(0);
		final Script every = settled(0);
		final int[][] calls = { { 0, 0, 1 }, { 1, 0, 2 }, { 0, 1, 1 }, { 0, 0, 2 }, { 1, 0, 1 }, { 1, 3, 1 } };
		int made = 0;
		for (int step = 0; step < (600 * SECOND); step++) {
			if (((step % 100) == 0) || ((step % 100) == 3)) {
				for (int i = 0; i < 100; i++) {
					final int[] call = calls[made++ % calls.length];
					AIHarvest.harvest(script.ai, call[0], call[1], call[2]);
					AIHarvest.harvest(every.ai, call[0], call[1], call[2]);
					every.ai.harvestRequests.add(call.clone());
				}
			}
			if ((step % (60 * SECOND)) == 50) {
				for (final Script side : new Script[] { script, every }) {
					unit(side.game, "work", 0, 1000, 1700);
					if (step > (300 * SECOND)) {
						ComputerPlayerNativesTest.first(side.game, "work", 0).setLife(side.game, 0);
					}
				}
			}
			script.game.update();
			every.game.update();
			assertEquals(ComputerPlayersSaveTest.unitsOf(every.game), ComputerPlayersSaveTest.unitsOf(script.game),
					"step " + step);
		}
		assertTrue(every.ai.harvestRequests.size() >= 24000, every.ai.harvestRequests.size() + " calls kept");
		assertEquals(4, script.ai.harvestRequests.size(), "one for each job");
	}

	@Test
	void aWorkerWithALoadWaitsForAHallAndThenBringsItHome() throws Exception {
		final Script script = settled(0);
		ComputerPlayerNativesTest.first(script.game, "hall", 0).setLife(script.game, 0);
		ComputerPlayerNativesTest.loseEverything(script.game, 0, false);
		run(script.game, SECOND);
		final CUnit worker = unit(script.game, "work", 0, 1000, 1700);
		final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
		harvest.setCarriedResources(ResourceType.GOLD, 10);
		for (int i = 0; i < (20 * SECOND); i++) {
			if ((i % (2 * SECOND)) == 0) {
				script.call("ClearHarvestAI");
				script.call("HarvestGold", integer(0), integer(5));
			}
			script.game.update();
			assertEquals("none", orderOf(worker), "step " + i);
		}
		assertEquals(10, harvest.getCarriedResourceAmount());
		final int gold = script.game.getPlayer(0).getGold();
		unit(script.game, "hall", 0, 1200, 1200);
		// The script asks no more: the job it has is enough.
		run(script.game, 20 * SECOND);
		assertTrue(script.game.getPlayer(0).getGold() > gold);
	}

	interface Event {
		void happen(Match match);
	}

	/**
	 * Two and a half minutes into a match something happens to player 0, and both scripts go on as before for as long again: no
	 * order over and over, no list that keeps what is gone, and nobody orders what went to a player without a script.
	 */
	private static Match after(final String name, final Event event) throws Exception {
		final Match match = new Match(0, true);
		for (int player = 0; player < 2; player++) {
			match.game.getPlayer(player).setSlotState(CPlayerSlotState.PLAYING);
		}
		match.play(150);
		match.findings.clear();
		match.newStarts = false;
		event.happen(match);
		for (int i = 0; i < (150 * SECOND); i++) {
			match.step();
			for (final CUnit unit : match.game.getUnits()) {
				if ((unit.getPlayerIndex() == NOBODY) && !unit.isBuilding() && !unit.isDead()) {
					assertEquals("none", orderOf(unit), name + ", " + unit.getTypeId());
				}
			}
			if ((match.game.getGameTurnTick() % (30 * SECOND)) == 0) {
				match.watchOrders(match.sides[0]);
				match.watchOrders(match.sides[1]);
			}
		}
		for (int player = 0; player < 2; player++) {
			// The units and orders of the last wave stay until the next one sets out.
			match.watchLists(match.sides[player], 5);
			assertEquals(0, TestObjects.get(match.scripts[player], "errors"), name);
		}
		assertEquals(Collections.emptyList(), match.findings, name);
		return match;
	}

	static List<CUnit> unitsOf(final Match match, final int player) {
		final List<CUnit> units = new ArrayList<>();
		for (final CUnit unit : match.game.getUnits()) {
			if ((unit.getPlayerIndex() == player) && !unit.isDead()) {
				units.add(unit);
			}
		}
		return units;
	}

	/** One inside a mine comes out with its load and goes on with that by itself, whoever owns it. */
	static void giveAway(final Match match, final CUnit unit) {
		if (unit.isHidden()) {
			unit.setLife(match.game, 0);
		}
		else {
			give(match.game, unit, NOBODY);
		}
	}

	static void ally(final Match match, final CAllianceType... types) {
		for (final CAllianceType type : types) {
			match.game.getPlayer(0).setAlliance(1, type, true);
			match.game.getPlayer(1).setAlliance(0, type, true);
		}
	}

	@Test
	void alliesLeaveEachOtherAlone() throws Exception {
		final Match match = after("allied", (it) -> ally(it, CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
				CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_VISION));
		assertTrue(match.sides[0].ai.getEnemyBase() == null);
	}

	@Test
	void sharedControlIsNotUsedOnTheAllysUnits() throws Exception {
		after("with shared control", (it) -> {
			ally(it, CAllianceType.PASSIVE, CAllianceType.SHARED_VISION, CAllianceType.SHARED_CONTROL,
					CAllianceType.SHARED_ADVANCED_CONTROL);
			it.game.getPlayer(0).setAlliance(NOBODY, CAllianceType.SHARED_CONTROL, true);
			it.game.getPlayer(NOBODY).setAlliance(0, CAllianceType.SHARED_CONTROL, true);
			for (final CUnit unit : unitsOf(it, 0).subList(0, 6)) {
				if (!unit.isBuilding()) {
					giveAway(it, unit);
				}
			}
		});
	}

	@Test
	void theLastHallIsLost() throws Exception {
		after("without a hall", (it) -> {
			for (final CUnit unit : unitsOf(it, 0)) {
				if (unit.isBuilding()) {
					unit.setLife(it.game, 0);
				}
			}
			it.game.getPlayer(0).setGold(0);
		});
	}

	@Test
	void allWorkersAreLost() throws Exception {
		after("without workers", (it) -> {
			for (final CUnit unit : unitsOf(it, 0)) {
				if (AIUnits.isWorkerType(unit)) {
					unit.setLife(it.game, 0);
				}
			}
			it.game.getPlayer(0).setGold(0);
		});
	}

	@Test
	void aDefeatedPlayerIsDone() throws Exception {
		final Match match = after("defeated", (it) -> {
			for (final CUnit unit : unitsOf(it, 0)) {
				if (unit.isBuilding()) {
					unit.setLife(it.game, 0);
				}
				else {
					giveAway(it, unit);
				}
			}
			it.game.getPlayer(0).setSlotState(CPlayerSlotState.LEFT);
		});
		assertEquals(0, unitsOf(match, 0).size());
	}

	@Test
	void unitsComeAndGoByTriggers() throws Exception {
		after("with units given and taken", (it) -> {
			for (final CUnit unit : unitsOf(it, 0)) {
				if ((unit.getHandleId() % 2) == 0) {
					giveAway(it, unit);
				}
				else if ((unit.getHandleId() % 5) == 0) {
					it.game.removeUnit(unit);
				}
			}
			for (int i = 0; i < 4; i++) {
				give(it.game, unit(it.game, "hb01", 1, 4000, 4000 + (i * 100)), 0);
				unit(it.game, "work", 0, 1000, 1600 + (i * 60));
			}
		});
	}

	@Test
	void aWorkerThatIsShutInIsNotSentOverAndOver() throws Exception {
		final Match match = new Match(0, false);
		final CUnit worker = match.game.createUnitSimple(War3ID.fromString("work"), 0, 992, 2016, 270);
		for (int i = 0; i < 9; i++) {
			if (i != 4) {
				unit(match.game, "farm", NOBODY, 864 + ((i % 3) * 128), 1888 + ((i / 3) * 128));
			}
		}
		match.sides[0].ai.createCaptains();
		for (int i = 0; i < 60; i++) {
			if ((i % 2) == 0) {
				match.sides[0].ai.clearHarvestAI();
				match.sides[0].ai.harvestWood(0, 20);
			}
			run(match.game, SECOND);
		}
		assertTrue(worker.distance(992, 2016) < 128, "still shut in");
		assertTrue(orders(match, match.sides[0], "work " + worker.getHandleId() + " ") <= 6);
	}

	/** A script that stops time for a moment, on whose units nothing else works meanwhile. */
	@Test
	void anArmyAScriptPausedOnItsWayGoesOnToItsCamp() throws Exception {
		final ComputerPlayersEnduranceTest.Match match = new ComputerPlayersEnduranceTest.Match(0, 0, 1);
		final CSimulation game = match.game;
		final AIController ai = match.sides[0].ai;
		for (int i = 0; i < 4; i++) {
			unit(game, "ha01", 0, 1500 + (i * 80), 1300);
		}
		int neutral = 0;
		while (!game.isNeutralAggressive(neutral)) {
			neutral++;
		}
		final CUnit creep = unit(game, "oa01", neutral, 5500, 1300);
		run(game, 2 * SECOND);
		ai.createCaptains();
		ai.initAssault();
		ai.addAssault(4, War3ID.fromString("ha01").getValue());
		run(game, 2 * SECOND);
		ai.attackMoveKill(creep);
		run(game, 4 * SECOND);
		final List<CUnit> army = new ArrayList<>(ai.attackCaptain.getMembers());
		assertEquals(4, army.size());
		army.forEach(unit -> unit.pauseByScript(true, game));
		run(game, 10 * SECOND);
		army.forEach(unit -> unit.pauseByScript(false, game));
		assertTrue(ai.attackCaptain.hasGoal());
		assertNotNull(AIMapKnowledge.getCreepCamp(ai, 0, 99, true));
		run(game, 60 * SECOND);
		assertTrue(creep.isDead());
	}
}
