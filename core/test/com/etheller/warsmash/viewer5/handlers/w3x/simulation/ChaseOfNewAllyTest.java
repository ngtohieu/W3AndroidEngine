package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/** What becomes of a fight when the players make peace. */
class ChaseOfNewAllyTest {
	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private CSimulation game;
	private CUnit unit;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		this.game = this.world.game;
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		this.unit = soldier(CUnitTargetChoiceTest.OWN, 2000);
	}

	private CUnit soldier(final int owner, final float x) {
		return this.world.unitAt(owner, x, 3000, CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(90, EnumSet.of(CTargetType.GROUND)), true);
	}

	private void step(final int steps) {
		for (int i = 0; i < steps; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			CUnitUpdate.update(this.unit, this.game);
			for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
				if (processor != null) {
					processor.update(this.game);
				}
			}
		}
	}

	@SuppressWarnings("unchecked")
	private void makePeace() {
		final EnumSet<CAllianceType>[] alliances = (EnumSet<CAllianceType>[]) TestObjects
				.get(this.game.getPlayer(CUnitTargetChoiceTest.OWN), "alliances");
		alliances[CUnitTargetChoiceTest.ENEMY].add(CAllianceType.PASSIVE);
	}

	private boolean isFighting() {
		final CBehavior behavior = this.unit.getCurrentBehavior();
		return (behavior == this.unit.getAttackBehavior())
				|| ((behavior == this.unit.getMoveBehavior()) && (this.unit.getMoveBehavior().getRangedBehavior() == this.unit
						.getAttackBehavior()));
	}

	@Test
	void aUnitLeavesTheTargetItWalksToByItself() {
		soldier(CUnitTargetChoiceTest.ENEMY, 2450);
		assertTrue(this.unit.autoAcquireAttackTargets(this.game, false));
		step(8);
		assertSame(this.unit.getMoveBehavior(), this.unit.getCurrentBehavior());
		makePeace();
		step(1);
		assertTrue(!isFighting());
	}

	@Test
	void aUnitLeavesTheAttackerItStruckBack() {
		final CUnit attacker = soldier(CUnitTargetChoiceTest.ENEMY, 2100);
		assertTrue(CUnitAggro.attackBack(this.unit, this.game, attacker));
		step(1);
		assertTrue(isFighting());
		makePeace();
		step(1);
		assertNotSame(this.unit.getAttackBehavior(), this.unit.getCurrentBehavior());
	}

	@Test
	void anOrderedAttackOnAnAllyGoesOn() {
		final CUnit target = soldier(CUnitTargetChoiceTest.ENEMY, 2100);
		makePeace();
		CUnitTargetChoiceTest.attack(this.game, this.unit, target);
		step(1);
		assertSame(this.unit.getAttackBehavior(), this.unit.getCurrentBehavior());
	}
}
