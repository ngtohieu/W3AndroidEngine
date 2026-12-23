package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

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

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHarmfulAreas;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveFlexTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABCallbackRawBoolean;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderSpecialConfigFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderSpecialDisplayFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorFollow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The item spell that takes a target or none, by its data: it waits and casts like the other item spells. */
class FlexItemCastingTimeTest {
	private static final War3ID ID = War3ID.fromString("AItt");
	private static final int FIRST_TICK = 100;
	private static final int MANA = 100;
	private static final int MANA_COST = 30;
	private static final int CHARGES = 3;

	private static final class RecordingUnit extends CUnit {
		private final List<String> log = new ArrayList<>();

		private RecordingUnit(final CUnitType type) {
			super(1, 0, 0, 0, 100f, War3ID.fromString("Hpal"), 0f, MANA, 100, 0f, MANA, 270, 522, 0, type);
		}

		@Override
		public void fireSpellEvents(final CSimulation game, final JassGameEventsWar3 eventId, final CAbility ability,
				final AbilityTarget target) {
			note(game, eventId.name().substring("EVENT_UNIT_SPELL_".length()));
		}

		@Override
		public void fireUseItemEvents(final CSimulation game, final CItem item) {
			note(game, "USE");
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
		}

		private void note(final CSimulation game, final String what) {
			this.log.add(what + "@" + (game.getGameTurnTick() - FIRST_TICK));
		}
	}

	private static final class Cast {
		private final CSimulation game = TestObjects.allocate(CSimulation.class);
		private final RecordingUnit unit;
		private final CAbilityAbilityBuilderActiveFlexTarget ability;
		private final boolean pointTarget;
		private CItem item;
		private CAbilityInventory inventory;

		/** @param slot the inventory slot of the item, -1 for one that is picked up, null for a spell of the unit itself */
		private Cast(final float castTime, final boolean pointTarget, final Integer slot, final boolean castless) {
			this.pointTarget = pointTarget;
			TestObjects.set(this.game, "gameTurnTick", FIRST_TICK);
			TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
			TestObjects.set(this.game, "addedTimers", new ArrayList<>());
			TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
			TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
			TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(this.game, "players", new ArrayList<>(Collections.singletonList(player)));
			TestObjects.set(this.game, "simulationRenderController",
					Proxy.newProxyInstance(getClass().getClassLoader(),
							new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> null));

			final CUnitType type = TestObjects.allocate(CUnitType.class);
			TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
			TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
			TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
			TestObjects.set(type, "attacks", new ArrayList<>());
			TestObjects.set(type, "castPoint", 0.5f);
			TestObjects.set(type, "castBackswingPoint", 0.5f);
			this.unit = new RecordingUnit(type);
			this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
			// The unit stands idle, so the order is not its first behavior.
			TestObjects.set(TestObjects.get(this.unit, "orders"), "currentBehavior", this.unit.getStopBehavior());

			this.ability = ability(castTime, castless);
			final Map<Integer, CAbility> abilities = new HashMap<>();
			abilities.put(this.ability.getHandleId(), this.ability);
			if (slot != null) {
				final CItemType itemType = TestObjects.allocate(CItemType.class);
				TestObjects.set(itemType, "numberOfCharges", CHARGES);
				TestObjects.set(itemType, "activelyUsed", true);
				this.item = new CItem(2, 0, 0, 75, War3ID.fromString("test"), itemType);
				this.ability.setItemAbility(this.item, slot);
				this.inventory = new CAbilityInventory(3, ID, ID, true, true, true, true, 6, Collections.emptyList());
				if (slot >= 0) {
					((CItem[]) TestObjects.get(this.inventory, "itemsHeld"))[slot] = this.item;
					heldAbilities()[slot].add(this.ability);
				}
				this.unit.getAbilities().add(this.inventory);
				abilities.put(this.inventory.getHandleId(), this.inventory);
			}
			TestObjects.set(this.game, "handleIdToAbility", abilities);
			this.unit.getAbilities().add(this.ability);
			this.ability.onAdd(this.game, this.unit);
		}

		@SuppressWarnings("unchecked")
		private List<CAbility>[] heldAbilities() {
			return (List<CAbility>[]) TestObjects.get(this.inventory, "itemsHeldAbilities");
		}

		private CAbilityAbilityBuilderActiveFlexTarget ability(final float castTime, final boolean castless) {
			final AbilityBuilderConfiguration config = TestObjects.allocate(AbilityBuilderConfiguration.class);
			TestObjects.set(config, "castId", "blizzard");
			TestObjects.set(config, "onEndCasting", Collections.<ABAction>singletonList(new ABAction() {
				@Override
				public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
						final int castId) {
					((RecordingUnit) caster).note(game, "action");
				}

				@Override
				public void generateJassEquivalent(final int indent, final JassTextGenerator generator) {
				}
			}));
			final AbilityBuilderSpecialConfigFields special = TestObjects
					.allocate(AbilityBuilderSpecialConfigFields.class);
			TestObjects.set(special, "targetedSpell", Collections.singletonList(always(this.pointTarget)));
			TestObjects.set(special, "pointTargeted", Collections.singletonList(always(this.pointTarget)));
			TestObjects.set(config, "specialFields", special);
			if (castless) {
				final AbilityBuilderSpecialDisplayFields display = TestObjects
						.allocate(AbilityBuilderSpecialDisplayFields.class);
				final ABCallbackRawBoolean yes = new ABCallbackRawBoolean();
				TestObjects.set(yes, "value", true);
				TestObjects.set(display, "castlessNoTarget", yes);
				TestObjects.set(config, "displayFields", display);
			}
			final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
					EnumSet.noneOf(CTargetType.class), 0, 900, castTime, 10, 0, 0, Collections.<War3ID>emptyList(),
					Collections.<War3ID>emptyList(), MANA_COST, Collections.<String>emptyList(), null,
					Collections.emptyList());
			final Map<String, Object> localStore = new HashMap<>();
			localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element("AItt", new DataTable(null)));
			return new CAbilityAbilityBuilderActiveFlexTarget(4, ID, ID, Collections.singletonList(level), config,
					localStore);
		}

		private static ABCondition always(final boolean value) {
			return new ABCondition() {
				@Override
				public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
						final int castId) {
					return value;
				}

				@Override
				public String generateJassEquivalent(final JassTextGenerator generator) {
					return null;
				}
			};
		}

		private Cast order() {
			final CAbility ordered = (this.item != null) ? this.inventory : this.ability;
			final int orderId = (this.item != null) ? OrderIds.itemUseFirst(false) : this.ability.getBaseOrderId();
			if (this.pointTarget) {
				this.unit.beginBehavior(this.game,
						ordered.begin(this.game, this.unit, 0, orderId, false, new AbilityPointTarget(200, 0)), true);
				updateCast();
			}
			else {
				this.unit.order(this.game, new COrderNoTarget(0, ordered.getHandleId(), orderId, false), false);
			}
			return this;
		}

		private Cast step(final int steps) {
			for (int i = 0; i < steps; i++) {
				TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
				updateCast();
			}
			return this;
		}

		private void updateCast() {
			final CBehavior current = this.unit.getCurrentBehavior();
			if (current != this.unit.getStopBehavior()) {
				this.unit.beginBehavior(this.game, current.update(this.game));
			}
		}

		private void assertLog(final String... expected) {
			assertEquals(Arrays.asList(expected), this.unit.log);
		}

		private void assertSpent(final boolean spent) {
			assertEquals(spent ? MANA - MANA_COST : MANA, this.unit.getMana());
			assertEquals(spent ? CHARGES - 1 : CHARGES, this.item.getCharges());
		}
	}

	private static Cast item(final float castTime, final boolean pointTarget) {
		return new Cast(castTime, pointTarget, 0, false);
	}

	@Test
	void theItemIsUsedAfterItsCastingTime() {
		for (final boolean pointTarget : new boolean[] { false, true }) {
			final Cast cast = item(0.6f, pointTarget).order().step(11);
			cast.assertLog("CHANNEL@0");
			cast.assertSpent(false);
			cast.step(40);
			cast.assertLog("CHANNEL@0", "CAST@12", "EFFECT@12", "action@12", "FINISH@12", "ENDCAST@12", "USE@12");
			cast.assertSpent(true);
		}
	}

	@Test
	void theWaitTakesTheOrderOfTheItem() {
		final Cast cast = item(0.6f, false).order();
		assertEquals(OrderIds.itemUseFirst(false), cast.unit.getCurrentOrderId());
		// As the native that uses an item does.
		cast.ability.startCooldown(cast.game, cast.unit);
		cast.step(40);
		assertEquals(0, cast.unit.getCurrentOrderId());
		cast.assertSpent(true);
	}

	@Test
	void anItemWithATargetHasNoCastPointAndNoBackswing() {
		final Cast cast = item(0, true).order();
		cast.assertLog("CHANNEL@0", "CAST@0", "EFFECT@0", "action@0", "FINISH@0", "ENDCAST@0", "USE@0");
		cast.assertSpent(true);
	}

	@Test
	void theItemIsKeptWhenTheWaitIsInterrupted() {
		final Cast stopped = item(0.6f, false).order().step(10);
		stopped.unit.order(stopped.game, new COrderNoTarget(0, 0, OrderIds.stop, false), false);
		final Cast moved = item(0.6f, false).order().step(10);
		moved.unit.beginBehavior(moved.game, new CBehaviorFollow(moved.unit), true);
		moved.unit.beginBehavior(moved.game, moved.unit.getStopBehavior(), true);
		final Cast lost = item(0.6f, false).order().step(10);
		// A dead item is not laid down, which would need a map.
		TestObjects.set(lost.item, "life", 0f);
		lost.inventory.dropItem(lost.game, lost.unit, 0, 0, 0, false);
		assertSame(lost.unit.getStopBehavior(), lost.unit.getCurrentBehavior());
		for (final Cast cast : Arrays.asList(stopped, moved, lost)) {
			cast.step(40);
			cast.assertLog("CHANNEL@0", "ENDCAST@10");
			cast.assertSpent(false);
		}
	}

	@Test
	void anItemWithoutAWaitActsInsideTheOrder() {
		for (final Cast cast : Arrays.asList(item(0, false), new Cast(0.6f, false, 0, true))) {
			cast.order();
			assertSame(cast.unit.getStopBehavior(), cast.unit.getCurrentBehavior());
			cast.assertLog("CHANNEL@0", "CAST@0", "EFFECT@0", "action@0", "FINISH@0", "ENDCAST@0", "USE@0");
			cast.assertSpent(true);
		}
	}

	@Test
	void anItemUsedAsItIsPickedUpDoesNotWait() {
		final Cast cast = new Cast(0.6f, false, -1, false);
		assertEquals(false, cast.ability.checkBeforeQueue(cast.game, cast.unit, 0, cast.ability.getBaseOrderId(), false,
				null));
		cast.assertLog("action@0");
	}

	@Test
	void aSpellOfTheUnitItselfKeepsItsCastPoint() {
		for (final boolean pointTarget : new boolean[] { false, true }) {
			new Cast(0.6f, pointTarget, null, false).order().step(40).assertLog("CHANNEL@0", "CAST@12", "EFFECT@22",
					"action@22", "FINISH@32", "ENDCAST@32");
		}
	}
}
