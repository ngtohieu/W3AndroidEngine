package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.CAbilityChannel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHarmfulAreas;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitScriptPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.AbstractCAbilityItemInstantUse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.ability.ABActionResetCooldown;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorFollow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/**
 * What happens at the cast point and in which order: the effect event with the mana and the cooldown of before the cast,
 * the mana, the effect, the charge of an item, then the cooldown.
 */
class CastPointOrderTest {
	private static final War3ID ID = War3ID.fromString("AItt");
	private static final int MANA = 100;
	private static final int MANA_COST = 30;
	private static final int CHARGES = 3;
	private static final int COOLDOWN_SECONDS = 10;
	private static final int COOLDOWN_TICKS = COOLDOWN_SECONDS * 20;
	private static final String SPELL = "EVENT_UNIT_SPELL_";

	/** The ways a spell is cast that have code of their own at the cast point. */
	private enum Kind {
		TARGET, NO_TARGET, BUILDER_TARGET, BUILDER_NO_TARGET, ITEM_TARGET, ITEM_BUILDER_TARGET, ITEM_CARRIED
	}

	/** Notes the state each event sees and runs the script's answer to it. */
	private static final class ScriptedUnit extends CUnit {
		private final List<String> log = new ArrayList<>();
		private final Map<JassGameEventsWar3, Runnable> script = new EnumMap<>(JassGameEventsWar3.class);

		private ScriptedUnit(final CUnitType type) {
			super(1, 0, 0, 0, 100f, War3ID.fromString("Hpal"), 0f, MANA, 100, 0f, MANA, 270, 522, 0, type);
		}

		@Override
		public void fireSpellEvents(final CSimulation game, final JassGameEventsWar3 eventId, final CAbility ability,
				final AbilityTarget target) {
			note(game, eventId.name().substring(SPELL.length()));
			final Runnable answer = this.script.get(eventId);
			if (answer != null) {
				answer.run();
			}
		}

		@Override
		public void fireUseItemEvents(final CSimulation game, final CItem item) {
			note(game, "USE");
		}

		@Override
		public void beginCooldown(final CSimulation game, final War3ID abilityId, final float cooldownDuration) {
			super.beginCooldown(game, abilityId, cooldownDuration);
			this.log.add("cooldown " + cooldownDuration);
		}

		private void note(final CSimulation game, final String what) {
			this.log.add(what + " mana " + getMana() + ((getCooldownRemainingTicks(game, ID) > 0) ? " cooling" : ""));
		}
	}

	private static class Spell extends CAbilitySpellBase {
		private final Runnable effect;
		private int channelEnds;

		private Spell(final Runnable effect) {
			super(4, ID);
			this.effect = effect;
			setManaCost(MANA_COST);
			setCooldown(COOLDOWN_SECONDS);
			setCastRange(900);
			setTargetsAllowed(EnumSet.noneOf(CTargetType.class));
			setCastingSecondaryTags(SequenceUtils.SPELL);
			TestObjects.set(this, "code", ID);
		}

		@Override
		public void populateData(final GameObject worldEditorAbility, final int level) {
		}

		@Override
		public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
			this.effect.run();
			return false;
		}

		@Override
		public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
				final boolean interrupted) {
			this.channelEnds++;
		}

		@Override
		public int getBaseOrderId() {
			return OrderIds.blizzard;
		}

		@Override
		public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
				final boolean autoOrder, final CWidget target) {
			return null;
		}

		@Override
		public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
				final boolean autoOrder, final AbilityPointTarget point) {
			return new CBehaviorTargetSpellBase(caster, this).reset(game, point);
		}

		@Override
		public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex,
				final int orderId, final boolean autoOrder) {
			return new CBehaviorNoTargetSpellBase(caster, this).reset();
		}

		@Override
		public void onAdd(final CSimulation game, final CUnit unit) {
		}

		@Override
		protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
				final CWidget target,
				final AbilityTargetCheckReceiver<CWidget> receiver) {
			receiver.orderIdNotAccepted();
		}

		@Override
		protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
				final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
			receiver.targetOk(target);
		}

		@Override
		protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
				final AbilityTargetCheckReceiver<Void> receiver) {
			receiver.targetOk(null);
		}
	}

	/** One unit with one spell, ordered and stepped the way the unit's own update does. */
	private static final class Cast {
		private final Kind kind;
		private final CSimulation game = TestObjects.allocate(CSimulation.class);
		private final ScriptedUnit unit;
		private final AbilityPointTarget target = new AbilityPointTarget(200, 0);
		private final List<String> errors = new ArrayList<>();
		private final Map<String, List<ABAction>> reuseActions = new HashMap<>();
		private Runnable extraEffect = () -> {
		};
		private CAbility ability;
		private CItem item;
		private CAbilityInventory inventory;

		private Cast(final Kind kind) {
			this.kind = kind;
			TestObjects.set(this.game, "gameTurnTick", 100);
			TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
			TestObjects.set(this.game, "addedTimers", new ArrayList<>());
			TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
			TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
			TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
			TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(this.game, "players", new ArrayList<>(Collections.singletonList(player)));
			TestObjects.set(this.game, "simulationRenderController", quiet(SimulationRenderController.class));
			TestObjects.set(this.game, "commandErrorListener",
					Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { CommandErrorListener.class },
							(proxy, method, args) -> {
								this.errors.add(String.valueOf(args[1]));
								return null;
							}));

			final CUnitType type = TestObjects.allocate(CUnitType.class);
			TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
			TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
			TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
			TestObjects.set(type, "attacks", new ArrayList<>());
			TestObjects.set(type, "castPoint", 0.5f);
			TestObjects.set(type, "castBackswingPoint", 0.5f);
			this.unit = new ScriptedUnit(type);
			this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
			// The unit stands idle, so the order is not its first behavior.
			TestObjects.set(TestObjects.get(this.unit, "orders"), "currentBehavior", this.unit.getStopBehavior());
			makeAbility();
		}

		private void makeAbility() {
			final Runnable effect = () -> {
				this.unit.note(this.game, "effect");
				this.extraEffect.run();
			};
			switch (this.kind) {
			case BUILDER_TARGET:
			case ITEM_BUILDER_TARGET:
			case BUILDER_NO_TARGET:
				this.ability = builderSpell(effect);
				break;
			default:
				this.ability = new Spell(effect);
				break;
			}
			if (this.kind.name().startsWith("ITEM")) {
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
			this.ability.onAdd(this.game, this.unit);
		}

		@SuppressWarnings("unchecked")
		private List<CAbility>[] heldAbilities() {
			return (List<CAbility>[]) TestObjects.get(this.inventory, "itemsHeldAbilities");
		}

		private CAbility builderSpell(final Runnable effect) {
			final AbilityBuilderConfiguration config = TestObjects.allocate(AbilityBuilderConfiguration.class);
			TestObjects.set(config, "castId", "blizzard");
			TestObjects.set(config, "onEndCasting", Collections.<ABAction>singletonList(new ABAction() {
				@Override
				public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
						final int castId) {
					effect.run();
				}

				@Override
				public void generateJassEquivalent(final int indent, final JassTextGenerator generator) {
				}
			}));
			TestObjects.set(config, "reuseActions", this.reuseActions);
			final List<CAbilityTypeAbilityBuilderLevelData> level = Collections
					.singletonList(new CAbilityTypeAbilityBuilderLevelData(EnumSet.noneOf(CTargetType.class), 0, 900, 0,
							COOLDOWN_SECONDS, 0, 0, Collections.<War3ID>emptyList(), Collections.<War3ID>emptyList(),
							MANA_COST, Collections.<String>emptyList(), null, Collections.emptyList()));
			final Map<String, Object> localStore = new HashMap<>();
			localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element("AItt", new DataTable(null)));
			return (this.kind == Kind.BUILDER_NO_TARGET)
					? new CAbilityAbilityBuilderActiveNoTarget(4, ID, ID, level, config, localStore)
					: new CAbilityAbilityBuilderActivePointTarget(4, ID, ID, level, config, localStore);
		}

		private void script(final JassGameEventsWar3 event, final Runnable answer) {
			this.unit.script.put(event, answer);
		}

		private long effects() {
			return this.unit.log.stream().filter(line -> line.startsWith("effect ")).count();
		}

		private void endCooldown() {
			this.unit.beginCooldown(this.game, ID, 0);
		}

		private void order() {
			final CBehavior next;
			switch (this.kind) {
			case ITEM_CARRIED:
				AbstractCAbilityItemInstantUse.castCarried(this.game, this.unit, this.ability, MANA_COST, ID,
						COOLDOWN_SECONDS, () -> {
							this.unit.note(this.game, "effect");
							this.extraEffect.run();
						});
				return;
			case ITEM_TARGET:
			case ITEM_BUILDER_TARGET:
				next = this.inventory.begin(this.game, this.unit, 0, OrderIds.itemUseFirst(false), false, this.target);
				break;
			case NO_TARGET:
			case BUILDER_NO_TARGET:
				next = this.ability.beginNoTarget(this.game, this.unit, 0, OrderIds.blizzard, false);
				break;
			default:
				next = this.ability.begin(this.game, this.unit, 0, OrderIds.blizzard, false, this.target);
				break;
			}
			this.unit.beginBehavior(this.game, next, true);
			update();
		}

		private void step(final int steps) {
			for (int i = 0; i < steps; i++) {
				TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
				update();
			}
		}

		private void update() {
			final CBehavior current = this.unit.getCurrentBehavior();
			if (current != this.unit.getStopBehavior()) {
				final CBehavior next = current.update(this.game);
				if (this.unit.getCurrentBehavior() == current) {
					this.unit.beginBehavior(this.game, next);
				}
			}
		}

		private Cast run() {
			order();
			step(40);
			return this;
		}

		private int cooldownLeft() {
			return this.unit.getCooldownRemainingTicks(this.game, ID);
		}

		private void assertLog(final String... expected) {
			assertEquals(Arrays.asList(expected), this.unit.log);
		}
	}

	private static <T> T quiet(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> null));
	}

	@ParameterizedTest
	@EnumSource(value = Kind.class, names = { "TARGET", "NO_TARGET" })
	void aCastingTimeLastsItsWholeSteps(final Kind kind) {
		final float[] seconds = { 0.05f, 0.65f, 1.5f, 0.48f };
		final int[] steps = { 1, 13, 30, 9 };
		for (int i = 0; i < seconds.length; i++) {
			final Cast cast = new Cast(kind);
			((Spell) cast.ability).setCastingTime(seconds[i]);
			cast.order();
			int waited = 0;
			while (cast.unit.log.stream().noneMatch(line -> line.startsWith("CAST ")) && (waited < 100)) {
				cast.step(1);
				waited++;
			}
			assertEquals(steps[i], waited, seconds[i] + " s");
		}
	}

	/** The effect types a cast without a target shows on its caster, the caster's own spell or a Channel. */
	private static List<Object> artOfNoTargetCast(final boolean channel) {
		final Cast cast = new Cast(Kind.NO_TARGET);
		final List<Object> shown = new ArrayList<>();
		TestObjects.set(cast.game, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
							if (method.getName().equals("spawnTemporarySpellEffectOnUnit")) {
								shown.add(args[2]);
							}
							return null;
						}));
		if (channel) {
			final CAbilityChannel ability = new CAbilityChannel(5, ID);
			TestObjects.set(ability, "code", ID);
			cast.unit.getAbilities().remove(cast.ability);
			cast.unit.getAbilities().add(ability);
			ability.onAdd(cast.game, cast.unit);
			cast.ability = ability;
		}
		cast.run();
		return shown;
	}

	@Test
	void aChannelNeverShowsItsEffectArt() {
		assertEquals(List.of(CEffectType.EFFECT), artOfNoTargetCast(false));
		assertEquals(List.of(CEffectType.CASTER), artOfNoTargetCast(true));
	}

	@ParameterizedTest
	@EnumSource(Kind.class)
	void theCooldownStartsLast(final Kind kind) {
		final Cast cast = new Cast(kind).run();
		final List<String> expected = new ArrayList<>(Arrays.asList("CHANNEL mana 100.0", "CAST mana 100.0",
				"EFFECT mana 100.0", "effect mana 70.0"));
		if (kind == Kind.ITEM_TARGET) {
			expected.add("USE mana 70.0");
		}
		expected.addAll(Arrays.asList("cooldown 10.0", "FINISH mana 70.0 cooling", "ENDCAST mana 70.0 cooling"));
		if (kind == Kind.ITEM_BUILDER_TARGET) {
			expected.add("USE mana 70.0 cooling");
		}
		if ((kind == Kind.ITEM_TARGET) || (kind == Kind.ITEM_BUILDER_TARGET)) {
			assertEquals(CHARGES - 1, cast.item.getCharges());
		}
		cast.assertLog(expected.toArray(new String[0]));
	}

	@ParameterizedTest
	@EnumSource(Kind.class)
	void aResetInTheCastOrEffectEventLeavesTheCooldown(final Kind kind) {
		for (final JassGameEventsWar3 event : Arrays.asList(JassGameEventsWar3.EVENT_UNIT_SPELL_CAST,
				JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT)) {
			final Cast cast = new Cast(kind);
			cast.script(event, cast::endCooldown);
			cast.order();
			cast.step(kind.name().startsWith("ITEM") ? 0 : 10);
			assertEquals(COOLDOWN_TICKS, cast.cooldownLeft(), event.name());
		}
	}

	@ParameterizedTest
	@EnumSource(Kind.class)
	void aResetInTheFinishEventEndsTheCooldown(final Kind kind) {
		final Cast cast = new Cast(kind);
		cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, cast::endCooldown);
		cast.run();
		assertEquals(0, cast.cooldownLeft());
	}

	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "ITEM_CARRIED")
	void tooLittleManaSpendsNothing(final Kind kind) {
		final Cast cast = new Cast(kind);
		// The mana goes between the check at the start of the cast and the cast point.
		cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, () -> cast.unit.setMana(MANA_COST - 1));
		cast.run();
		cast.assertLog("CHANNEL mana 100.0", "CAST mana 100.0", "FINISH mana 29.0", "ENDCAST mana 29.0");
		assertEquals(1, cast.errors.size());
		if (cast.item != null) {
			assertEquals(CHARGES, cast.item.getCharges());
		}
	}

	@ParameterizedTest
	@EnumSource(Kind.class)
	void anEffectThatTakesTheAbilityAwayStillStartsItsCooldown(final Kind kind) {
		final Cast cast = new Cast(kind);
		cast.extraEffect = () -> {
			cast.unit.getAbilities().remove(cast.ability);
			cast.ability.setItemAbility(null, -1);
			if (cast.ability instanceof Spell) {
				((Spell) cast.ability).setCooldown(1);
			}
			else {
				TestObjects.set(cast.ability, "cooldown", 1f);
			}
		};
		cast.order();
		cast.step(kind.name().startsWith("ITEM") ? 0 : 10);
		assertEquals(COOLDOWN_TICKS, cast.cooldownLeft());
	}

	@ParameterizedTest
	@EnumSource(Kind.class)
	void aCasterRemovedByTheEffectGetsNoCooldown(final Kind kind) {
		final Cast cast = new Cast(kind);
		cast.extraEffect = () -> TestObjects.set(cast.unit, "removedFromGame", true);
		cast.run();
		assertFalse(cast.unit.log.contains("cooldown 10.0"));
	}

	private void stop(final Cast cast) {
		cast.unit.order(cast.game, null, false);
	}

	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "ITEM_CARRIED")
	void aCasterStoppedInTheEffectEventPaysAndHasNoEffect(final Kind kind) {
		for (final boolean placed : new boolean[] { false, true }) {
			final Cast cast = new Cast(kind);
			cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, () -> {
				if (placed) {
					CUnitScriptPlacement.endOrder(cast.unit, cast.game);
				}
				else {
					stop(cast);
				}
			});
			cast.run();
			final List<String> expected = new ArrayList<>(Arrays.asList("CHANNEL mana 100.0", "CAST mana 100.0",
					"EFFECT mana 100.0", "ENDCAST mana 100.0", "cooldown 10.0"));
			if (cast.item != null) {
				expected.add(4, "USE mana 70.0");
				assertEquals(CHARGES - 1, cast.item.getCharges());
			}
			cast.assertLog(expected.toArray(new String[0]));
			assertEquals(MANA - MANA_COST, cast.unit.getMana());
			assertSame(cast.unit.getStopBehavior(), cast.unit.getCurrentBehavior());
		}
	}

	/** Each cast spends its own charge, although the second order is given before the first cast is paid. */
	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.INCLUDE, names = { "ITEM_TARGET", "ITEM_BUILDER_TARGET" })
	void anItemUsedAgainInItsEffectEventSpendsTwoCharges(final Kind kind) {
		final Cast cast = new Cast(kind);
		cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, () -> {
			cast.unit.script.clear();
			cast.order();
		});
		cast.run();
		assertEquals(CHARGES - 2, cast.item.getCharges());
	}

	/** To be measured: that the effect of a caster paused at its cast point happens. All kinds of spells agree on it. */
	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "ITEM_CARRIED")
	void aCasterPausedInTheEffectEventPaysAndHasTheEffect(final Kind kind) {
		final Cast cast = castPausedIn(kind, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT);
		assertEquals(1, cast.effects());
		assertEquals(MANA - MANA_COST, cast.unit.getMana());
		assertEquals(COOLDOWN_TICKS, cast.cooldownLeft());
	}

	/** One of them waits in its cast until the pause ends, the others go on. */
	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "ITEM_CARRIED")
	void aCasterPausedBeforeTheEffectEventHasNoCooldownItDidNotPayFor(final Kind kind) {
		final Cast cast = castPausedIn(kind, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST);
		final int casts = (kind == Kind.BUILDER_TARGET) ? 0 : 1;
		assertEquals(casts, cast.effects());
		assertEquals(MANA - (casts * MANA_COST), cast.unit.getMana());
		assertEquals(casts * COOLDOWN_TICKS, cast.cooldownLeft());
	}

	private static Cast castPausedIn(final Kind kind, final JassGameEventsWar3 event) {
		final Cast cast = new Cast(kind);
		cast.script(event, () -> cast.unit.setPaused(true, cast.game));
		cast.order();
		cast.step(kind.name().startsWith("ITEM") ? 0 : 10);
		return cast;
	}

	/** The behavior is the same one, but it is on its way to the next cast. */
	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.INCLUDE, names = { "BUILDER_TARGET", "BUILDER_NO_TARGET" })
	void theSameSpellOrderedInItsEffectEventStartsOver(final Kind kind) {
		final Cast cast = new Cast(kind);
		cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, () -> {
			cast.unit.script.clear();
			cast.order();
		});
		cast.run();
		cast.assertLog("CHANNEL mana 100.0", "CAST mana 100.0", "EFFECT mana 100.0", "CHANNEL mana 100.0",
				"CAST mana 100.0", "cooldown 10.0", "EFFECT mana 70.0 cooling", "effect mana 40.0 cooling",
				"cooldown 10.0", "FINISH mana 40.0 cooling", "ENDCAST mana 40.0 cooling");
	}

	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "ITEM_CARRIED")
	void aCasterThatDiesInTheEffectEventIsNotAStoppedOne(final Kind kind) {
		final Cast cast = new Cast(kind);
		cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, () -> TestObjects.set(cast.unit, "life", 0f));
		cast.order();
		cast.step(10);
		assertTrue(cast.unit.log.contains("effect mana 70.0"));
	}

	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "ITEM_CARRIED")
	void aCasterStoppedInTheChannelEventCastsNothing(final Kind kind) {
		for (final boolean placed : new boolean[] { false, true }) {
			final Cast cast = new Cast(kind);
			cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, () -> {
				if (placed) {
					CUnitScriptPlacement.endOrder(cast.unit, cast.game);
				}
				else {
					stop(cast);
				}
			});
			cast.run();
			cast.assertLog("CHANNEL mana 100.0", "ENDCAST mana 100.0", "FINISH mana 100.0");
			assertEquals(MANA, cast.unit.getMana());
			assertSame(cast.unit.getStopBehavior(), cast.unit.getCurrentBehavior());
		}
	}

	@ParameterizedTest
	@EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = "ITEM_CARRIED")
	void aCasterStoppedInTheCastEventHasNoEffect(final Kind kind) {
		final Cast cast = new Cast(kind);
		cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, () -> stop(cast));
		cast.run();
		cast.assertLog("CHANNEL mana 100.0", "CAST mana 100.0", "ENDCAST mana 100.0");
		assertEquals(MANA, cast.unit.getMana());
	}

	@Test
	void anotherOrderInTheChannelEventEndsTheCastWithTheEndcastAlone() {
		for (final Kind kind : Kind.values()) {
			if (kind == Kind.ITEM_CARRIED) {
				continue;
			}
			final Cast cast = new Cast(kind);
			cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL,
					() -> cast.unit.beginBehavior(cast.game, new CBehaviorFollow(cast.unit), true));
			cast.order();
			cast.assertLog("CHANNEL mana 100.0", "ENDCAST mana 100.0");
		}
	}

	/** Nothing was channelled when the cast ended in the effect event, so there is no channel to end. */
	@Test
	void aStoppedSpellWithoutATargetEndsNoChannel() {
		final Cast cast = new Cast(Kind.NO_TARGET);
		cast.script(JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, () -> stop(cast));
		cast.run();
		assertEquals(0, ((Spell) cast.ability).channelEnds);
	}

	/** Stone Form and the ethereal forms: ready again as soon as the unit has its other form, not when it turns back. */
	@Test
	void aFormThatEndsItsOwnCooldownLeavesNone() {
		for (final boolean toOtherForm : new boolean[] { true, false }) {
			final Cast cast = new Cast(Kind.BUILDER_NO_TARGET);
			cast.reuseActions.put("onTransformExtra",
					Collections.<ABAction>singletonList(TestObjects.allocate(ABActionResetCooldown.class)));
			cast.extraEffect = () -> TestObjects.set(cast.ability, "active", toOtherForm);
			cast.run();
			assertEquals(!toOtherForm, cast.unit.log.contains("cooldown 10.0"));
		}
	}

	/** An ability of the unit itself is no pick-up; one of an item in no slot is used without an update of its own. */
	@Test
	void aSpellUsedOnPickupHandsOverAtOnceAndIsPaidOnce() {
		final Cast cast = new Cast(Kind.BUILDER_NO_TARGET);
		final CItemType itemType = TestObjects.allocate(CItemType.class);
		TestObjects.set(itemType, "activelyUsed", true);
		cast.ability.setItemAbility(new CItem(2, 0, 0, 75, War3ID.fromString("test"), itemType), -1);
		final CBehaviorAbilityBuilderNoTarget use = new CBehaviorAbilityBuilderNoTarget(cast.unit,
				((CAbilityAbilityBuilderGenericActive) cast.ability).getLocalStore(),
				(CAbilityAbilityBuilderGenericActive) cast.ability);
		use.setInstant(true);
		use.reset(false);
		cast.unit.beginBehavior(cast.game, use, true);
		cast.assertLog("EFFECT mana 100.0", "effect mana 70.0", "cooldown 10.0", "FINISH mana 70.0 cooling",
				"ENDCAST mana 70.0 cooling");
		assertSame(cast.unit.getStopBehavior(), cast.unit.getCurrentBehavior());
	}
}
