package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A polymorphed unit has no attacks; it gets them back when the last such spell is gone. */
class PolymorphAttacksTest {
	private static final EnumSet<CTargetType> TARGETS = EnumSet.of(CTargetType.GROUND);
	private static final EnumSet<SecondaryTag> TAGS = EnumSet.noneOf(SecondaryTag.class);

	private final CUnitAttack sword = new CUnitAttackNormal(0.5f, 0.5f, CAttackType.NORMAL, 1.35f, 10, 2, 6, 1, 90, 250f,
			true, TARGETS, "sound", CWeaponType.NORMAL, TAGS);
	/** The second attack, which the type has off until something switches it on. */
	private final CUnitAttack gun = new CUnitAttackInstant(0.5f, 0.5f, CAttackType.PIERCE, 1.35f, 10, 2, 6, 1, 600, 250f,
			true, TARGETS, "sound", CWeaponType.INSTANT, TAGS, "art");
	private final CAbilityAttack attack = new CAbilityAttack(2);
	private final CAbilityMove move = new CAbilityMove(3);
	private CSimulation game;
	private CUnit unit;

	@BeforeEach
	void makeUnit() {
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "disabledAbilities", new HashSet<War3ID>());
		TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));

		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "attacksEnabled", 1);
		this.unit = new CUnit(1, 0, 10, 20, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 0f, 50, 270, 522, 0, type);
		this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.unit.setUnitSpecificAttacks(new ArrayList<>(List.of(this.sword, this.gun)));
		this.unit.setUnitSpecificCurrentAttacks(new ArrayList<>(List.of(this.sword)));
		TestObjects.set(this.unit, "abilities", new ArrayList<CAbility>(List.of(this.attack, this.move)));
		TestObjects.set(this.unit, "moveBehavior", new CBehaviorMove(this.unit));
		this.unit.setAttackBehavior(new CBehaviorAttack(this.unit));
		this.unit.orders.currentBehavior = this.unit.getStopBehavior();
	}

	private StateModBuff put(final StateModBuffType type, final long value) {
		final StateModBuff buff = new StateModBuff(type, value);
		this.unit.addStateModBuff(buff);
		this.unit.computeUnitState(this.game, type);
		return buff;
	}

	private void take(final StateModBuff buff) {
		this.unit.removeStateModBuff(buff);
		this.unit.computeUnitState(this.game, buff.getBuffType());
	}

	private void assertUnarmed() {
		assertEquals(List.of(), this.unit.getCurrentAttacks());
		assertTrue(this.attack.isDisabled());
		assertFalse(this.move.isDisabled(), "it still walks");
	}

	private void assertArmedWith(final CUnitAttack... attacks) {
		assertEquals(List.of(attacks), this.unit.getCurrentAttacks());
		assertFalse(this.attack.isDisabled());
		assertFalse(this.move.isDisabled());
	}

	@Test
	void theAttacksAreOffWhileItLastsAndTheSameAfterwards() {
		final CBehaviorAttack behavior = this.unit.getAttackBehavior();
		final StateModBuff polymorph = put(StateModBuffType.POLYMORPHED, 1);
		assertUnarmed();
		take(polymorph);
		assertArmedWith(this.sword);
		assertSame(behavior, this.unit.getAttackBehavior());
	}

	@Test
	void aSecondSpellKeepsThemOffWhenTheFirstEnds() {
		final StateModBuff polymorph = put(StateModBuffType.POLYMORPHED, 1);
		final StateModBuff hex = put(StateModBuffType.POLYMORPHED, 1);
		take(polymorph);
		assertUnarmed();
		take(hex);
		assertArmedWith(this.sword);
	}

	@Test
	void aDisarmThatOutlastsItKeepsThemOff() {
		final StateModBuff disarm = put(StateModBuffType.DISABLE_ATTACK, 1);
		final StateModBuff polymorph = put(StateModBuffType.POLYMORPHED, 1);
		take(polymorph);
		assertUnarmed();
		take(disarm);
		assertArmedWith(this.sword);
	}

	@Test
	void anAttackSwitchedOnMeanwhileIsThereAfterwards() {
		final StateModBuff polymorph = put(StateModBuffType.POLYMORPHED, 1);
		put(StateModBuffType.ENABLE_ATTACK, 2);
		assertUnarmed();
		take(polymorph);
		assertArmedWith(this.sword, this.gun);
	}

	@Test
	void aFightUnderWayEndsAndIsNotTakenUpAgain() {
		final CBehaviorAttack fight = this.unit.getAttackBehavior();
		TestObjects.set(fight, "unitAttack", this.sword);
		this.unit.orders.currentBehavior = fight;
		final StateModBuff polymorph = put(StateModBuffType.POLYMORPHED, 1);
		assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
		take(polymorph);
		assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
	}

	@Test
	void aChaseEndsWhereTheUnitIsWithoutAWalkBack() {
		final CBehaviorAttack fight = this.unit.getAttackBehavior();
		TestObjects.set(fight, "unitAttack", this.sword);
		TestObjects.set(this.unit.getMoveBehavior(), "rangedBehavior", fight);
		this.unit.orders.currentBehavior = this.unit.getMoveBehavior();
		this.unit.aggro.postFight = true;
		this.unit.aggro.guardEngaged = true;
		put(StateModBuffType.POLYMORPHED, 1);
		assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
		assertFalse(this.unit.isFightingByItself());
		assertEquals(10f, this.unit.getX());
		assertEquals(20f, this.unit.getY());
	}

	@Test
	void aWalkGoesOn() {
		this.unit.orders.currentBehavior = this.unit.getMoveBehavior();
		put(StateModBuffType.POLYMORPHED, 1);
		assertSame(this.unit.getMoveBehavior(), this.unit.getCurrentBehavior());
	}

	@Test
	void theItemsKeepTheirBonusesButNoneCanBeUsed() {
		final GameDataConstants gameData = TestObjects.allocate(GameDataConstants.class);
		TestObjects.set(gameData, "useNineItemInventory", false);
		TestObjects.set(this.game, "gameData", gameData);
		final War3ID id = War3ID.fromString("AInv");
		final CAbilityInventory inventory = new CAbilityInventory(4, id, id, true, true, true, true, 6, null);
		final CAbility boots = new PolymorphAuraTest.TestPassive();
		TestObjects.set(inventory, "itemsHeldAbilities", heldInTheFirstSlot(boots));
		this.unit.getAbilities().add(inventory);
		this.unit.getAbilities().add(boots);

		final StateModBuff polymorph = put(StateModBuffType.POLYMORPHED, 1);
		assertFalse(inventory.isDisabled());
		assertFalse(boots.isDisabled());
		for (int slot = 0; slot < 6; slot++) {
			assertTrue(isUseRefused(inventory, slot), "slot " + slot);
		}
		take(polymorph);
		assertFalse(boots.isDisabled());
		assertFalse(isUseRefused(inventory, 0));
	}

	@SuppressWarnings("unchecked")
	private static List<CAbility>[] heldInTheFirstSlot(final CAbility ability) {
		final List<CAbility>[] held = new List[6];
		for (int i = 0; i < held.length; i++) {
			held[i] = new ArrayList<>();
		}
		held[0].add(ability);
		return held;
	}

	private boolean isUseRefused(final CAbilityInventory inventory, final int slot) {
		final boolean[] disabled = new boolean[1];
		inventory.checkCanUse(this.game, this.unit, 0, OrderIds.itemUseFirst(false) + slot, false,
				(AbilityActivationReceiver) Proxy.newProxyInstance(getClass().getClassLoader(),
						new Class<?>[] { AbilityActivationReceiver.class }, (proxy, method, args) -> {
							disabled[0] |= method.getName().equals("disabled");
							return null;
						}));
		return disabled[0];
	}
}
