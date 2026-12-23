package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/** The cooldown of a unit that turns to a target for its other weapon. */
class WeaponSwitchCooldownTest {
	private static final double DELTA = 1e-5;

	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private final CUnitAttack first = weapon(2f);
	private final CUnitAttack second = weapon(4f);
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
		this.unit = this.world.unitAt(CUnitTargetChoiceTest.OWN, 2000, 3000, CTargetType.GROUND, this.first, true);
		this.unit.setUnitSpecificAttacks(new ArrayList<>(List.of(this.first, this.second)));
		this.target = this.world.unitAt(CUnitTargetChoiceTest.ENEMY, 2100, 3000, CTargetType.GROUND, null, true);
		attackWith(this.first);
		step(21);
		assertEquals(1.0, cooldownLeft(), DELTA);
	}

	private static CUnitAttack weapon(final float cooldown) {
		return new CUnitAttackNormal(0.3f, 0.3f, CAttackType.NORMAL, cooldown, 10, 1, 1, 0, 90, 250f, true,
				EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class)) {
			@Override
			public void launch(final CSimulation simulation, final CUnit attacker, final AbilityTarget attacked,
					final float damage, final CUnitAttackListener attackListener) {
			}
		};
	}

	private void attackWith(final CUnitAttack weapon) {
		this.unit.getAttackBehavior().reset(this.game, OrderIds.attack, weapon, this.target, false,
				CBehaviorAttackListener.DO_NOTHING);
		this.unit.orders.currentBehavior = this.unit.getAttackBehavior();
	}

	private void step(final int steps) {
		for (int i = 0; i < steps; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			CUnitUpdate.update(this.unit, this.game);
		}
	}

	private double cooldownLeft() {
		return (Double) TestObjects.get(this.unit.getAttackBehavior(), "cooldownReadyTime") - CTimer.currentTime(this.game);
	}

	@Test
	void theCooldownOfTheFirstWeaponStands() {
		attackWith(this.second);
		step(1);
		assertEquals(0.95, cooldownLeft(), DELTA);
		step(19);
		assertEquals(4.0, cooldownLeft(), 0.051, "the swing of the second weapon");
	}

	@Test
	void aLaterChangeOfSpeedStillReachesIt() {
		attackWith(this.second);
		this.first.setAttackSpeedBonus(1f);
		this.second.setAttackSpeedBonus(1f);
		step(1);
		assertEquals(0.95 / 2, cooldownLeft(), DELTA);
	}

	@Test
	void aChangeOfSpeedJustBeforeTheSwitchReachesItOnce() {
		this.first.setAttackSpeedBonus(1f);
		this.second.setAttackSpeedBonus(1f);
		attackWith(this.second);
		step(1);
		assertEquals((1.0 / 2) - 0.05, cooldownLeft(), DELTA);
	}
}
