package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorFinishTransformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.COrderStartTransformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABCallbackRawBoolean;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler.OnTransformationActions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderSpecialDisplayFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * What a script's pause does to a unit in the middle of something: a morph ordered in the moment before it still ends
 * in the other form, and a walk ends in a stand.
 */
class MorphThroughPauseTest {
	private static final War3ID BASE_ID = War3ID.fromString("Eill");
	private static final War3ID DEMON_ID = War3ID.fromString("Eilm");
	private static final War3ID MORPH_ID = War3ID.fromString("AEme");
	private static final int THREE_SECONDS = 60;
	private static final float MORPH_SECONDS = 1.5f;

	/** The two forms, without the upgrades and default abilities of a real map. */
	static final class Forms extends CUnitData {
		private Map<War3ID, CUnitType> types;

		Forms() {
			super(null, null, null, null, null, 0, 0);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return this.types.get(rawcode);
		}

		@Override
		public float[] getTintingColor(final War3ID rawcode) {
			return new float[] { 1, 1, 1, 1 };
		}

		@Override
		public void applyPlayerUpgradesToUnit(final CSimulation simulation, final int playerIndex,
				final CUnitType unitTypeInstance, final CUnit unit) {
		}

		@Override
		public void unapplyPlayerUpgradesToUnit(final CSimulation simulation, final int playerIndex,
				final CUnitType unitTypeInstance, final CUnit unit) {
		}

		@Override
		public void addMissingDefaultAbilitiesToUnit(final CSimulation simulation,
				final HandleIdAllocator handleIdAllocator, final CUnitType unitTypeInstance,
				final boolean resetMana, final int manaInitial, final float speed, final CUnit unit) {
		}
	}

	private CSimulation game;
	private CUnit hero;
	private CAbilityAbilityBuilderActiveNoTarget morph;
	private Map<String, Object> localStore;

	private static CUnitType type(final War3ID id, final int life) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", id);
		TestObjects.set(type, "maxLife", life);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.HERO);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "abilityList", new ArrayList<>());
		TestObjects.set(type, "dependencyOr", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "speed", 270);
		TestObjects.set(type, "maxSpeed", 522);
		TestObjects.set(type, "minSpeed", 1);
		return type;
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	@BeforeEach
	void aHeroThatCanMorph() throws IOException {
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "flyHeightChanges", new HashMap<>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "gameplayConstants", new CGameplayConstants(new DataTable(StringBundle.EMPTY) {
			{
				put("Misc", new Element("Misc", this));
			}
		}));
		TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "spellEffectListeners", new ArrayList<>());
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<>());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f));
		final War3MapWpm openGround = new War3MapWpm(null);
		openGround.getSize()[0] = 64;
		openGround.getSize()[1] = 64;
		openGround.setPathing(new short[64 * 64]);
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(openGround, new float[] { 0, 0 }));
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<>());
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<>());
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(player, "disabledAbilities", new HashSet<>());
		TestObjects.set(player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
		TestObjects.set(player, "scores", new int[CPlayerScore.VALUES.length]);
		for (final String techtree : new String[] { "rawcodeToTechtreeMaxAllowed", "rawcodeToTechtreeUnlocked",
				"rawcodeToTechtreeInProgress" }) {
			TestObjects.set(player, techtree, new HashMap<>());
		}
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		final Forms forms = TestObjects.allocate(Forms.class);
		forms.types = Map.of(BASE_ID, type(BASE_ID, 1150), DEMON_ID, type(DEMON_ID, 1650));
		TestObjects.set(this.game, "unitData", forms);

		this.hero = new CUnit(1, 0, 1000, 1000, 1150f, BASE_ID, 0f, 100f, 1150, 0f, 100, 270, 522, 0, forms.getUnitType(BASE_ID));
		this.hero.setUnitSpecificAttacks(new ArrayList<>());
		this.hero.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.hero.orders.currentBehavior = this.hero.stopBehavior;
		this.game.getWorldCollision().addUnit(this.hero);

		final AbilityBuilderConfiguration config = TestObjects.allocate(AbilityBuilderConfiguration.class);
		TestObjects.set(config, "castId", "metamorphosis");
		TestObjects.set(config, "onEndCasting", Collections.<ABAction>singletonList(new ABAction() {
			@Override
			public void runAction(final CSimulation simulation, final CUnit caster, final Map<String, Object> store,
					final int castId) {
				store.put(ABLocalStoreKeys.NEWBEHAVIOR, finish());
			}

			@Override
			public void generateJassEquivalent(final int indent, final JassTextGenerator generator) {
			}
		}));
		final AbilityBuilderSpecialDisplayFields display = TestObjects.allocate(AbilityBuilderSpecialDisplayFields.class);
		final ABCallbackRawBoolean instant = new ABCallbackRawBoolean();
		TestObjects.set(instant, "value", true);
		TestObjects.set(display, "instantCast", instant);
		TestObjects.set(config, "displayFields", display);
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 0, 0, 10, 0, MORPH_SECONDS, Collections.<War3ID>emptyList(),
				Collections.<War3ID>emptyList(), 0, Collections.<String>emptyList(), DEMON_ID, Collections.emptyList());
		this.localStore = new HashMap<>();
		this.localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element("AEme", new DataTable(null)));
		this.morph = new CAbilityAbilityBuilderActiveNoTarget(4, MORPH_ID, MORPH_ID, Collections.singletonList(level),
				config, this.localStore);
		this.hero.add(this.game, (CAbility) this.morph);
		this.morph.setLevel(this.game, this.hero, 1);
	}

	private CBehaviorFinishTransformation finish() {
		return new CBehaviorFinishTransformation(this.hero, this.localStore, this.hero, this.morph,
				this.game.getUnitData().getUnitType(DEMON_ID), true,
				new OnTransformationActions(0, 0, null, null, null, 1), true, this.morph.getBaseOrderId(), false, 0,
				MORPH_SECONDS, 0, 0, 0, false, false, null, this.game.getUnitData().getUnitType(BASE_ID), false);
	}

	private void orderMorph() {
		this.hero.order(this.game, new COrderNoTarget(0, this.morph.getHandleId(), this.morph.getBaseOrderId(), false),
				false);
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			CUnitUpdate.update(this.hero, this.game);
		}
	}

	private void assertForm(final War3ID typeId, final int life) {
		assertEquals(typeId, this.hero.getTypeId());
		assertEquals(life, this.hero.getMaximumLife());
		assertEquals(life, this.hero.getLife(), 0.01f);
	}

	@Test
	void aMorphOrderedJustBeforeThePauseEndsDuringIt() {
		orderMorph();
		this.hero.pauseByScript(true, this.game);
		steps(Math.round(MORPH_SECONDS / 0.05f) - 2);
		assertForm(BASE_ID, 1150);
		steps(THREE_SECONDS);
		assertForm(DEMON_ID, 1650);
		assertTrue(this.hero.isPaused());
	}

	@Test
	void anOrderQueuedBehindTheMorphWaitsForTheEndOfThePause() {
		final int[] begun = { 0 };
		orderMorph();
		this.hero.orders.orderQueue.add((COrder) Proxy.newProxyInstance(COrder.class.getClassLoader(),
				new Class<?>[] { COrder.class }, (proxy, method, args) -> {
					if (method.getName().equals("begin")) {
						begun[0]++;
						return this.hero.stopBehavior;
					}
					return method.getReturnType() == int.class ? (Object) 0
							: method.getReturnType() == boolean.class ? (Object) false : null;
				}));
		this.hero.pauseByScript(true, this.game);
		steps(THREE_SECONDS);
		assertForm(DEMON_ID, 1650);
		assertEquals(0, begun[0]);
		this.hero.pauseByScript(false, this.game);
		steps(1);
		assertEquals(1, begun[0]);
		assertEquals(this.hero.stopBehavior, this.hero.getCurrentBehavior());
	}

	@Test
	void aPauseInTheMiddleOfAMorphDoesNotLengthenIt() {
		orderMorph();
		steps(10);
		this.hero.pauseByScript(true, this.game);
		steps(THREE_SECONDS);
		assertForm(DEMON_ID, 1650);
	}

	@Test
	void aMorphOrderedDuringThePauseWaitsForItsEnd() {
		this.hero.pauseByScript(true, this.game);
		orderMorph();
		steps(THREE_SECONDS);
		assertForm(BASE_ID, 1150);
		this.hero.pauseByScript(false, this.game);
		steps(THREE_SECONDS);
		assertForm(DEMON_ID, 1650);
	}

	@Test
	void aFormThatRunsOutDuringThePauseWaitsForItsEnd() {
		this.hero.pauseByScript(true, this.game);
		this.hero.order(this.game, new COrderStartTransformation(finish(), this.morph.getBaseOrderId()), false);
		assertTrue(this.hero.getCurrentBehavior() instanceof CBehaviorFinishTransformation);
		steps(THREE_SECONDS);
		assertForm(BASE_ID, 1150);
		this.hero.pauseByScript(false, this.game);
		steps(5);
		this.hero.pauseByScript(true, this.game);
		steps(THREE_SECONDS);
		assertForm(DEMON_ID, 1650);
	}

	@Test
	void anotherKindOfPauseHoldsTheMorph() {
		orderMorph();
		this.hero.setPaused(true, this.game);
		steps(THREE_SECONDS);
		assertForm(BASE_ID, 1150);
	}

	@Test
	void aMorphWithoutAPauseIsAsBefore() {
		orderMorph();
		steps(THREE_SECONDS);
		assertForm(DEMON_ID, 1650);
	}

	/** The animations the hero is told to play from now on. */
	private List<PrimaryTag> watchAnimations() {
		final List<PrimaryTag> played = new ArrayList<>();
		this.hero.setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(
				CUnitAnimationListener.class.getClassLoader(), new Class<?>[] { CUnitAnimationListener.class },
				(proxy, method, args) -> {
					if (method.getName().equals("playAnimation") && (args[1] instanceof PrimaryTag)) {
						played.add((PrimaryTag) args[1]);
					}
					return method.getReturnType() == boolean.class ? (Object) false : null;
				}));
		played.clear();
		return played;
	}

	@Test
	void aWalkingUnitStandsWhenAScriptPausesIt() {
		final List<PrimaryTag> played = watchAnimations();
		this.hero.markWalked(this.game.getGameTurnTick());
		this.hero.pauseByScript(true, this.game);
		assertEquals(List.of(PrimaryTag.STAND), played);
		this.hero.pauseByScript(true, this.game);
		assertEquals(List.of(PrimaryTag.STAND), played);
	}

	@Test
	void aUnitThatStandsKeepsItsAnimationInAPause() {
		final List<PrimaryTag> played = watchAnimations();
		this.hero.pauseByScript(true, this.game);
		assertEquals(List.of(), played);
	}

	@Test
	void anAnimationAScriptSetOnAWalkingUnitGoesOnInAPause() {
		final List<PrimaryTag> played = watchAnimations();
		final COrder order = new COrderNoTarget(0, 0, 0, false);
		this.hero.orders.lastStartedOrder = order;
		this.hero.holdScriptAnimation();
		this.hero.markWalked(this.game.getGameTurnTick());
		this.hero.pauseByScript(true, this.game);
		assertEquals(List.of(), played);
	}
}
