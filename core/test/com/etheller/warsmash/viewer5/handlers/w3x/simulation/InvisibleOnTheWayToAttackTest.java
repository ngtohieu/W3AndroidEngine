package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit.ABActionChangeAttackActionToMovement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/** What becomes of an ordered attack when the attacker turns invisible before it is there. */
class InvisibleOnTheWayToAttackTest {
	private static final float X = 1000;
	private static final float Y = 1000;
	private static final int RANGE = 90;
	private static final float RADII = 62;
	private static final float STEP = 270 * 0.05f;

	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private CSimulation game;
	private CUnit unit;
	private CUnit target;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		this.game = this.world.game;
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		this.unit = this.world.unitAt(CUnitTargetChoiceTest.OWN, X, Y, CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(RANGE, EnumSet.of(CTargetType.GROUND)), true);
		this.target = this.world.unitAt(CUnitTargetChoiceTest.ENEMY, X + 600, Y, CTargetType.GROUND, null, true);
		final Map<Integer, CUnit> units = new HashMap<>();
		units.put(this.target.getHandleId(), this.target);
		TestObjects.set(this.game, "handleIdToUnit", units);

		attack();
		step(10);
		assertSame(this.unit.getMoveBehavior(), this.unit.getCurrentBehavior());
		assertTrue(this.unit.getX() > X);
	}

	private void attack() {
		this.unit.orders.currentBehavior = this.unit.getAttackBehavior().reset(this.game, OrderIds.attack,
				this.unit.getCurrentAttacks().get(0), this.target, false, CBehaviorAttackListener.DO_NOTHING);
		TestObjects.set(this.unit.orders, "lastStartedOrder",
				new COrderTargetWidget(CUnitTargetChoiceTest.OWN, 0, OrderIds.attack, this.target.getHandleId(), false));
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

	private void turnInvisible(final boolean byInvisibilitySpell) {
		// The buffs of both keep the unit from fighting by itself.
		TestObjects.set(TestObjects.get(this.unit, "auto"), "autoAttack", false);
		final ABActionChangeAttackActionToMovement action = new ABActionChangeAttackActionToMovement();
		if (byInvisibilitySpell) {
			TestObjects.set(action, "staysInPlace", new ABBooleanCallback() {
				@Override
				public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
						final int castId) {
					return true;
				}
			});
		}
		action.runAction(this.game, this.unit, new HashMap<>(), 0);
	}

	private double distance() {
		return this.target.getX() - this.unit.getX();
	}

	/**
	 * Measured (1.29): the unit stood 170 from its target. Range and sizes give 152 and a step is 13.5 long, so what the
	 * other 18 are is not known; until it is, the way ends where the unit could strike.
	 */
	@Test
	void afterInvisibilityItStopsAtItsAttackRangeWithoutAnOrder() {
		turnInvisible(true);
		assertEquals(OrderIds.attack, this.unit.getCurrentOrderId());
		step(100);
		assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
		assertEquals(0, this.unit.getCurrentOrderId());
		assertTrue((distance() <= (RANGE + RADII)) && (distance() > (RANGE + RADII - STEP)), "at " + distance());
		assertEquals(0, this.unit.getCooldownEndTime(), "it has swung");
	}

	@Test
	void anAttackThatHasBegunEndsWithItsOrder() {
		for (final boolean spell : new boolean[] { true, false }) {
			// in the first swing before it hits, and between two swings
			for (final boolean betweenSwings : new boolean[] { false, true }) {
				attack();
				for (int i = 0; (i < 200) && !this.unit.getAttackBehavior().isAttackBegun(); i++) {
					step(1);
				}
				if (betweenSwings) {
					TestObjects.set(this.unit.getAttackBehavior(), "damagePointLaunchTime", 0);
					TestObjects.set(this.unit.getAttackBehavior(), "backSwingTime", 0);
				}
				assertSame(this.unit.getAttackBehavior(), this.unit.getCurrentBehavior());
				final float x = this.unit.getX();
				turnInvisible(spell);
				assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
				assertEquals(0, this.unit.getCurrentOrderId());
				step(40);
				assertEquals(x, this.unit.getX(), "it stays where it fought");
			}
		}
	}

	@Test
	void aLostTargetEndsTheWay() {
		turnInvisible(true);
		TestObjects.set(this.target, "life", 0f);
		step(2);
		assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
		assertEquals(0, this.unit.getCurrentOrderId());
	}

	@Test
	void afterWindWalkItGoesOnToTheTarget() {
		turnInvisible(false);
		step(100);
		assertTrue(distance() < (RANGE + RADII - STEP), "at " + distance());
	}
}
