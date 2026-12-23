package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/** The wait of a unit that answers a hit or a call for help before it swings or walks. */
class RetaliationReactionTest {
	private static final float X = 2000;
	private static final float Y = 2000;

	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private final FixedDraw draw = new FixedDraw();
	private CUnit unit;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		TestObjects.set(this.world.game, "combatRandom", this.draw);
		TestObjects.set(this.world.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.world.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.world.game, "timerFiringExactTime", Double.NaN);
		this.draw.draws = 0;
		this.unit = soldier(CUnitTargetChoiceTest.OWN, X, Y + 500);
		this.unit.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
	}

	private CUnit soldier(final int owner, final float x, final float y) {
		return this.world.unitAt(owner, x, y, CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(90, EnumSet.of(CTargetType.GROUND)), true);
	}

	/** Steps until the unit swings, or walks from its place. */
	private int stepsUntilItActs() {
		final CSimulation game = this.world.game;
		final float x = this.unit.getX();
		for (int step = 1; step <= 40; step++) {
			TestObjects.set(game, "gameTurnTick", game.getGameTurnTick() + 1);
			game.fireDueTimers();
			CUnitUpdate.update(this.unit, game);
			for (final CPathfindingProcessor processor : game.getPathfindingProcessors()) {
				if (processor != null) {
					processor.update(game);
				}
			}
			if ((this.unit.getCooldownEndTime() > game.getGameTurnTick()) || (this.unit.getX() != x)) {
				return step;
			}
		}
		return -1;
	}

	private int answer(final float distance, final float drawn, final boolean help) throws IOException {
		setUp();
		this.draw.value = drawn;
		final CUnit attacker = soldier(CUnitTargetChoiceTest.ENEMY, X + distance, Y + 500);
		this.unit.queueAttackBack(this.world.game, attacker, !help, help);
		final int steps = stepsUntilItActs();
		assertSame(this.unit.getAttackBehavior().getTarget(), attacker);
		assertEquals(1, this.draw.draws);
		return steps;
	}

	@Test
	void theFirstSwingOfAnAnswerWaitsForTheReaction() throws IOException {
		final int atOnce = answer(100, 0f, false);
		assertTrue(atOnce > 0);
		assertEquals(atOnce + 4, answer(100, 0.8f, false));
	}

	@Test
	void theFirstSwingForAnAllyWaitsForTheReaction() throws IOException {
		final int atOnce = answer(100, 0f, true);
		assertTrue(atOnce > 0);
		assertEquals(atOnce + 4, answer(100, 0.8f, true));
	}

	@Test
	void theWalkToAnAttackerWaitsForTheReaction() throws IOException {
		final int atOnce = answer(400, 0f, false);
		assertTrue(atOnce > 0);
		assertTrue(answer(400, 0.8f, false) > (atOnce + 1));
	}

	@Test
	void aSwitchFromAHeldTargetDoesNotWaitAgain() {
		final CUnit worker = this.world.unitAt(CUnitTargetChoiceTest.ENEMY, X + 100, Y + 500, CTargetType.GROUND, null, true);
		final CUnit fighter = soldier(CUnitTargetChoiceTest.ENEMY, X, Y + 600);
		CUnitTargetChoiceTest.attack(this.world.game, this.unit, worker);
		this.unit.getAttackBehavior().markAutoAcquired();
		assertTrue(this.unit.reacquireBetterTarget(this.world.game, worker, false));
		assertSame(fighter, this.unit.getAttackBehavior().getTarget());
		assertEquals(0, this.draw.draws);
	}

	/** Always draws the same value and counts the draws of a reaction, which come before any damage roll. */
	private static final class FixedDraw extends Random {
		private float value;
		private int draws;

		@Override
		public float nextFloat() {
			this.draws++;
			return this.value;
		}
	}
}
