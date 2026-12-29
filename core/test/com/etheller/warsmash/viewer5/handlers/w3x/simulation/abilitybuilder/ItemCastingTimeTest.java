package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHarmfulAreas;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.ABBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABCallbackRawBoolean;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderSpecialDisplayFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorFollow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** An item spell of the ability builder: the unit stands for its casting time, then all of the cast happens at once. */
class ItemCastingTimeTest {
	private static final War3ID ID = War3ID.fromString("AItt");
	private static final int FIRST_TICK = 100;
	private static final int WAIT_TICKS = 12;
	private static final int MANA = 100;
	private static final int MANA_COST = 30;
	private static final int CHARGES = 3;

	private static final class RecordingUnit extends CUnit {
		private final List<String> log = new ArrayList<>();
		private final Map<JassGameEventsWar3, Runnable> script = new EnumMap<>(JassGameEventsWar3.class);
		private Runnable whenUsed;

		private RecordingUnit(final CUnitType type) {
			super(1, 0, 0, 0, 100f, War3ID.fromString("Hpal"), 0f, MANA, 100, 0f, MANA, 270, 522, 0, type);
		}

		@Override
		public void fireSpellEvents(final CSimulation game, final JassGameEventsWar3 eventId, final CAbility ability,
				final AbilityTarget target) {
			note(game, eventId.name().substring("EVENT_UNIT_SPELL_".length()));
			final Runnable answer = this.script.get(eventId);
			if (answer != null) {
				answer.run();
			}
		}

		@Override
		public void fireUseItemEvents(final CSimulation game, final CItem item) {
			if (this.whenUsed != null) {
				note(game, "USE");
				this.whenUsed.run();
			}
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
		}

		private void note(final CSimulation game, final String what) {
			this.log.add(what + "@" + (game.getGameTurnTick() - FIRST_TICK));
		}
	}

	/** One unit with one spell, ordered and stepped the way the unit's own update does. */
	private static final class Cast {
		private final CSimulation game = TestObjects.allocate(CSimulation.class);
		private final RecordingUnit unit;
		private final CAbilityAbilityBuilderGenericActive ability;
		private final AbilityPointTarget target = new AbilityPointTarget(200, 0);
		private final List<PrimaryTag> animations = new ArrayList<>();
		private final List<ABCondition> conditions = new ArrayList<>();
		private CItem item;
		private CAbilityInventory inventory;
		private ABBehavior noTarget;
		private boolean channels;

		private Cast(final float castTime, final boolean ofItem, final boolean instantByDefinition) {
			this(castTime, ofItem, instantByDefinition, false);
		}

		private Cast(final float castTime, final boolean ofItem, final boolean instantByDefinition,
				final boolean noTargetAbility) {
			TestObjects.set(this.game, "gameTurnTick", FIRST_TICK);
			TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
			TestObjects.set(this.game, "addedTimers", new ArrayList<>());
			TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
			TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(this.game, "players", new ArrayList<>(Collections.singletonList(player)));
			TestObjects.set(this.game, "simulationRenderController", quiet(SimulationRenderController.class));
			TestObjects.set(this.game, "commandErrorListener", quiet(CommandErrorListener.class));
			TestObjects.set(this.game, "handleIdToItem", new HashMap<Integer, CItem>());
			TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(-512, -512, 1024, 1024), 128));

			final CUnitType type = TestObjects.allocate(CUnitType.class);
			TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
			TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
			TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
			TestObjects.set(type, "attacks", new ArrayList<>());
			TestObjects.set(type, "castPoint", 0.5f);
			TestObjects.set(type, "castBackswingPoint", 0.5f);
			this.unit = new RecordingUnit(type);
			this.unit.setUnitAnimationListener(animationListener());
			// The unit stands idle, so the order is not its first behavior.
			TestObjects.set(TestObjects.get(this.unit, "orders"), "currentBehavior",
					TestObjects.get(this.unit, "stopBehavior"));

			this.ability = ability(4, castTime, instantByDefinition, noTargetAbility);
			if (ofItem) {
				final CItemType itemType = TestObjects.allocate(CItemType.class);
				TestObjects.set(itemType, "numberOfCharges", CHARGES);
				TestObjects.set(itemType, "activelyUsed", true);
				this.item = new CItem(2, 0, 0, 75, War3ID.fromString("test"), itemType);
				this.ability.setItemAbility(this.item, 0);
				this.inventory = new CAbilityInventory(3, ID, ID, true, true, true, true, 6, Collections.emptyList());
				((CItem[]) TestObjects.get(this.inventory, "itemsHeld"))[0] = this.item;
				heldAbilities()[0].add(this.ability);
				this.unit.getAbilities().add(this.inventory);
			}
			this.unit.getAbilities().add(this.ability);
			final Map<Integer, CAbility> abilities = new HashMap<>();
			for (final CAbility known : this.unit.getAbilities()) {
				abilities.put(known.getHandleId(), known);
			}
			TestObjects.set(this.game, "handleIdToAbility", abilities);
			TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
			this.ability.onAdd(this.game, this.unit);
		}

		@SuppressWarnings("unchecked")
		private List<CAbility>[] heldAbilities() {
			return (List<CAbility>[]) TestObjects.get(this.inventory, "itemsHeldAbilities");
		}

		private CAbilityAbilityBuilderGenericActive ability(final int handleId, final float castTime,
				final boolean instantByDefinition, final boolean noTargetAbility) {
			final AbilityBuilderConfiguration config = TestObjects.allocate(AbilityBuilderConfiguration.class);
			TestObjects.set(config, "castId", "blizzard");
			TestObjects.set(config, "onEndCasting", Collections.<ABAction>singletonList(new ABAction() {
				@Override
				public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
						final int castId) {
					((RecordingUnit) caster).note(game, "action");
					localStore.put(ABLocalStoreKeys.CHANNELING, Cast.this.channels);
				}

				@Override
				public void generateJassEquivalent(final int indent, final JassTextGenerator generator) {
				}
			}));
			if (instantByDefinition) {
				final AbilityBuilderSpecialDisplayFields display = TestObjects
						.allocate(AbilityBuilderSpecialDisplayFields.class);
				final ABCallbackRawBoolean instant = new ABCallbackRawBoolean();
				TestObjects.set(instant, "value", true);
				TestObjects.set(display, "instantCast", instant);
				TestObjects.set(config, "displayFields", display);
			}
			final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
					EnumSet.noneOf(CTargetType.class), 0, 900, castTime, 10, 0, 0, Collections.<War3ID>emptyList(),
					Collections.<War3ID>emptyList(), MANA_COST, Collections.<String>emptyList(), null,
					Collections.emptyList());
			final Map<String, Object> localStore = new HashMap<>();
			localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element("AItt", new DataTable(null)));
			TestObjects.set(config, "extraCastConditions", this.conditions);
			return noTargetAbility
					? new CAbilityAbilityBuilderActiveNoTarget(handleId, ID, ID, Collections.singletonList(level), config,
							localStore)
					: new CAbilityAbilityBuilderActivePointTarget(handleId, ID, ID, Collections.singletonList(level), config,
							localStore);
		}

		private CUnitAnimationListener animationListener() {
			return (CUnitAnimationListener) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, args) -> {
						if (method.getName().equals("playAnimation")) {
							this.animations.add((PrimaryTag) args[1]);
						}
						return method.invoke(CUnitAnimationListener.NONE, args);
					});
		}

		private Cast withoutTarget() {
			this.noTarget = (ABBehavior) TestObjects.call(this.ability, "createNoTargetBehavior",
					new Class<?>[] { CUnit.class }, this.unit);
			return this;
		}

		private void order() {
			order(() -> {
			});
		}

		/** Something happens after the order, before the unit first acts on it. */
		private void order(final Runnable meanwhile) {
			final CBehavior next;
			if (this.noTarget != null) {
				next = this.noTarget.reset(0, this.ability.getBaseOrderId(), false);
			}
			else if (this.item != null) {
				next = this.inventory.begin(this.game, this.unit, 0, OrderIds.itemUseFirst(false), false, this.target);
			}
			else {
				next = this.ability.begin(this.game, this.unit, 0, this.ability.getBaseOrderId(), false, this.target);
			}
			this.animations.clear();
			this.unit.beginBehavior(this.game, next, true);
			meanwhile.run();
			updateCast();
		}

		private void stop() {
			this.unit.beginBehavior(this.game, this.unit.pollNextOrderBehavior(this.game), true);
		}

		private void step(final int steps) {
			for (int i = 0; i < steps; i++) {
				TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
				updateCast();
			}
		}

		private void updateCast() {
			final CBehavior current = this.unit.getCurrentBehavior();
			if (!this.unit.isPaused() && ((current instanceof CBehaviorAbilityBuilderBase)
					|| (current instanceof CBehaviorAbilityBuilderNoTarget))) {
				this.unit.beginBehavior(this.game, current.update(this.game));
			}
		}

		/** The order of the item's slot, given the way a player or a script gives it. */
		private Cast use(final boolean byScript) {
			this.unit.whenUsed = () -> {
			};
			this.unit.order(this.game, new COrderNoTarget(0, this.inventory.getHandleId(), OrderIds.itemUseFirst(false),
					false), false);
			if (byScript) {
				// UnitUseItem starts the cooldown as soon as the order is accepted.
				this.ability.startCooldown(this.game, this.unit);
			}
			return this;
		}

		/** Another item of the same kind in the next slot. */
		@SuppressWarnings("unchecked")
		private CItem addSecondItem(final float castTime) {
			final CItem second = new CItem(6, 0, 0, 75, War3ID.fromString("test"), this.item.getItemType());
			final CAbilityAbilityBuilderGenericActive secondAbility = ability(5, castTime, false, true);
			secondAbility.setItemAbility(second, 1);
			((CItem[]) TestObjects.get(this.inventory, "itemsHeld"))[1] = second;
			heldAbilities()[1].add(secondAbility);
			this.unit.getAbilities().add(secondAbility);
			((Map<Integer, CAbility>) TestObjects.get(this.game, "handleIdToAbility")).put(5, secondAbility);
			secondAbility.onAdd(this.game, this.unit);
			return second;
		}

		private void loseItem() {
			// A dead item is not laid down, which would need a map.
			TestObjects.set(this.item, "life", 0f);
			this.inventory.dropItem(this.game, this.unit, 0, 0, 0, false);
		}

		private void assertWaiting() {
			assertEquals(CHARGES, this.item.getCharges());
			assertEquals(OrderIds.itemUseFirst(false), this.unit.getCurrentOrderId());
		}

		private void assertLog(final String... expected) {
			assertEquals(Arrays.asList(expected), this.unit.log);
		}

		private void assertSpent(final boolean spent) {
			assertEquals(spent ? MANA - MANA_COST : MANA, this.unit.getMana());
			assertEquals(spent, this.ability.getCooldownRemainingTicks(this.game, this.unit) > 0);
			if ((this.item != null) && (this.noTarget == null)) {
				assertEquals(spent ? CHARGES - 1 : CHARGES, this.item.getCharges());
			}
		}
	}

	private static <T> T quiet(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> null));
	}

	private static Cast item(final float castTime) {
		return new Cast(castTime, true, false);
	}

	private static void waitsThenDoesAllAtOnce(final Cast cast, final String... atTheEnd) {
		cast.order();
		cast.step(WAIT_TICKS - 1);
		cast.assertLog("CHANNEL@0");
		cast.assertSpent(false);
		assertEquals(Collections.singletonList(PrimaryTag.STAND), cast.animations);

		cast.step(1);
		cast.assertLog(atTheEnd);
		cast.assertSpent(true);

		cast.step(40);
		cast.assertLog(atTheEnd);
	}

	@Test
	void theCastComesAfterTheCastingTime() {
		waitsThenDoesAllAtOnce(item(0.6f), "CHANNEL@0", "CAST@12", "EFFECT@12", "action@12", "FINISH@12",
				"ENDCAST@12");
	}

	@Test
	void theCastWithoutATargetComesAfterTheCastingTime() {
		waitsThenDoesAllAtOnce(item(0.6f).withoutTarget(), "CHANNEL@0", "CAST@12", "EFFECT@12", "action@12",
				"FINISH@12", "ENDCAST@12");
	}

	@Test
	void aSpellOfTheUnitItselfKeepsItsCastPoint() {
		final Cast cast = new Cast(0.6f, false, false);
		cast.order();
		cast.step(40);
		cast.assertLog("CHANNEL@0", "CAST@12", "EFFECT@22", "action@22", "FINISH@32", "ENDCAST@32");
		cast.assertSpent(true);
	}

	@Test
	void anItemWithoutACastingTimeCastsAtOnce() {
		final Cast cast = item(0);
		cast.order();
		cast.assertLog("CHANNEL@0", "CAST@0", "EFFECT@0", "action@0", "FINISH@0", "ENDCAST@0");
		cast.assertSpent(true);
		final Cast noTarget = item(0).withoutTarget();
		noTarget.order();
		noTarget.assertLog("CHANNEL@0", "CAST@0", "EFFECT@0", "action@0", "FINISH@0", "ENDCAST@0");
		noTarget.assertSpent(true);
	}

	@Test
	void anItemWhoseSpellIgnoresTheCastingTimeCastsAtOnce() {
		final Cast cast = item(0.6f);
		TestObjects.set(cast.ability, "ignoreCastTime", true);
		cast.order();
		cast.assertLog("CHANNEL@0", "CAST@0", "EFFECT@0", "action@0", "FINISH@0", "ENDCAST@0");
	}

	@Test
	void aSpellThatIsInstantByItsDefinitionCastsAtOnce() {
		for (final boolean ofItem : new boolean[] { false, true }) {
			final Cast cast = new Cast(0.6f, ofItem, true);
			cast.order();
			cast.assertLog("CHANNEL@0", "CAST@0", "EFFECT@0", "action@0", "FINISH@0", "ENDCAST@0");
			final Cast noTarget = new Cast(0.6f, ofItem, true).withoutTarget();
			noTarget.order();
			noTarget.assertLog("CHANNEL@0", "CAST@0", "EFFECT@0", "action@0", "FINISH@0", "ENDCAST@0");
		}
	}

	@Test
	void aNewOrderInTheCastingTimeSpendsNothing() {
		for (final Cast cast : Arrays.asList(item(0.6f), item(0.6f).withoutTarget())) {
			cast.order();
			cast.step(WAIT_TICKS - 1);
			cast.stop();
			cast.step(40);
			cast.assertLog("CHANNEL@0", "ENDCAST@11");
			cast.assertSpent(false);
		}
	}

	@Test
	void aSpellThatCannotBeUsedWhenTheCastingTimeEndsSpendsNothing() {
		for (final Cast cast : Arrays.asList(item(0.6f), item(0.6f).withoutTarget())) {
			cast.order();
			cast.step(WAIT_TICKS - 1);
			cast.ability.setDisabled(true, CAbilityDisableType.TRIGGER);
			cast.step(1);
			cast.assertLog("CHANNEL@0", "FINISH@12", "ENDCAST@12");
			cast.assertSpent(false);
			assertSame(cast.unit.pollNextOrderBehavior(cast.game), cast.unit.getCurrentBehavior());
		}
	}

	private static Cast noTargetItem(final float castTime) {
		return new Cast(castTime, true, false, true);
	}

	/** All of a cast without a target that waited, the use of the item included. */
	private static final String[] WAITED = { "CHANNEL@0", "CAST@12", "EFFECT@12", "action@12", "FINISH@12", "ENDCAST@12",
			"USE@12" };

	@Test
	void anItemWithoutATargetIsUsedAfterItsCastingTime() {
		for (final boolean byScript : new boolean[] { false, true }) {
			final Cast cast = noTargetItem(0.6f).use(byScript);
			cast.assertWaiting();
			cast.step(WAIT_TICKS - 1);
			cast.assertWaiting();
			cast.assertLog("CHANNEL@0");
			assertEquals(MANA, cast.unit.getMana());
			cast.step(40);
			cast.assertLog(WAITED);
			assertEquals(CHARGES - 1, cast.item.getCharges());
			assertEquals(MANA - MANA_COST, cast.unit.getMana());
			assertEquals(0, cast.unit.getCurrentOrderId());
		}
	}

	@Test
	void anItemWithoutATargetIsKeptWhenAnotherOrderEndsTheWait() {
		for (final boolean stop : new boolean[] { false, true }) {
			final Cast cast = noTargetItem(0.6f).use(true);
			cast.step(10);
			cast.assertWaiting();
			if (stop) {
				cast.unit.order(cast.game, new COrderNoTarget(0, 0, OrderIds.stop, false), false);
			}
			else {
				cast.unit.beginBehavior(cast.game, new CBehaviorFollow(cast.unit), true);
			}
			cast.step(40);
			cast.assertLog("CHANNEL@0", "ENDCAST@10");
			assertEquals(CHARGES, cast.item.getCharges());
			assertEquals(MANA, cast.unit.getMana());
		}
	}

	@Test
	void aHeroThatLosesTheItemStopsCasting() {
		final Cast cast = noTargetItem(0.6f).use(true);
		cast.step(10);
		cast.assertWaiting();
		cast.loseItem();
		assertSame(cast.unit.getStopBehavior(), cast.unit.getCurrentBehavior());
		cast.step(40);
		cast.assertLog("CHANNEL@0", "ENDCAST@10");
		assertEquals(CHARGES, cast.item.getCharges());
	}

	@Test
	void anItemLostWhileTheHeroIsStunnedIsNotUsed() {
		final Cast cast = noTargetItem(0.6f).use(false);
		final CBehavior casting = cast.unit.getCurrentBehavior();
		cast.step(5);
		// A stun puts itself in the place of the cast and gives it back when it is over.
		TestObjects.set(TestObjects.get(cast.unit, "orders"), "currentBehavior", cast.unit.getStopBehavior());
		cast.loseItem();
		TestObjects.set(TestObjects.get(cast.unit, "orders"), "currentBehavior", casting);
		cast.step(40);
		cast.assertLog("CHANNEL@0", "FINISH@12", "ENDCAST@12");
		assertEquals(CHARGES, cast.item.getCharges());
	}

	/** A pause holds the cast back but does not end it; its casting time goes on running. */
	@Test
	void aPausedHeroUsesTheItemWhenItIsUnpaused() {
		final Cast cast = noTargetItem(0.6f).use(true);
		cast.step(5);
		cast.unit.setPaused(true, cast.game);
		cast.step(20);
		cast.assertLog("CHANNEL@0");
		cast.assertWaiting();
		cast.unit.setPaused(false, cast.game);
		cast.step(1);
		cast.assertLog("CHANNEL@0", "CAST@26", "EFFECT@26", "action@26", "FINISH@26", "ENDCAST@26", "USE@26");
		assertEquals(CHARGES - 1, cast.item.getCharges());
	}

	@Test
	void onlyTheCooldownOfTheItemItselfIsNoHindranceAfterTheWait() {
		for (final boolean byScript : new boolean[] { false, true }) {
			final Cast disabled = noTargetItem(0.6f).use(byScript);
			disabled.step(5);
			disabled.ability.setDisabled(true, CAbilityDisableType.TRIGGER);

			final Cast withoutMana = noTargetItem(0.6f).use(byScript);
			withoutMana.step(5);
			withoutMana.unit.setMana(MANA_COST - 1);

			final boolean[] allowed = { true };
			final Cast unmet = noTargetItem(0.6f);
			unmet.conditions.add(new ABCondition() {
				@Override
				public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
						final int castId) {
					return allowed[0];
				}

				@Override
				public String generateJassEquivalent(final JassTextGenerator generator) {
					return null;
				}
			});
			unmet.use(byScript);
			unmet.step(5);
			allowed[0] = false;

			for (final Cast cast : Arrays.asList(disabled, withoutMana, unmet)) {
				cast.step(40);
				cast.assertLog("CHANNEL@0", "FINISH@12", "ENDCAST@12");
				assertEquals(CHARGES, cast.item.getCharges());
			}
		}
	}

	@Test
	void aPointItemIsUsedAfterTheEndOfItsCast() {
		for (final float castTime : new float[] { 0, 0.6f }) {
			final Cast cast = item(castTime);
			final List<Integer> chargesAtEnd = new ArrayList<>();
			cast.unit.script.put(JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST,
					() -> chargesAtEnd.add(cast.item.getCharges()));
			cast.unit.whenUsed = () -> {
				chargesAtEnd.add(cast.item.getCharges());
				assertSame(cast.item, cast.inventory.getItemInSlot(0));
			};
			cast.order();
			cast.step(40);
			final String at = "@" + ((castTime > 0) ? WAIT_TICKS : 0);
			cast.assertLog("CHANNEL@0", "CAST" + at, "EFFECT" + at, "action" + at, "FINISH" + at, "ENDCAST" + at,
					"USE" + at);
			assertEquals(Arrays.asList(CHARGES, CHARGES - 1), chargesAtEnd);
		}
	}

	@Test
	void anOrderFromTheUseEventIsCarriedOut() {
		for (final Cast cast : Arrays.asList(item(0), item(0.6f), noTargetItem(0.6f))) {
			final CBehavior ordered = new CBehaviorFollow(cast.unit);
			final Runnable orders = () -> cast.unit.beginBehavior(cast.game, ordered, true);
			if (cast.ability instanceof CAbilityAbilityBuilderActiveNoTarget) {
				cast.use(false);
			}
			else {
				cast.unit.whenUsed = orders;
				cast.order();
			}
			cast.unit.whenUsed = orders;
			cast.step(WAIT_TICKS);
			assertSame(ordered, cast.unit.getCurrentBehavior());
			assertEquals(1, cast.unit.log.stream().filter(line -> line.startsWith("ENDCAST")).count());
			assertEquals(CHARGES - 1, cast.item.getCharges());
		}
	}

	@Test
	void eachOfTwoItemsUsedInARowSpendsItsOwnCharge() {
		final Cast cast = noTargetItem(0.6f);
		final CItem second = cast.addSecondItem(0.6f);
		TestObjects.set(cast.ability, "cooldown", 0f);
		cast.use(false);
		cast.unit.order(cast.game, new COrderNoTarget(0, cast.inventory.getHandleId(), OrderIds.itemUseFirst(false) + 1,
				true), true);
		cast.step(WAIT_TICKS);
		cast.assertLog(WAITED);
		assertEquals(CHARGES - 1, cast.item.getCharges());
		assertEquals(CHARGES, second.getCharges());
		cast.step(WAIT_TICKS + 1);
		assertEquals(CHARGES - 1, cast.item.getCharges());
		assertEquals(CHARGES - 1, second.getCharges());
	}

	@Test
	void anItemWhoseSpellFiresNoEndEventsIsUsedAllTheSame() {
		final Cast cast = noTargetItem(0.6f);
		cast.use(false);
		final int castId = (Integer) TestObjects.get(cast.unit.getCurrentBehavior(), "castId");
		cast.ability.getLocalStore().put(ABLocalStoreKeys.PREVENTENDEVENTS + castId, true);
		cast.step(40);
		cast.assertLog("CHANNEL@0", "CAST@12", "EFFECT@12", "action@12", "USE@12");
		assertEquals(CHARGES - 1, cast.item.getCharges());
	}

	@Test
	void aChannelledItemIsUsedWhenItsChannelBegins() {
		for (final Cast cast : Arrays.asList(item(0.6f), noTargetItem(0.6f))) {
			cast.channels = true;
			if (cast.ability instanceof CAbilityAbilityBuilderActiveNoTarget) {
				cast.use(false);
			}
			else {
				cast.unit.whenUsed = () -> {
				};
				cast.order();
			}
			cast.step(20);
			cast.assertLog("CHANNEL@0", "CAST@12", "EFFECT@12", "action@12", "USE@12");
			cast.stop();
			cast.assertLog("CHANNEL@0", "CAST@12", "EFFECT@12", "action@12", "USE@12", "ENDCAST@20");
			assertEquals(CHARGES - 1, cast.item.getCharges());
		}
	}

	@Test
	void theLastChargeTakesTheItemAwayAfterTheWait() {
		final Cast cast = noTargetItem(0.6f);
		cast.item.setCharges(1);
		// A dead item is not laid down, which would need a map.
		TestObjects.set(cast.item, "life", 0f);
		TestObjects.set(cast.item.getItemType(), "perishable", true);
		cast.use(true);
		cast.step(40);
		cast.assertLog(WAITED);
		assertNull(cast.inventory.getItemInSlot(0));
		assertSame(cast.unit.getStopBehavior(), cast.unit.getCurrentBehavior());
	}

	@Test
	void anItemWithoutATargetThatDoesNotWaitIsUsedInsideTheOrder() {
		final Cast ignoresTime = noTargetItem(0.6f);
		TestObjects.set(ignoresTime.ability, "ignoreCastTime", true);
		ignoresTime.ability.setLevel(ignoresTime.game, ignoresTime.unit, 1);
		for (final Cast cast : Arrays.asList(noTargetItem(0), new Cast(0.6f, true, true, true), ignoresTime)) {
			final CBehavior before = cast.unit.getCurrentBehavior();
			cast.use(true);
			cast.assertLog("CHANNEL@0", "CAST@0", "EFFECT@0", "action@0", "FINISH@0", "ENDCAST@0", "USE@0");
			assertSame(before, cast.unit.getCurrentBehavior());
			assertEquals(0, cast.unit.getCurrentOrderId());
			assertEquals(CHARGES - 1, cast.item.getCharges());
		}
	}

	@Test
	void aResetBeforeTheEffectLeavesTheCooldownOfThisUse() {
		for (final JassGameEventsWar3 event : Arrays.asList(JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL,
				JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT)) {
			final Cast cast = noTargetItem(0);
			cast.unit.script.put(event, () -> {
				assertEquals(0, cast.ability.getCooldownRemainingTicks(cast.game, cast.unit), event.name());
				cast.ability.resetCooldown(cast.game, cast.unit);
			});
			cast.use(false);
			assertEquals(true, cast.ability.getCooldownRemainingTicks(cast.game, cast.unit) > 0, event.name());
		}
	}

	@Test
	void aResetWhenTheSpellIsFinishedEndsTheCooldownOfThisUse() {
		for (final JassGameEventsWar3 event : Arrays.asList(JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH,
				JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST)) {
			final Cast cast = noTargetItem(0);
			cast.unit.script.put(event, () -> {
				assertEquals(true, cast.ability.getCooldownRemainingTicks(cast.game, cast.unit) > 0, event.name());
				cast.ability.resetCooldown(cast.game, cast.unit);
			});
			cast.use(false);
			assertEquals(0, cast.ability.getCooldownRemainingTicks(cast.game, cast.unit), event.name());
		}
	}

	@Test
	void anItemTakenAwayInTheFinishEventCoolsDownOnce() {
		final Cast cast = noTargetItem(0);
		final float[] left = { 0 };
		cast.unit.script.put(JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, () -> {
			left[0] = cast.ability.getCooldownRemainingTicks(cast.game, cast.unit);
			cast.ability.resetCooldown(cast.game, cast.unit);
			cast.ability.setItemAbility(null, -1);
		});
		cast.use(false);
		assertEquals(true, left[0] > 0);
		assertEquals(0, cast.ability.getCooldownRemainingTicks(cast.game, cast.unit));
	}

	/** The cooldown that would refuse it has not started yet. */
	@Test
	void aTriggerCannotUseTheItemAgainInItsOwnCast() {
		for (final JassGameEventsWar3 event : Arrays.asList(JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL,
				JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT)) {
			final Cast cast = noTargetItem(0);
			final int[] times = { 0 };
			cast.unit.script.put(event, () -> {
				if (times[0]++ < 5) {
					cast.ability.checkBeforeQueue(cast.game, cast.unit, 0, cast.ability.getBaseOrderId(), false, null);
				}
			});
			cast.use(false);
			assertEquals(1, times[0], event.name());
			cast.unit.script.clear();
			cast.unit.log.clear();
			cast.ability.resetCooldown(cast.game, cast.unit);
			cast.ability.checkBeforeQueue(cast.game, cast.unit, 0, cast.ability.getBaseOrderId(), false, null);
			assertEquals(false, cast.unit.log.isEmpty(), event.name());
		}
	}

	@Test
	void anItemUsedAsItIsPickedUpDoesNotWait() {
		final Cast cast = noTargetItem(0.6f);
		cast.ability.setItemAbility(cast.item, -1);
		cast.ability.onAdd(cast.game, cast.unit);
		assertEquals(false, cast.ability.checkBeforeQueue(cast.game, cast.unit, 0, cast.ability.getBaseOrderId(), false,
				null));
		cast.assertLog("action@0", "CHANNEL@0", "CAST@0", "EFFECT@0", "FINISH@0", "ENDCAST@0");
	}

	@Test
	void anOlderSaveLoadsAsACastThatDoesNotWait() throws Exception {
		for (final Class<?> type : Arrays.asList(CBehaviorAbilityBuilderBase.class,
				CBehaviorAbilityBuilderNoTarget.class)) {
			final Object saved = TestObjects.allocate(type);
			TestObjects.set(saved, "instant", true);
			TestObjects.set(saved, "waitsForCastTime", true);
			assertEquals(true, TestObjects.get(load(saved), "waitsForCastTime"));
			final Object fromOlder = load(saved, "waitsForCastTime");
			assertEquals(true, TestObjects.get(fromOlder, "instant"));
			assertEquals(false, TestObjects.get(fromOlder, "waitsForCastTime"));
		}
	}

	/** Through the helper of the save tests, which only their own package sees. */
	private static Object load(final Object saved, final String... missingFields) throws Exception {
		final Class<?> oldSave = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.save.InPlaceOldSave");
		final Method of = oldSave.getDeclaredMethod("of", Object.class, String.class);
		of.setAccessible(true);
		Object save = of.invoke(null, saved, "cast");
		if (missingFields.length > 0) {
			save = TestObjects.call(save, "without", new Class<?>[] { Class.class, String[].class }, saved.getClass(),
					missingFields);
		}
		return TestObjects.call(save, "loadInto", new Class<?>[] { Object.class, String.class },
				TestObjects.allocate(saved.getClass()), "cast");
	}

	@Test
	void aTargetOutOfRangeInTheBackswingDoesNotEndTheCast() {
		final Cast cast = new Cast(0.6f, false, false);
		cast.order();
		cast.step(25);
		TestObjects.set(cast.ability, "range", 50f);
		cast.step(20);
		cast.assertLog("CHANNEL@0", "CAST@12", "EFFECT@22", "action@22", "FINISH@32", "ENDCAST@32");
	}

	@Test
	void aCastThatWalksAfterItsTargetBeginsAnew() {
		final Cast cast = new Cast(0.6f, false, false);
		TestObjects.set(cast.game.getGameplayConstants(), "attackHalfAngle", 60f);
		cast.unit.setMoveBehavior(new CBehaviorMove(cast.unit));
		cast.order();
		final CBehavior behavior = cast.unit.getCurrentBehavior();
		cast.step(15);
		TestObjects.set(cast.ability, "range", 50f);
		cast.step(6);
		// The target is looked at again when the cast point ends, not before.
		assertSame(behavior, cast.unit.getCurrentBehavior());
		cast.step(2);
		assertSame(cast.unit.getMoveBehavior(), cast.unit.getCurrentBehavior());
		TestObjects.set(cast.ability, "range", 900f);
		cast.unit.log.clear();
		cast.step(14);
		cast.unit.beginBehavior(cast.game, behavior);
		cast.step(40);
		cast.assertLog("CHANNEL@38", "CAST@50", "EFFECT@60", "action@60", "FINISH@70", "ENDCAST@70");
	}

	@Test
	void aTargetThatIsGoneAtACastPointInsideAStepIsNotHit() {
		final Cast cast = new Cast(0.6f, false, false);
		cast.order();
		cast.step(15);
		// A tree with no life is no target any more.
		TestObjects.set(cast.unit.getCurrentBehavior(), "target", TestObjects.allocate(CDestructable.class));
		TestObjects.call(cast.unit.getCurrentBehavior(), "effectAtCastPoint", new Class<?>[] { CSimulation.class },
				cast.game);
		cast.assertLog("CHANNEL@0", "CAST@12", "FINISH@15", "ENDCAST@15");
		cast.assertSpent(false);
	}

	@Test
	void aCastThatNeverBeganDoesNotEnd() {
		final Cast cast = item(0.6f);
		cast.order(() -> cast.ability.setDisabled(true, CAbilityDisableType.TRIGGER));
		cast.assertLog();
		final Cast noTarget = item(0.6f).withoutTarget();
		noTarget.order(noTarget::stop);
		noTarget.assertLog();
	}

	@Test
	void aCastUnderWayInAnOlderSaveStillTellsItsEnd() throws Exception {
		for (final Class<?> type : Arrays.asList(CBehaviorAbilityBuilderBase.class,
				CBehaviorAbilityBuilderNoTarget.class)) {
			final Object saved = TestObjects.allocate(type);
			assertEquals(false, TestObjects.get(load(saved, "castEventsFired"), "castEventsFired"));
			TestObjects.set(saved, "castStartTick", 5);
			assertEquals(true, TestObjects.get(load(saved, "castEventsFired"), "castEventsFired"));
		}
	}
}
