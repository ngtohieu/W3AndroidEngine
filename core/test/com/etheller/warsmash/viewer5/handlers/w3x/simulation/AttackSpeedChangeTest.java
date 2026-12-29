package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/** What a change of the attack speed does to a swing under way, and the limits of a swing's times. */
class AttackSpeedChangeTest {
	private static final double DELTA = 1e-5;

	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private final NotingAttack attack = new NotingAttack(0.6f, 0.5f, 2f);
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
		this.unit = this.world.unitAt(CUnitTargetChoiceTest.OWN, 2000, 3000, CTargetType.GROUND, this.attack, true);
		this.target = this.world.unitAt(CUnitTargetChoiceTest.ENEMY, 2100, 3000, CTargetType.GROUND, null, true);
		CUnitTargetChoiceTest.attack(this.game, this.unit, this.target);
		step(1);
		assertEquals(0.5, damagePointLeft(), DELTA, "the swing began");
	}

	private void step(final int steps) {
		for (int i = 0; i < steps; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			CUnitUpdate.update(this.unit, this.game);
		}
	}

	/** The speed changes between two steps, so no time passes before the unit takes it in. */
	private void changeSpeed(final float bonus) {
		this.attack.setAttackSpeedBonus(bonus);
		this.unit.getAttackBehavior().followAttackSpeed(this.game);
	}

	private double damagePointLeft() {
		return left("damagePoint");
	}

	private double backswingLeft() {
		return left("backswing");
	}

	private double left(final String clock) {
		return ((CExactExpiry) TestObjects.get(this.unit.getAttackBehavior(), clock)).getRemaining(this.game);
	}

	private double cooldownLeft() {
		return (Double) TestObjects.get(this.unit.getAttackBehavior(), "cooldownReadyTime") - CTimer.currentTime(this.game);
	}

	@Test
	void theCooldownEndIsCountedAsATimerIs() {
		final double start = (Double) TestObjects.get(this.unit.getAttackBehavior(), "cooldownReadyTime") - 2f;
		assertEquals(CTimer.timeAfter(Math.rint(start * 1000) / 1000, 2f),
				(Double) TestObjects.get(this.unit.getAttackBehavior(), "cooldownReadyTime"), 0d);
	}

	@Test
	void theCooldownLeftFollowsTheSpeed() {
		step(16);
		assertEquals(1.2, cooldownLeft(), DELTA);
		changeSpeed(0.4f);
		assertEquals(1.2 / 1.4, cooldownLeft(), DELTA);
	}

	@Test
	void theTimeToTheDamagePointFollowsTheSpeed() {
		step(2);
		assertEquals(0.4, damagePointLeft(), DELTA);
		changeSpeed(-0.5f);
		assertEquals(0.8, damagePointLeft(), DELTA);
		assertEquals(3.8, cooldownLeft(), DELTA);
		assertEquals(2.0, backswingLeft(), DELTA);
		step(15);
		assertTrue(this.attack.hits.isEmpty());
		final double now = CTimer.currentTime(this.game);
		step(2);
		assertEquals(1, this.attack.hits.size());
		assertEquals(now + 0.05, this.attack.hits.get(0), DELTA);
	}

	@Test
	void theBackswingLeftFollowsTheSpeed() {
		step(14);
		assertEquals(1, this.attack.hits.size());
		assertEquals(0.4, backswingLeft(), DELTA);
		changeSpeed(1f);
		assertEquals(0.2, backswingLeft(), DELTA);
	}

	@Test
	void aSpeedGivenAndTakenAgainLeavesTheSwingAsItWas() {
		step(2);
		changeSpeed(1f);
		changeSpeed(0f);
		assertEquals(0.4, damagePointLeft(), DELTA);
		assertEquals(1.0, backswingLeft(), DELTA);
		assertEquals(1.9, cooldownLeft(), DELTA);
	}

	@Test
	void theCooldownFollowsTheSpeedOfAUnitThatNoLongerAttacks() {
		step(16);
		this.unit.orders.currentBehavior = this.unit.getStopBehavior();
		this.unit.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
		this.attack.setAttackSpeedBonus(1f);
		step(1);
		assertEquals(1.15 / 2, cooldownLeft(), DELTA);
		assertEquals(this.game.getGameTurnTick() + 11, this.unit.getCooldownEndTime());
	}

	@Test
	void aChangeBeyondTheLimitChangesNothing() {
		step(2);
		changeSpeed(-0.85f);
		final double damagePoint = damagePointLeft();
		final double cooldown = cooldownLeft();
		assertEquals(0.4 / 0.2, damagePoint, DELTA);
		changeSpeed(-0.9f);
		assertEquals(damagePoint, damagePointLeft(), 0);
		assertEquals(cooldown, cooldownLeft(), 0);
	}

	@Test
	void theSpeedIsNeverBelowAFifth() {
		this.attack.setAttackSpeedBonus(-0.95f);
		assertEquals(0.2f, this.attack.getTotalAttackSpeedPercent(), 0f);
		assertEquals(10f, this.attack.getCooldownTime(), 1e-5f);
		assertEquals(2.5f, this.attack.getAnimationDamagePoint(), 1e-5f);
		this.attack.setAttackSpeedBonus(-0.6f);
		this.attack.setAttackSpeedModifier(-0.6f);
		assertEquals(10f, this.attack.getCooldownTime(), 1e-5f);
	}

	@Test
	void aBackswingTooLongForTheCooldownIsCutToFit() {
		final CUnitAttack quick = new NotingAttack(0.6f, 0.4f, 0.7f);
		assertEquals(0.29f, quick.getAnimationBackswingPoint(), 1e-5f);
		assertEquals(0.4f, quick.getAnimationDamagePoint(), 0f);
		assertEquals(0.7f, quick.getCooldownTime(), 0f);
		quick.setAttackSpeedBonus(1f);
		assertEquals(0.145f, quick.getAnimationBackswingPoint(), 1e-5f);
		assertEquals(0.6f, quick.getAnimationBackswingPointBase(), 0f);
	}

	@Test
	void theTimesOfASwingHaveAShortestLength() {
		final CUnitAttack none = new NotingAttack(0f, 0f, 0f);
		assertEquals(0.01f, none.getAnimationDamagePoint(), 0f);
		assertEquals(0.01f, none.getAnimationBackswingPoint(), 0f);
		assertEquals(0.1f, none.getCooldownTime(), 0f);
		assertEquals(0.52f, new NotingAttack(0.6f, 0.5f, 0.2f).getCooldownTime(), 1e-6f);
	}

	/** Notes when it hits instead of dealing damage. */
	private final class NotingAttack extends CUnitAttackNormal {
		private final ArrayList<Double> hits = new ArrayList<>();

		NotingAttack(final float backswing, final float damagePoint, final float cooldown) {
			super(backswing, damagePoint, CAttackType.NORMAL, cooldown, 10, 1, 1, 0, 90, 250f, true,
					EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class));
		}

		@Override
		public void launch(final CSimulation simulation, final CUnit attacker, final AbilityTarget attacked,
				final float damage, final CUnitAttackListener attackListener) {
			this.hits.add(CTimer.currentTime(simulation));
		}
	}
}
