package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.buff.ABActionCreateTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorFinishTransformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABGenericTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderDupe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler.OnTransformationActions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;

/**
 * The timetable of the timed forms, run from the engine's own ability files: Metamorphosis with 1.5 s of morph and 60 s
 * of form, Chemical Rage with 0.35 s and 15 s.
 */
class TimedFormTest {
	private static final War3ID BASE_ID = War3ID.fromString("Eill");
	private static final War3ID FORM_ID = War3ID.fromString("Eilm");
	private static final String METAMORPHOSIS = "AEme";
	private static final String CHEMICAL_RAGE = "ANcr";
	private static final int START = 100;
	private static final int PER_SECOND = 20;
	/** The order is given between two steps, so the change may show a step late. */
	private static final double STEP = 0.0501;

	/** The two forms, without the upgrades and default abilities of a real map. */
	static final class Forms extends CUnitData {
		private Map<War3ID, CUnitType> types;

		Forms() {
			super(null, null, null, null, null, 0, 0);
		}

		@Override
		public int getShadowImageCount(final War3ID typeId) {
			return 0;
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
	private AbilityBuilderAbility ability;
	private final List<PrimaryTag> animations = new ArrayList<>();
	private final List<Double> changes = new ArrayList<>();
	private final EnumSet<SecondaryTag> tags = EnumSet.noneOf(SecondaryTag.class);
	private boolean flyingForm;
	private String heightSeconds = "0";
	private String lifeBonus = "0";
	private War3ID normalForm = BASE_ID;

	static CUnitType type(final War3ID id, final int life) {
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
		TestObjects.set(type, "lifeRegenType", CRegenType.ALWAYS);
		return type;
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			if (result.isInterface()) {
				return silent(result);
			}
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private static Map<String, AbilityBuilderConfiguration> configurations;

	/** The behaviors of the ability files, the inheriting ones completed from their parents. */
	private static AbilityBuilderConfiguration configuration(final String id) throws IOException {
		if (configurations == null) {
			final Map<String, AbilityBuilderConfiguration> read = new HashMap<>();
			final Map<String, AbilityBuilderParser> parsers = new HashMap<>();
			try (Reader reader = Files.newBufferedReader(Path.of("assets/abilityBehaviors/Transformations.json"))) {
				for (final AbilityBuilderParser parser : AbilityBuilderGsonBuilder.create()
						.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
					if (parser.getParentId() != null) {
						parser.updateFromParent(parsers.get(parser.getParentId()));
					}
					for (final AbilityBuilderDupe dupe : parser.getIds()) {
						parsers.put(dupe.getId(), parser);
						read.put(dupe.getId(), new AbilityBuilderConfiguration(parser, dupe));
					}
				}
			}
			configurations = read;
		}
		return configurations.get(id);
	}

	private void aHeroWith(final String abilityId, final float morphSeconds, final float formSeconds)
			throws IOException {
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "flyHeightChanges", new HashMap<>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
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
		TestObjects.set(player, "heroes", new ArrayList<>());
		TestObjects.set(player, "fogModifiers", new ArrayList<>());
		for (final String techtree : new String[] { "rawcodeToTechtreeMaxAllowed", "rawcodeToTechtreeUnlocked",
				"rawcodeToTechtreeInProgress" }) {
			TestObjects.set(player, techtree, new HashMap<>());
		}
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		final Forms forms = TestObjects.allocate(Forms.class);
		forms.types = Map.of(BASE_ID, type(BASE_ID, 1150), FORM_ID, type(FORM_ID, 1650));
		TestObjects.set(forms.types.get(BASE_ID), "abilityList", List.of(War3ID.fromString(abilityId)));
		TestObjects.set(forms.types.get(FORM_ID), "abilityList", List.of(War3ID.fromString(abilityId)));
		if (this.flyingForm) {
			TestObjects.set(forms.types.get(FORM_ID), "movementType", MovementType.FLY);
		}
		TestObjects.set(this.game, "unitData", forms);

		this.hero = new CUnit(1, 0, 1000, 1000, 1150f, BASE_ID, 0f, 1000f, 1150, 0f, 1000, 270, 522, 0,
				forms.getUnitType(BASE_ID));
		this.hero.setUnitSpecificAttacks(new ArrayList<>());
		this.hero.setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("playAnimation")) {
						this.animations.add((PrimaryTag) args[1]);
					}
					else if (method.getName().equals("addSecondaryTag")) {
						return this.tags.add((SecondaryTag) args[0]);
					}
					else if (method.getName().equals("removeSecondaryTag")) {
						return this.tags.remove(args[0]);
					}
					return method.invoke(CUnitAnimationListener.NONE, args);
				}));
		this.hero.orders.currentBehavior = this.hero.stopBehavior;
		this.game.getWorldCollision().addUnit(this.hero);

		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 0, 0, 10, formSeconds, morphSeconds,
				Collections.<War3ID>emptyList(), Collections.<War3ID>emptyList(), 0,
				List.of(this.normalForm.asStringValue(), "0", this.heightSeconds, "0", this.lifeBonus, "0", "0", "0", "0"), FORM_ID, Collections.emptyList());
		final War3ID id = War3ID.fromString(abilityId);
		this.ability = (AbilityBuilderAbility) new CAbilityTypeAbilityBuilder(id, id,
				new Element(abilityId, new DataTable(null)), Collections.singletonList(level),
				configuration(abilityId)).createAbility(4);
		this.hero.add(this.game, (CAbility) this.ability);
		this.ability.setLevel(this.game, this.hero, 1);
	}

	private void cast() {
		final int orderId = ((AbilityBuilderActiveAbility) this.ability).getBaseOrderId();
		this.hero.order(this.game, new COrderNoTarget(0, this.ability.getHandleId(), orderId, false), false);
	}

	/** Runs the game until the given time after the start and notes when the unit's type changes. */
	private void until(final double seconds) {
		final int end = START + (int) Math.round(seconds * PER_SECOND);
		while (this.game.getGameTurnTick() < end) {
			final War3ID before = this.hero.getTypeId();
			CUnitUpdate.update(this.hero, this.game);
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			noteChange(before);
		}
	}

	private void noteChange(final War3ID before) {
		if (!before.equals(this.hero.getTypeId())) {
			this.changes.add((this.game.getGameTurnTick() - START) / (double) PER_SECOND);
		}
	}

	private void stripBuffs() {
		final War3ID before = this.hero.getTypeId();
		for (final CAbility other : new ArrayList<>(this.hero.getAbilities())) {
			if (other instanceof ABGenericTimedBuff) {
				this.hero.remove(this.game, other);
			}
		}
		noteChange(before);
	}

	private void assertChanges(final double... expected) {
		assertEquals(expected.length, this.changes.size(), this.changes.toString());
		for (int i = 0; i < expected.length; i++) {
			assertEquals(expected[i], this.changes.get(i), STEP, this.changes.toString());
		}
		assertEquals((expected.length % 2) == 0 ? BASE_ID : FORM_ID, this.hero.getTypeId());
	}

	@Test
	void metamorphosisLastsItsTimeAndTheWayBack() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		cast();
		until(70);
		assertChanges(1.5, 63.0);
	}

	@Test
	void aMorphCutShortByTheLossOfItsAbilityLeavesTheOldLook() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		cast();
		until(0.7);
		assertTrue(this.tags.contains(SecondaryTag.ALTERNATE), "the morph is under way");
		this.hero.remove(this.game, (CAbility) this.ability);
		until(5);
		assertChanges();
		assertFalse(this.tags.contains(SecondaryTag.ALTERNATE), "drawn as the form it never got");
		assertEquals(PrimaryTag.STAND, this.animations.get(this.animations.size() - 1));
	}

	@Test
	void aHoveringFormRisesWithItsTypeAndNotBefore() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		TestObjects.set(this.game.getUnitData().getUnitType(BASE_ID), "hero", true);
		TestObjects.set(this.game.getUnitData().getUnitType(FORM_ID), "defaultFlyingHeight", 250f);
		cast();
		until(0.7);
		assertEquals(0f, this.hero.getFlyHeight(), 0.01f);
		until(2);
		assertEquals(250f, this.hero.getFlyHeight(), 0.01f);
	}

	private void aHeroWhoseFormFlies() throws IOException {
		this.flyingForm = true;
		this.heightSeconds = "2";
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		TestObjects.set(this.game.getUnitData().getUnitType(FORM_ID), "defaultFlyingHeight", 300f);
		this.hero.setMoveBehavior(new CBehaviorMove(this.hero));
		cast();
	}

	@Test
	void anotherTypeTakenWhileLandingDoesNotSinkIntoTheGround() throws IOException {
		aHeroWhoseFormFlies();
		until(62);
		assertTrue((this.hero.getFlyHeight() < 299) && (this.hero.getFlyHeight() > 0),
				"landing: " + this.hero.getFlyHeight());
		CUnitTypes.setTypeId(this.hero, this.game, BASE_ID, true);
		until(62.5);
		assertEquals(0f, this.hero.getFlyHeight(), 0.01f);
	}

	@Test
	void anotherTypeTakenWhileRisingStaysOnTheGround() throws IOException {
		aHeroWhoseFormFlies();
		until(1);
		assertTrue((this.hero.getFlyHeight() < 299) && (this.hero.getFlyHeight() > 0),
				"rising: " + this.hero.getFlyHeight());
		CUnitTypes.setTypeId(this.hero, this.game, BASE_ID, true);
		until(20);
		assertEquals(0f, this.hero.getFlyHeight(), 0.01f);
	}

	@Test
	void metamorphosisEndsAtOnceWithItsBuff() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		cast();
		until(10);
		this.animations.clear();
		stripBuffs();
		assertFalse(this.animations.contains(PrimaryTag.MORPH), "no way back is shown");
		until(80);
		assertChanges(1.5, 10.0);
	}

	@Test
	void chemicalRageLastsItsTimeAndTheWayBack() throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		cast();
		until(20);
		assertChanges(0.35, 15.7);
	}

	@Test
	void chemicalRageKeepsTheShareOfLifeBothWays() throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		this.hero.setLife(this.game, 575f);
		cast();
		until(5);
		assertEquals(825f, this.hero.getLife(), 0.01f);
		until(20);
		assertEquals(BASE_ID, this.hero.getTypeId());
		assertEquals(575f, this.hero.getLife(), 0.01f);
	}

	@Test
	void chemicalRageLastsAsLongWithoutItsBuff() throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		cast();
		until(5);
		stripBuffs();
		until(20);
		assertChanges(0.35, 15.7);
	}

	@Test
	void aPauseHoldsTheTimeOfTheForm() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		cast();
		until(10);
		this.hero.pauseByScript(true, this.game);
		until(30);
		this.hero.pauseByScript(false, this.game);
		until(90);
		assertChanges(1.5, 83.0);
	}

	@Test
	void aPauseHoldsTheTimeOfAFormWithoutItsBuff() throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		cast();
		until(5);
		stripBuffs();
		until(10);
		this.hero.pauseByScript(true, this.game);
		until(30);
		this.hero.pauseByScript(false, this.game);
		until(50);
		assertChanges(0.35, 35.7);
	}

	private static Object field(final Object owner, final String name) {
		for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
			try {
				final Field field = type.getDeclaredField(name);
				field.setAccessible(true);
				return field.get(owner);
			}
			catch (final NoSuchFieldException e) {
				continue;
			}
			catch (final IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
		throw new IllegalStateException(name);
	}

	/** Puts Polymorph on the hero, with what its ability file does at the end. */
	@SuppressWarnings("unchecked")
	private void polymorph(final float seconds) throws IOException {
		final AbilityBuilderParser parser;
		try (Reader reader = Files.newBufferedReader(Path.of("assets/abilityBehaviors/Polymorph.json"))) {
			parser = AbilityBuilderGsonBuilder.create().fromJson(reader, AbilityBuilderFile.class).getAbilityList()
					.get(0);
		}
		final List<ABAction> onHit = (List<ABAction>) field(parser.getOnEndCasting().get(0), "onHitActions");
		final ABAction createBuff = onHit.stream().filter(ABActionCreateTimedBuff.class::isInstance).findFirst().get();
		final Map<String, Object> store = new HashMap<>();
		final ABTimedBuff buff = new ABTimedBuff(50, War3ID.fromString("Bply"), store, null, this.hero, seconds, true,
				null, (List<ABAction>) field(createBuff, "onRemoveActions"), null, 0, false, false, true);
		buff.setStateMods(List.of(new StateModBuff(StateModBuffType.POLYMORPHED, 1)));
		this.hero.add(this.game, buff);
	}

	@Test
	void polymorphHoldsTheTimeOfTheForm() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		cast();
		until(41.5);
		polymorph(5);
		until(80);
		assertChanges(1.5, 68.0);
	}

	@Test
	void polymorphHoldsTheTimeOfAFormAboutToEnd() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		cast();
		until(61.4);
		polymorph(5);
		until(80);
		assertChanges(1.5, 68.0);
	}

	@Test
	void polymorphHoldsTheTimeOfAFormWithoutItsBuff() throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		cast();
		until(5);
		stripBuffs();
		until(6);
		polymorph(5);
		until(30);
		assertChanges(0.35, 20.7);
	}

	@Test
	void polymorphHoldsTheTimeOfAFormWithoutAButton() throws IOException {
		aFormWithoutAButton(0);
		until(4);
		polymorph(5);
		until(30);
		assertChanges(0, 15);
	}

	/** An order that goes on until something else ends it. */
	private static CBehavior lastingOrder(final List<Boolean> ends) {
		return (CBehavior) Proxy.newProxyInstance(CBehavior.class.getClassLoader(), new Class<?>[] { CBehavior.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "update":
						return proxy;
					case "isAutoOrder":
						return false;
					case "interruptable":
						return true;
					case "getHighlightOrderId":
						return OrderIds.move;
					case "end":
						ends.add((Boolean) args[1]);
						return null;
					default:
						return null;
					}
				});
	}

	@Test
	void theEndOfPolymorphEndsTheOrder() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		final List<Boolean> ends = new ArrayList<>();
		polymorph(5);
		until(1);
		final CBehavior order = lastingOrder(ends);
		this.hero.beginBehavior(this.game, order);
		until(4.9);
		assertSame(order, this.hero.getCurrentBehavior());
		until(5.1);
		assertSame(this.hero.stopBehavior, this.hero.getCurrentBehavior());
		assertEquals(List.of(true), ends);
	}

	@Test
	void theEndOfPolymorphLeavesAStunnedUnitStunned() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		final List<Boolean> ends = new ArrayList<>();
		this.hero.beginBehavior(this.game, lastingOrder(ends));
		polymorph(5);
		until(4);
		final StateModBuff stun = new StateModBuff(StateModBuffType.STUN, 1);
		this.hero.addStateModBuff(stun);
		this.hero.computeUnitState(this.game, StateModBuffType.STUN);
		until(6);
		assertEquals(OrderIds.stunned, this.hero.getCurrentBehavior().getHighlightOrderId());
		assertEquals(List.of(true), ends);
		this.hero.removeStateModBuff(stun);
		this.hero.computeUnitState(this.game, StateModBuffType.STUN);
		until(7);
		assertSame(this.hero.stopBehavior, this.hero.getCurrentBehavior());
	}

	/** An illusion leaves no body, but to scripts it is a dead unit until it is removed. */
	@Test
	void aDeadIllusionIsDeadUntilItIsRemoved() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		TestObjects.set(this.game, "removedUnits", new ArrayList<>());
		this.hero.makeIllusion(this.game, 1f, 1f, War3ID.fromString("BOmi"));
		until(1);
		this.hero.kill(this.game);
		assertTrue(this.hero.isHidden());
		for (int step = 0; step <= 48; step++) {
			assertTrue(this.hero.isUnitType(CUnitTypeJass.DEAD));
			assertFalse(this.hero.isRemovalPending());
			assertFalse(CUnitUpdate.update(this.hero, this.game), "gone at step " + step);
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
		}
		assertTrue(CUnitUpdate.update(this.hero, this.game), "removed");
	}

	@Test
	void hidingHoldsNothing() throws IOException {
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		cast();
		until(10);
		this.hero.setHidden(true);
		until(30);
		this.hero.setHidden(false);
		until(70);
		assertChanges(1.5, 63.0);
	}

	@Test
	void aLandingAddsTheTimeOfItsDescent() throws IOException {
		this.flyingForm = true;
		this.heightSeconds = "0.5";
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		this.hero.setMoveBehavior(new CBehaviorMove(this.hero));
		cast();
		until(70);
		assertChanges(0.0, 63.5);
	}

	/** The egg of a phoenix: an ability without a button gives the form at once. */
	private void aFormWithoutAButton(final float morphSeconds) throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		final AbilityBuilderConfiguration hidden = TestObjects.allocate(AbilityBuilderConfiguration.class);
		TestObjects.set(hidden, "type", AbilityBuilderType.HIDDEN);
		final War3ID id = War3ID.fromString("Aphx");
		this.ability = (AbilityBuilderAbility) new CAbilityTypeAbilityBuilder(id, id,
				new Element("Aphx", new DataTable(null)), null, hidden)
				.createAbility(5);
		final Map<String, Object> store = new HashMap<>();
		final OnTransformationActions actions = new OnTransformationActions(null, 0);
		final War3ID before = this.hero.getTypeId();
		TransformationHandler.instantTransformation(this.game, store, this.hero,
				this.game.getUnitData().getUnitType(FORM_ID), true, actions, this.ability, true, false, false);
		noteChange(before);
		TransformationHandler.createInstantTransformBackBuff(this.game, this.hero, store, this.hero,
				this.game.getUnitData().getUnitType(BASE_ID), true, actions, this.ability, null, true, morphSeconds, 10,
				false);
	}

	@Test
	void aFormWithoutAButtonLastsItsTime() throws IOException {
		for (final float morphSeconds : new float[] { 0, 0.5f }) {
			this.changes.clear();
			aFormWithoutAButton(morphSeconds);
			until(20);
			assertChanges(0, 10 + morphSeconds);
		}
	}

	@Test
	void aFormWithoutAButtonLastsAsLongWithoutItsBuff() throws IOException {
		aFormWithoutAButton(0);
		until(4);
		stripBuffs();
		this.hero.pauseByScript(true, this.game);
		until(6);
		this.hero.pauseByScript(false, this.game);
		until(20);
		assertChanges(0, 12);
	}

	@Test
	void theFormGoesWithItsAbility() throws IOException {
		for (final String id : new String[] { METAMORPHOSIS, CHEMICAL_RAGE }) {
			this.changes.clear();
			aHeroWith(id, 0.5f, 15);
			cast();
			until(5);
			final War3ID before = this.hero.getTypeId();
			this.hero.remove(this.game, this.ability);
			noteChange(before);
			until(20);
			assertChanges(0.5, 5.0);
		}
	}

	@Test
	void theFormGoesWithItsAbilityWithoutTheBuffToo() throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		cast();
		until(5);
		stripBuffs();
		until(6);
		final War3ID before = this.hero.getTypeId();
		this.hero.remove(this.game, this.ability);
		noteChange(before);
		until(20);
		assertChanges(0.35, 6.0);
	}

	/** Makes the unit a hero that can die, and both of its types use food. */
	private void readyToDie() {
		for (final War3ID id : List.of(BASE_ID, FORM_ID)) {
			final CUnitType type = this.game.getUnitData().getUnitType(id);
			TestObjects.set(type, "primaryAttribute", CPrimaryAttribute.AGILITY);
			TestObjects.set(type, "heroProperNames", new ArrayList<>());
			TestObjects.set(type, "hero", true);
			TestObjects.set(type, "foodUsed", id.equals(FORM_ID) ? 5 : 3);
		}
		this.hero.add(this.game, new CAbilityHero(60, List.of()));
		assertTrue(this.hero.isHero());
	}

	private void die() {
		final War3ID before = this.hero.getTypeId();
		this.hero.kill(this.game);
		noteChange(before);
		assertTrue(this.hero.isDead());
	}

	private void assertDeadAndFree() {
		assertTrue(this.hero.isDead());
		assertEquals(BASE_ID, this.hero.getRevivedTypeId(), "the altar takes the order");
		assertEquals(0, this.game.getPlayer(0).getFoodUsed());
	}

	@Test
	void aHeroThatDiesWhileItChangesBackHasLeftTheForm() throws IOException {
		for (final String id : new String[] { METAMORPHOSIS, CHEMICAL_RAGE }) {
			this.changes.clear();
			aHeroWith(id, 0.5f, 15);
			readyToDie();
			cast();
			until(id.equals(CHEMICAL_RAGE) ? 15.7 : 15.8);
			assertEquals(FORM_ID, this.hero.getTypeId());
			die();
			assertDeadAndFree();
			until(20);
			assertChanges(0.5);
			assertDeadAndFree();
			this.hero.leaveFormOfDeath(this.game);
			assertEquals(BASE_ID, this.hero.getTypeId());
		}
	}

	/** Brought back it counts as what it is again, not as the form it died in. */
	@Test
	void aRevivedHeroCountsInItsOwnType() throws IOException {
		for (final boolean byAltar : new boolean[] { false, true }) {
			this.changes.clear();
			aHeroWith(METAMORPHOSIS, 0.5f, 15);
			readyToDie();
			final CPlayer player = this.game.getPlayer(0);
			player.addTechtreeUnlocked(this.game, BASE_ID);
			TestObjects.set(this.game, "regionManager",
					new CRegionManager(new Rectangle(0, 0, 2048, 2048), this.game.getPathingGrid()));
			cast();
			until(15.8);
			assertEquals(FORM_ID, this.hero.getTypeId());
			assertEquals(1, player.getTechtreeUnlocked(FORM_ID));
			die();
			assertEquals(0, player.getTechtreeUnlocked(FORM_ID) + player.getTechtreeUnlocked(BASE_ID));
			until(20);
			if (byAltar) {
				this.hero.reviveHeroAt(this.game, this.hero, 1, 1, 0);
			}
			else {
				this.hero.reviveHeroAtPoint(this.game, 1000, 1000, false);
			}
			assertEquals(BASE_ID, this.hero.getTypeId());
			assertEquals(1, player.getTechtreeUnlocked(BASE_ID));
			assertEquals(0, player.getTechtreeUnlocked(FORM_ID));
		}
	}

	@Test
	void aHeroWithoutAButtonThatDiesWhileItChangesBackHasLeftTheForm() throws IOException {
		aFormWithoutAButton(0.5f);
		readyToDie();
		until(10.2);
		assertEquals(FORM_ID, this.hero.getTypeId());
		die();
		assertDeadAndFree();
		until(20);
		assertChanges(0, 10.2);
		assertDeadAndFree();
	}

	@Test
	void aHeroThatDiesInAFormWithoutItsBuffHasLeftTheForm() throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		readyToDie();
		cast();
		until(5);
		stripBuffs();
		until(6);
		die();
		assertDeadAndFree();
		until(20);
		assertChanges(0.35);
		assertDeadAndFree();

		this.changes.clear();
		aFormWithoutAButton(0);
		readyToDie();
		until(4);
		stripBuffs();
		until(6);
		die();
		assertDeadAndFree();
		until(20);
		assertChanges(0, 6);
		assertDeadAndFree();
	}

	@Test
	void aUnitRemovedWhileItChangesBackStaysGone() throws IOException {
		for (final String id : new String[] { METAMORPHOSIS, CHEMICAL_RAGE }) {
			this.changes.clear();
			aHeroWith(id, 0.5f, 15);
			readyToDie();
			cast();
			until(15.7);
			this.game.getWorldCollision().removeUnit(this.hero);
			TestObjects.set(this.hero, "removedFromGame", true);
			for (int step = 0; step < (3 * PER_SECOND); step++) {
				TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
				this.game.fireDueTimers();
			}
			assertEquals(FORM_ID, this.hero.getTypeId());
			assertEquals(5, this.game.getPlayer(0).getFoodUsed());
			final List<CUnit> found = new ArrayList<>();
			this.game.getWorldCollision().enumUnitsInRect(new Rectangle(0, 0, 2048, 2048), unit -> found.add(unit));
			assertEquals(List.of(), found);
		}
	}

	/** Each way a form can end: at once, and with the morph of a slow one. */
	@Test
	void aFormCastAgainAsItsWayBackBeginsLastsItsWholeTime() throws IOException {
		aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
		cast();
		until(15.35);
		// what a script can do: the button works in the form, with no cooldown
		((CAbility) this.ability).setDisabled(false, CAbilityDisableType.ABILITYINTERNAL);
		this.hero.resetCooldowns();
		cast();
		assertTrue(this.hero.getCurrentBehavior() instanceof CBehaviorFinishTransformation);
		until(16);
		assertEquals(FORM_ID, this.hero.getTypeId());
		until(29);
		assertEquals(FORM_ID, this.hero.getTypeId());
		until(35);
		// The way back is over a step before the new change.
		assertChanges(0.35, 15.65, 15.7, 31.0);
	}

	@Test
	void aFormGivenAgainOnTheWayBackLastsItsWholeTime() throws IOException {
		for (final boolean slow : new boolean[] { false, true }) {
			this.changes.clear();
			aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
			cast();
			until(15.5);
			giveFormAgain(slow, 0.35f, 15);
			until(40);
			assertChanges(0.35, 30.85);
		}
	}

	private void giveFormAgain(final boolean slow, final float morphSeconds, final float formSeconds) {
		final CUnitType base = this.game.getUnitData().getUnitType(BASE_ID);
		final OnTransformationActions actions = new OnTransformationActions(null, 0);
		if (slow) {
			TransformationHandler.createSlowTransformBackBuff(this.game, this.hero, new HashMap<>(), this.hero, base,
					true, actions, this.ability, null, true, morphSeconds, formSeconds, false, false, false, false, false,
					0, 0, 0);
		}
		else {
			TransformationHandler.createInstantTransformBackBuff(this.game, this.hero, new HashMap<>(), this.hero, base,
					true, actions, this.ability, null, true, morphSeconds, formSeconds, false);
		}
	}

	@Test
	void aFormGivenAgainLastsItsWholeTime() throws IOException {
		for (final boolean slow : new boolean[] { false, true }) {
			this.changes.clear();
			aHeroWith(CHEMICAL_RAGE, 0.35f, 15);
			cast();
			until(5);
			stripBuffs();
			until(11);
			giveFormAgain(slow, 0.35f, 15);
			until(40);
			assertChanges(0.35, 26.35);
		}
	}

	@Test
	void aFormWithoutAButtonGivenAgainLastsItsWholeTime() throws IOException {
		aFormWithoutAButton(0);
		until(4);
		stripBuffs();
		TransformationHandler.createInstantTransformBackBuff(this.game, this.hero, new HashMap<>(), this.hero,
				this.game.getUnitData().getUnitType(BASE_ID), true, new OnTransformationActions(null, 0), this.ability,
				null, true, 0, 10, false);
		until(20);
		assertChanges(0, 14);
	}

	/** A hero the ability of another type was given to: Metamorphosis with 500 life. */
	private void aHeroOfAnotherType() throws IOException {
		this.normalForm = War3ID.fromString("Edem");
		this.lifeBonus = "500";
		TestObjects.set(this, "changes", new ArrayList<>());
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		readyToDie();
	}

	@Test
	void aHeroOfAnotherTypeKeepsItAndGetsTheLife() throws IOException {
		aHeroOfAnotherType();
		cast();
		until(1);
		assertEquals(1150, this.hero.getMaximumLife());
		until(2);
		assertEquals(1650, this.hero.getMaximumLife());
		until(60);
		assertEquals(1650, this.hero.getMaximumLife());
		until(70);
		assertEquals(1150, this.hero.getMaximumLife());
		assertChanges();
		assertFalse(this.animations.contains(PrimaryTag.MORPH));
		cast();
		until(73);
		assertEquals(1650, this.hero.getMaximumLife());
		assertChanges();
	}

	@Test
	void aHeroOfAnotherTypeLosesTheLifeWithTheBuffTheAbilityAndItsLife() throws IOException {
		aHeroOfAnotherType();
		cast();
		until(10);
		stripBuffs();
		assertEquals(1150, this.hero.getMaximumLife());
		until(80);
		assertEquals(1150, this.hero.getMaximumLife());

		for (final double lost : new double[] { 10, 62 }) {
			aHeroOfAnotherType();
			cast();
			until(lost);
			assertEquals(1650, this.hero.getMaximumLife());
			this.hero.remove(this.game, (CAbility) this.ability);
			assertEquals(1150, this.hero.getMaximumLife(), "lost after " + lost);
			until(80);
			assertEquals(1150, this.hero.getMaximumLife());
			assertChanges();
		}
	}

	@Test
	void aHeroOfAnotherTypeIsRevivedWithoutTheLife() throws IOException {
		for (final double death : new double[] { 1, 10, 62 }) {
			aHeroOfAnotherType();
			cast();
			until(death);
			die();
			until(80);
			this.hero.leaveFormOfDeath(this.game);
			assertEquals(1150, this.hero.getMaximumLife(), "died after " + death);
			assertChanges();
		}
	}

	@Test
	void anotherCastOfAHeroOfAnotherTypeTakesTheLifeAwayAgain() throws IOException {
		aHeroOfAnotherType();
		cast();
		until(10);
		cast();
		until(12);
		assertEquals(1150, this.hero.getMaximumLife());
		until(80);
		assertEquals(1150, this.hero.getMaximumLife());
		assertChanges();
	}

	@Test
	void aHeroOfTheNormalFormChangesAndGetsTheLife() throws IOException {
		this.lifeBonus = "500";
		aHeroWith(METAMORPHOSIS, 1.5f, 60);
		readyToDie();
		cast();
		until(10);
		assertEquals(FORM_ID, this.hero.getTypeId());
		assertEquals(2150, this.hero.getMaximumLife());
		until(70);
		assertEquals(1150, this.hero.getMaximumLife());
		assertChanges(1.5, 63.0);
	}
}
