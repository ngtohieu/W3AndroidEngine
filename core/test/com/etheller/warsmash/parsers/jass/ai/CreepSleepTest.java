package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.run;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.CREEPS;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.DAY;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.NIGHT;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.SECOND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** The night sleep of creeps while scripts move the clock, spells and hits strike them, and across a saved game. */
class CreepSleepTest {
	private static List<CUnit> camp(final CSimulation game) {
		final List<CUnit> camp = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			camp.add(unit(game, "crp1", CREEPS, 3000 + (i * 130), 3000));
		}
		return camp;
	}

	private static int asleep(final CSimulation game) {
		int asleep = 0;
		for (final CUnit unit : game.getUnitsIncludingNew()) {
			asleep += unit.isNaturallyAsleep() ? 1 : 0;
		}
		return asleep;
	}

	@Test
	void theCampFollowsTheClockAScriptSets() throws Exception {
		final CSimulation game = CreepCampStatesTest.newGame(DAY);
		camp(game);
		for (int i = 0; i < 3; i++) {
			run(game, 5);
			assertEquals(0, asleep(game));
			game.setGameTimeOfDay(NIGHT);
			run(game, 5);
			assertEquals(4, asleep(game));
			// Frozen at midnight.
			run(game, 20 * SECOND);
			assertEquals(4, asleep(game));
			game.setGameTimeOfDay(DAY);
		}
		game.addFalseTimeOfDay(NIGHT, 0, 5);
		run(game, SECOND);
		assertEquals(4, asleep(game));
		run(game, 5 * SECOND);
		assertEquals(0, asleep(game));
	}

	@Test
	void everyKindOfHitWakes() throws Exception {
		final CSimulation game = CreepCampStatesTest.newGame(NIGHT);
		final CUnit creep = unit(game, "crp1", CREEPS, 3000, 3000);
		final CUnit far = unit(game, "ha01", 0, 3000, 6500);
		run(game, SECOND);
		for (final CAttackType attackType : CAttackType.values()) {
			for (final CDamageType damageType : CDamageType.values()) {
				for (final float damage : new float[] { 0, 1 }) {
					assertTrue(creep.isNaturallyAsleep(), attackType + " " + damageType + " " + damage);
					creep.damage(game, far, new CGenericDamageFlags(true, false), attackType, damageType,
							null, damage, 0);
					assertFalse(creep.isNaturallyAsleep(), attackType + " " + damageType + " " + damage);
					creep.setLife(game, 400);
					far.setHidden(true);
					run(game, 2);
					far.setHidden(false);
				}
			}
		}
	}

	/** Asleep by night and stunned or put to sleep by a spell: the one ends without the other. */
	@Test
	void aSpellsHoldAndTheNightSleepEndByThemselves() throws Exception {
		for (final StateModBuffType held : new StateModBuffType[] { StateModBuffType.STUN, StateModBuffType.SLEEPING }) {
			final CSimulation game = CreepCampStatesTest.newGame(NIGHT);
			final CUnit creep = unit(game, "crp1", CREEPS, 3000, 3000);
			run(game, SECOND);
			final StateModBuff buff = new StateModBuff(held, 1);
			creep.addStateModBuff(buff);
			creep.computeUnitState(game, held);
			run(game, SECOND);
			creep.removeStateModBuff(buff);
			creep.computeUnitState(game, held);
			run(game, 1);
			assertTrue(creep.isNaturallyAsleep() && !creep.isStunnedBySpell());
			creep.addStateModBuff(buff);
			creep.computeUnitState(game, held);
			game.setGameTimeOfDay(DAY);
			run(game, SECOND);
			assertTrue(!creep.isNaturallyAsleep() && creep.isStunnedBySpell());
			creep.removeStateModBuff(buff);
			creep.computeUnitState(game, held);
			final CUnit enemy = unit(game, "ha01", 0, 3300, 3000);
			enemy.setLife(game, 5);
			run(game, 5 * SECOND);
			assertTrue(enemy.isDead());
		}
	}

	@Test
	void oneMemberWakesTheCampAndItSleepsAgain() throws Exception {
		final CSimulation game = CreepCampStatesTest.newGame(NIGHT);
		final List<CUnit> camp = camp(game);
		run(game, SECOND);
		final CUnit enemy = unit(game, "ha01", 0, 3900, 3000);
		enemy.setLife(game, 5);
		CreepCampStatesTest.hit(game, enemy, camp.get(3), 1);
		run(game, 3);
		assertEquals(0, asleep(game));
		run(game, 15 * SECOND);
		assertTrue(enemy.isDead());
		assertEquals(4, asleep(game));
	}

	@Test
	void aSavedCampSleepsOnAndWakesTheSame() throws Exception {
		final CSimulation game = CreepCampStatesTest.newGame(NIGHT);
		final List<CUnit> camp = camp(game);
		final CUnit freed = unit(game, "crp1", CREEPS, 5000, 5000);
		final CUnit given = unit(game, "crp1", CREEPS, 6000, 2000);
		run(game, SECOND);
		freed.removeGuardPosition();
		given.changeOwner(game, 0, true);
		camp.get(1).wakeUp(game);
		run(game, SECOND);
		final CSimulation loaded = CreepCampStatesTest.newGame(DAY);
		ComputerPlayersSaveTest.load(game, new JassAIEnvironment[0], new Object[0], loaded, new JassAIEnvironment[0],
				new Object[0]);
		assertEquals(4, asleep(game));
		assertEquals(4, asleep(loaded));
		for (int part = 0; part < 4; part++) {
			for (final CSimulation each : new CSimulation[] { game, loaded }) {
				run(each, 2 * SECOND);
				if (part == 0) {
					final CUnit enemy = unit(each, "ha01", 0, 3700, 3000);
					CreepCampStatesTest.hit(each, enemy, ComputerPlayerNativesTest.first(each, "crp1", CREEPS), 0);
				}
				if (part == 2) {
					each.setGameTimeOfDay(DAY);
					run(each, 1);
					assertEquals(0, asleep(each));
				}
			}
			assertEquals(asleep(game), asleep(loaded), "part " + part);
			assertEquals(SimulationChecksum.compute(game), SimulationChecksum.compute(loaded), "part " + part);
		}
		SimulationChecksum.gameClosed(game);
		SimulationChecksum.gameClosed(loaded);
	}
}
