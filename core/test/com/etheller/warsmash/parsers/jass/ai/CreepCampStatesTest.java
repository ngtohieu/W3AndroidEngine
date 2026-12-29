package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.run;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Camps whose creeps are given away, killed in their sleep, brought back, or cannot get home. */
class CreepCampStatesTest {
	static final int SECOND = ComputerPlayersEnduranceTest.SECOND;
	static final int CREEPS = 12;
	static final int DAY = 12;
	static final int NIGHT = 0;
	/** How far from its spot a creep that lost its target stops. */
	private static final float HOME = 50;

	static CSimulation newGame(final float timeOfDay) throws Exception {
		return newGame(timeOfDay, "", "");
	}

	static CSimulation newGame(final float timeOfDay, final String moreUnits, final String abilities) throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0, ComputerPlayersEnduranceTest.units()
				+ creep("crp1") + moreUnits, "", "", abilities, new CPathingTextures(null));
		game.setGlobalScope(new JassProgram().getGlobalScope());
		final Object constants = game.getGameplayConstants();
		TestObjects.set(constants, "guardDistance", 1000f);
		TestObjects.set(constants, "maxGuardDistance", 1800f);
		TestObjects.set(constants, "guardReturnTime", 5f);
		game.setGameTimeOfDay(timeOfDay);
		game.setTimeOfDaySuspended(true);
		return game;
	}

	static String creep(final String id) {
		return ComputerPlayersEnduranceTest.unit(id, 400, 270, 31, 14, 90, 1.35f, false) + "canSleep=1\n";
	}

	static void hit(final CSimulation game, final CUnit source, final CUnit target, final float damage) {
		target.damage(game, source, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null,
				damage, 0);
	}

	static Object aggro(final CUnit unit, final String field) {
		return TestObjects.get(TestObjects.get(unit, "aggro"), field);
	}

	static double fromHome(final CUnit creep) {
		return Math.hypot(creep.getX() - creep.getGuardX(), creep.getY() - creep.getGuardY());
	}

	/** A creep some 400 from its spot, on its way back from a target that is gone. */
	private static CUnit onItsWayBack(final CSimulation game) {
		final CUnit creep = unit(game, "crp1", CREEPS, 3000, 3000);
		run(game, 5);
		final CUnit enemy = unit(game, "ha01", 0, 3900, 3000);
		hit(game, enemy, creep, 5);
		run(game, 2 * SECOND);
		game.removeUnit(enemy);
		run(game, 12);
		assertTrue(fromHome(creep) > 300);
		return creep;
	}

	@Test
	void aLeaderGivenAwayLeavesTheCampToTheNext() throws Exception {
		final CSimulation game = newGame(DAY);
		final CUnit leader = unit(game, "crp1", CREEPS, 3000, 3000);
		final CUnit mate = unit(game, "crp1", CREEPS, 3150, 3000);
		leader.changeOwner(game, 0, true);
		final CUnit added = unit(game, "crp1", CREEPS, 3300, 3000);
		assertSame(aggro(mate, "creepCamp"), aggro(added, "creepCamp"));
		assertNotSame(aggro(mate, "creepCamp"), aggro(leader, "creepCamp"));
	}

	@Test
	void aUnitGivenToTheCreepsIsCalledByTheCamp() throws Exception {
		final CSimulation game = newGame(DAY);
		final CUnit creep = unit(game, "crp1", CREEPS, 3000, 3000);
		final CUnit given = unit(game, "crp1", 0, 3000, 3550);
		given.changeOwner(game, CREEPS, true);
		assertSame(aggro(creep, "creepCamp"), aggro(given, "creepCamp"));
		given.changeOwner(game, 0, true);
		given.changeOwner(game, CREEPS, true);
		assertSame(aggro(creep, "creepCamp"), aggro(given, "creepCamp"));
		assertEquals(2, ((java.util.List<?>) TestObjects.get(aggro(creep, "creepCamp"), "members")).size());
	}

	@Test
	void aCreepBroughtBackIsInItsCampAgain() throws Exception {
		final CSimulation game = newGame(DAY);
		final CUnit creep = unit(game, "crp1", CREEPS, 3000, 3000);
		final CUnit mate = unit(game, "crp1", CREEPS, 3000, 3550);
		run(game, 1);
		creep.kill(game);
		// Its place in the camp is given up when the camp is next looked through.
		unit(game, "crp1", CREEPS, 3150, 3300);
		run(game, 10);
		creep.resurrect(game);
		final Object camp = aggro(mate, "creepCamp");
		assertSame(camp, aggro(creep, "creepCamp"));
		assertTrue(((java.util.List<?>) TestObjects.get(camp, "members")).contains(creep));
	}

	@Test
	void aCreepKilledInItsSleepSleepsNoMoreAndFightsAgainWhenBroughtBack() throws Exception {
		final CSimulation game = newGame(NIGHT);
		final CUnit creep = unit(game, "crp1", CREEPS, 3000, 3000);
		run(game, SECOND);
		assertTrue(creep.isNaturallyAsleep());
		creep.kill(game);
		assertFalse(creep.isNaturallyAsleep());
		assertSame(null, TestObjects.get(TestObjects.get(creep, "acquisition"), "naturalSleepEffect"));
		run(game, SECOND);
		game.setGameTimeOfDay(DAY);
		creep.resurrect(game);
		for (int fight = 0; fight < 2; fight++) {
			final CUnit enemy = unit(game, "ha01", 0, 3300, 3000);
			enemy.setLife(game, 5);
			run(game, 10 * SECOND);
			assertTrue(enemy.isDead(), "fight " + fight);
			assertTrue(fromHome(creep) < HOME, "fight " + fight);
		}
	}

	@Test
	void aRaisedCreepObeysItsNewOwnerAndDoesNotSleep() throws Exception {
		final CSimulation game = newGame(DAY);
		final CUnit creep = unit(game, "crp1", CREEPS, 3000, 3000);
		run(game, 5);
		creep.kill(game);
		run(game, SECOND);
		// As Animate Dead does.
		creep.resurrectAsAnimatedCorpse(game);
		creep.setPlayerIndex(game, 0, true);
		game.setGameTimeOfDay(NIGHT);
		run(game, SECOND);
		assertFalse(creep.isGuarding());
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void aSleeperWithoutAGuardPositionWakesAtDaybreak() throws Exception {
		final CSimulation game = newGame(NIGHT);
		final CUnit creep = unit(game, "crp1", CREEPS, 3000, 3000);
		run(game, SECOND);
		creep.removeGuardPosition();
		run(game, SECOND);
		game.setGameTimeOfDay(DAY);
		run(game, 1);
		assertFalse(creep.isNaturallyAsleep());
		game.setGameTimeOfDay(NIGHT);
		run(game, SECOND);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void aCreepThatLosesItsGuardPositionOnItsWayBackTakesUpAPost() throws Exception {
		final CSimulation game = newGame(DAY);
		final CUnit creep = onItsWayBack(game);
		creep.removeGuardPosition();
		run(game, 5 * SECOND);
		assertEquals(0, aggro(creep, "guardReturn"));
		assertEquals(true, aggro(creep, "postSet"));
	}

	@Test
	void aCreepHeldOnItsWayBackGoesOnAfterwards() throws Exception {
		for (final StateModBuffType held : new StateModBuffType[] { StateModBuffType.STUN, StateModBuffType.SLEEPING,
				StateModBuffType.SNARED }) {
			final CSimulation game = newGame(DAY);
			final CUnit creep = onItsWayBack(game);
			final StateModBuff buff = new StateModBuff(held, 1);
			creep.addStateModBuff(buff);
			creep.computeUnitState(game, held);
			run(game, 3);
			final double heldAt = fromHome(creep);
			run(game, 3 * SECOND);
			assertEquals(heldAt, fromHome(creep), 0.01, held.name());
			creep.removeStateModBuff(buff);
			creep.computeUnitState(game, held);
			run(game, 5 * SECOND);
			assertTrue(fromHome(creep) < HOME, held + " " + fromHome(creep));
		}
	}

	@Test
	void aPausedCreepGoesOnAfterwards() throws Exception {
		final CSimulation game = newGame(DAY);
		final CUnit creep = onItsWayBack(game);
		creep.setPaused(true, game);
		run(game, 3 * SECOND);
		creep.setPaused(false, game);
		run(game, 5 * SECOND);
		assertTrue(fromHome(creep) < HOME);
	}

	/** The way is walked once and not begun again and again. */
	@Test
	void aCreepWhoseWayBackIsBlockedForGoodStaysWhereItGot() throws Exception {
		for (final boolean spotTaken : new boolean[] { false, true }) {
			final CSimulation game = newGame(DAY);
			final CUnit creep = onItsWayBack(game);
			for (float y = spotTaken ? 2850 : 0; y <= (spotTaken ? 3150 : ComputerPlayersEnduranceTest.SIZE); y += 32) {
				for (float x = spotTaken ? 2900 : 3150; x < (spotTaken ? 3150 : 3250); x += 32) {
					game.getPathingGrid().setTerrainFlag(x, y, PathingGrid.PathingFlags.UNWALKABLE, true);
				}
			}
			run(game, 10 * SECOND);
			final int moves = creep.getMoveBehavior().getResetCount();
			final float x = creep.getX();
			run(game, 30 * SECOND);
			assertEquals(moves, creep.getMoveBehavior().getResetCount());
			assertEquals(x, creep.getX());
			assertNotEquals(0, fromHome(creep), 60);
			final CUnit enemy = unit(game, "ha01", 0, creep.getX() + 300, creep.getY());
			enemy.setLife(game, 5);
			run(game, 10 * SECOND);
			assertTrue(enemy.isDead());
		}
	}
}
