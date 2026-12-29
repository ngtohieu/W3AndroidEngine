package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHarmfulAreas;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType.UpgradeLevel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityLightningShield;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderNoIcon;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderPassive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilitySpikedBarricades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectTechMaxAllowed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemGlyph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectSpikedBarricades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/**
 * The natives that set, add and lower an upgrade, called as a script calls them, on a simulation of one player with one
 * unit that uses the upgrade.
 */
class ScriptTechLevelTest {
	private static final War3ID UPGRADE = War3ID.fromString("R000");
	private static final War3ID COUNTER = War3ID.fromString("R001");
	private static final War3ID NEXT_UPGRADE = War3ID.fromString("R002");
	private static final War3ID BUILDER_ABILITY = War3ID.fromString("A001");
	private static final int LEVELS = 3;
	private static final int COUNTER_LEVELS = 9999999;

	/** Notes what is given to and taken from the unit and the player. */
	private static final class NotingEffect implements CUpgradeEffect {
		private final List<String> unitSteps = new ArrayList<>();
		private final List<String> playerSteps = new ArrayList<>();

		@Override
		public void apply(final CSimulation simulation, final CUnit unit, final int level) {
			this.unitSteps.add("+" + level);
		}

		@Override
		public void unapply(final CSimulation simulation, final CUnit unit, final int level) {
			this.unitSteps.add("-" + level);
		}

		@Override
		public void apply(final CSimulation simulation, final int playerIndex, final int level) {
			this.playerSteps.add("+" + level);
		}

		@Override
		public void unapply(final CSimulation simulation, final int playerIndex, final int level) {
			this.playerSteps.add("-" + level);
		}
	}

	private static final class Upgrades extends CUpgradeData {
		private final HashMap<War3ID, CUpgradeType> types = new HashMap<>();

		Upgrades() {
			super(null, null, null, 1);
		}

		@Override
		public CUpgradeType getType(final War3ID typeId) {
			return this.types.get(typeId);
		}

		@Override
		public List<War3ID> getIdsForAllUnits() {
			return Collections.emptyList();
		}
	}

	private static final class NoUnitTypes extends CUnitData {
		NoUnitTypes() {
			super(null, null, null, null, null, 0, 1);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return null;
		}
	}

	private static final class OneAbility extends CAbilityData {
		OneAbility() {
			super(null, 1, null);
		}

		@Override
		public GameObject getEditorData(final String id) {
			return BUILDER_ABILITY.asStringValue().equals(id) ? new Element(id, null) : null;
		}
	}

	private final JassProgram program = new JassProgram();
	private final NotingEffect effect = new NotingEffect();
	private CSimulation simulation;
	private CPlayer player;
	private CUnit unit;

	@BeforeEach
	void buildSimulation() throws ReflectiveOperationException {
		this.simulation = TestObjects.allocate(CSimulation.class);
		for (final String list : new String[] { "units", "newUnits", "postUpdateCallbacks" }) {
			TestObjects.set(this.simulation, list, new ArrayList<>());
		}
		TestObjects.set(this.simulation, "queuedRequirementUpdates", new HashMap<Integer, Runnable>());
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "researchRefundRate", 1f);
		TestObjects.set(this.simulation, "gameplayConstants", constants);
		TestObjects.set(this.simulation, "commandErrorListener", silent(CommandErrorListener.class));
		TestObjects.set(this.simulation, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.simulation, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.simulation, "computerCasting", TestObjects.allocate(
				Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CComputerCasting")));
		final Upgrades upgrades = new Upgrades();
		addType(upgrades, UPGRADE, LEVELS, List.of(this.effect), Collections.emptyList());
		addType(upgrades, COUNTER, COUNTER_LEVELS, Collections.emptyList(), Collections.emptyList());
		addType(upgrades, NEXT_UPGRADE, 1, Collections.emptyList(), List.of(new CUnitTypeRequirement(UPGRADE, 2)));
		TestObjects.set(this.simulation, "upgradeData", upgrades);
		TestObjects.set(this.simulation, "unitData", TestObjects.allocate(NoUnitTypes.class));
		TestObjects.set(this.simulation, "abilityData", TestObjects.allocate(OneAbility.class));

		this.player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		TestObjects.set(this.simulation, "players", new ArrayList<>(List.of(this.player)));

		final CUnitType unitType = TestObjects.allocate(CUnitType.class);
		TestObjects.set(unitType, "upgradesUsed", List.of(UPGRADE, COUNTER));
		TestObjects.set(unitType, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(unitType, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(unitType, "attacks", new ArrayList<>());
		TestObjects.set(unitType, "classifications", EnumSet.noneOf(CUnitClassification.class));
		this.unit = new CUnit(1, 0, 0f, 0f, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 1f, 50, 270, 522, 0,
				unitType);
		this.simulation.getUnits().add(this.unit);

		registerNatives();
	}

	/** A part whose answers do not matter here: nothing, 0 or false. */
	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private static void addType(final Upgrades upgrades, final War3ID id, final int levels,
			final List<CUpgradeEffect> effects, final List<CUnitTypeRequirement> requirements) {
		upgrades.types.put(id, new CUpgradeType(id, effects, false, null, 100, 50, levels, 0, 0, null, 2, 1, false,
				List.of(new UpgradeLevel("", requirements))));
	}

	/** The classes of the natives are package-private; a type they ask for is declared as they do. */
	private void registerNatives() throws ReflectiveOperationException {
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", this.simulation);
		final Class<?> playerNatives = Class.forName("com.etheller.warsmash.parsers.jass.PlayerNatives");
		final Constructor<?> constructor = playerNatives.getDeclaredConstructor(CommonEnvironment.class);
		constructor.setAccessible(true);
		final Method register = playerNatives.getDeclaredMethod("register");
		registerDeclaringTypes(register, constructor.newInstance(environment));

		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.simulation = this.simulation;
		TestObjects.set(viewer, "scriptUiState", new ScriptUiState());
		final Method registerBlz = Class.forName("com.etheller.warsmash.parsers.jass.BlzNatives")
				.getDeclaredMethod("register", JassProgram.class, War3MapViewer.class);
		registerDeclaringTypes(registerBlz, null, this.program, viewer);
	}

	private void registerDeclaringTypes(final Method register, final Object target, final Object... arguments)
			throws ReflectiveOperationException {
		final String unknownType = "Unknown type: ";
		register.setAccessible(true);
		for (;;) {
			try {
				register.invoke(target, arguments);
				return;
			}
			catch (final InvocationTargetException exc) {
				final String message = String.valueOf(exc.getCause().getMessage());
				if (!message.startsWith(unknownType)) {
					throw exc;
				}
				this.program.getGlobalScope().loadTypeDefinition(message.substring(unknownType.length()), "handle");
			}
		}
	}

	private void call(final String nativeName, final War3ID tech, final int number) {
		callNative(nativeName, IntegerJassValue.of(tech.getValue()), IntegerJassValue.of(number));
	}

	private JassValue callNative(final String nativeName, final JassValue... afterPlayer) {
		final HandleJassType playerType = this.program.getGlobalScope().getHandleType("player");
		final List<JassValue> arguments = new ArrayList<>();
		arguments.add(new HandleJassValue(playerType, this.player));
		arguments.addAll(Arrays.asList(afterPlayer));
		return this.program.getJassNativeManager().getUndeclaredNative(nativeName).call(arguments,
				this.program.getGlobalScope(), null);
	}

	private void setLevel(final int level) {
		call("SetPlayerTechResearched", UPGRADE, level);
	}

	private void add(final int levels) {
		call("AddPlayerTechResearched", UPGRADE, levels);
	}

	private void lower(final int levels) {
		call("BlzDecPlayerTechResearched", UPGRADE, levels);
	}

	private void setMaximum(final War3ID tech, final int maximum) {
		call("SetPlayerTechMaxAllowed", tech, maximum);
	}

	private int maximum(final War3ID tech) {
		return callNative("GetPlayerTechMaxAllowed", IntegerJassValue.of(tech.getValue()))
				.visit(IntegerJassValueVisitor.getInstance());
	}

	private int level() {
		return this.player.getTechtreeUnlocked(UPGRADE);
	}

	private CAbility addSpellThatNeedsLevel(final int level) {
		final CAbilityLightningShield spell = new CAbilityLightningShield(2, War3ID.fromString("A000"));
		TestObjects.set(spell, "requirements", List.of(new CUnitTypeRequirement(UPGRADE, level)));
		addAbility(spell);
		return spell;
	}

	private void addAbility(final CAbility ability) {
		TestObjects.set(this.simulation, "handleIdToAbility", new HashMap<Integer, CAbility>());
		this.unit.add(this.simulation, ability);
	}

	private boolean canUse(final CAbility ability, final int orderId) {
		final BooleanAbilityActivationReceiver receiver = BooleanAbilityActivationReceiver.INSTANCE.reset();
		ability.checkCanUse(this.simulation, this.unit, 0, orderId, false, receiver);
		return receiver.isOk();
	}

	/** Notes the research events of the unit and its player in the order they fire, with the level they see. */
	private List<String> noteResearchEvents() {
		final List<String> told = new ArrayList<>();
		for (final String step : new String[] { "START", "CANCEL", "FINISH" }) {
			this.player.addEvent(new CPlayerEvent(null, this.player, null,
					JassGameEventsWar3.valueOf("EVENT_PLAYER_UNIT_RESEARCH_" + step), null) {
				@Override
				public void fire(final CUnit hero, final TriggerExecutionScope scope) {
					told.add("player " + step + " " + level());
				}
			});
			this.unit.addEvent(new CWidgetEvent(null, this.unit, null,
					JassGameEventsWar3.valueOf("EVENT_UNIT_RESEARCH_" + step), null) {
				@Override
				public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
					told.add("unit " + step + " " + level());
				}
			});
		}
		return told;
	}

	private void updateUnit(final float seconds) {
		TestObjects.set(this.simulation, "cheatBuildSpeed", 1f);
		this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		for (int i = Math.round(seconds / WarsmashConstants.SIMULATION_STEP_TIME); i > 0; i--) {
			this.unit.update(this.simulation);
		}
	}

	/** Puts the upgrade first in the unit's queue, as an accepted research order does. */
	private void startResearch(final War3ID upgrade) {
		final Object production = TestObjects.get(this.unit, "production");
		((War3ID[]) TestObjects.get(production, "buildQueue"))[0] = upgrade;
		((QueueItemType[]) TestObjects.get(production, "buildQueueTypes"))[0] = QueueItemType.RESEARCH;
		this.player.addTechtreeInProgress(this.simulation, upgrade);
	}

	/** The spikes made and removed on the unit, which has Spiked Barricades and an upgrade that gives them damage. */
	private List<String> noteSpikes() {
		final List<String> spikes = new ArrayList<>();
		final SimulationRenderComponentModel model = (SimulationRenderComponentModel) Proxy.newProxyInstance(
				ScriptTechLevelTest.class.getClassLoader(), new Class<?>[] { SimulationRenderComponentModel.class },
				(proxy, method, args) -> {
					spikes.add(method.getName());
					return null;
				});
		TestObjects.set(this.simulation, "simulationRenderController",
				Proxy.newProxyInstance(ScriptTechLevelTest.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
							if (method.getName().equals("spawnPersistentSpellEffectOnUnit")) {
								spikes.add("made");
								return model;
							}
							final Class<?> result = method.getReturnType();
							return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
						}));
		addType((Upgrades) this.simulation.getUpgradeData(), UPGRADE, LEVELS,
				List.of(new CUpgradeEffectSpikedBarricades(5, 5)), Collections.emptyList());
		addAbility(new CAbilitySpikedBarricades(2, War3ID.fromString("Aspi"), War3ID.fromString("Aspi")));
		updateUnit(WarsmashConstants.SIMULATION_STEP_TIME);
		return spikes;
	}

	@Test
	void theSpikesGoWithTheLastLevelAndStayThroughTheOthers() {
		final List<String> spikes = noteSpikes();
		setLevel(2);
		assertEquals(List.of("made"), spikes);
		lower(1);
		assertEquals(List.of("made"), spikes);
		lower(1);
		assertEquals(0, level());
		assertEquals(List.of("made", "remove"), spikes);
		setLevel(1);
		assertEquals(List.of("made", "remove", "made"), spikes);
	}

	/** The reinforced look of a burrow: an ability of the behavior files that waits for its upgrade. */
	@Test
	void theLookOfAnUpgradeGoesWithItsLastLevel() throws IOException {
		for (final boolean addedLater : new boolean[] { false, true }) {
			final List<String> looks = noteSpikes();
			looks.clear();
			final War3ID upgrade = War3ID.fromString("Rorb");
			addType((Upgrades) this.simulation.getUpgradeData(), upgrade, 2, List.of(this.effect),
					Collections.emptyList());
			TestObjects.set(this.unit.getUnitType(), "upgradesUsed", List.of(upgrade));
			call("SetPlayerTechResearched", upgrade, addedLater ? 1 : 0);
			final Map<String, Object> localStore = new HashMap<>();
			localStore.put(ABLocalStoreKeys.ALIAS, War3ID.fromString("Arbr"));
			TestObjects.set(this.simulation, "handleIdToUnit", new HashMap<>(Map.of(1, this.unit)));
			final AbilityBuilderParser look = behavior("DoNothings.json", "Arbr");
			run(look.getOnAddAbility(), localStore);
			updateUnit(WarsmashConstants.SIMULATION_STEP_TIME);
			call("SetPlayerTechResearched", upgrade, 2);
			assertEquals(List.of("made"), looks);
			call("SetPlayerTechResearched", upgrade, 1);
			assertEquals(List.of("made"), looks);
			call("SetPlayerTechResearched", upgrade, 0);
			assertEquals(List.of("made", "remove"), looks);
			call("SetPlayerTechResearched", upgrade, 1);
			assertEquals(List.of("made", "remove", "made"), looks);
			run(look.getOnRemoveAbility(), localStore);
			updateUnit(WarsmashConstants.SIMULATION_STEP_TIME);
			call("SetPlayerTechResearched", upgrade, 0);
			call("SetPlayerTechResearched", upgrade, 1);
			assertEquals(List.of("made", "remove", "made", "remove"), looks);
		}
	}

	private void run(final List<ABAction> actions, final Map<String, Object> localStore) {
		for (final ABAction action : actions) {
			action.runAction(this.simulation, this.unit, localStore, 0);
		}
	}

	private static AbilityBuilderParser behavior(final String file, final String id) throws IOException {
		try (Reader reader = Files.newBufferedReader(new File("assets/abilityBehaviors", file).toPath(),
				StandardCharsets.UTF_8)) {
			for (final AbilityBuilderParser ability : AbilityBuilderGsonBuilder.create()
					.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
				if (ability.getIds().get(0).getId().equals(id)) {
					return ability;
				}
			}
		}
		throw new IOException("no " + id);
	}

	@Test
	void theSpikesGoWithAnOwnerWithoutTheUpgrade() throws IOException {
		final List<String> spikes = noteSpikes();
		setLevel(1);
		TestObjects.set(this.simulation.getUnitData(), "upgradeData", this.simulation.getUpgradeData());
		TestObjects.set(this.simulation, "seededRandom", new Random(1));
		final War3MapWpm ground = new War3MapWpm(null);
		ground.getSize()[0] = 64;
		ground.getSize()[1] = 64;
		ground.setPathing(new short[64 * 64]);
		TestObjects.set(this.simulation, "pathingGrid", new PathingGrid(ground, new float[] { -1024, -1024 }));
		TestObjects.set(this.simulation, "worldCollision",
				new CWorldCollision(new Rectangle(-1024, -1024, 2048, 2048), 64f));
		final CPlayer other = new CPlayer(null, new float[2], new War3MapConfigPlayer(1, 1), null);
		TestObjects.set(this.simulation, "players", new ArrayList<>(List.of(this.player, other)));
		this.unit.changeOwner(this.simulation, 1, false);
		assertEquals(List.of("made", "remove"), spikes);
	}

	@Test
	void settingStopsAtTheLastLevel() {
		setLevel(5);
		assertEquals(3, level());
		assertEquals(List.of("+1", "-1", "+2", "-2", "+3"), this.effect.unitSteps);
		assertEquals(this.effect.unitSteps, this.effect.playerSteps);
	}

	@Test
	void addingStopsAtTheLastLevel() {
		add(2);
		add(Integer.MAX_VALUE);
		assertEquals(3, level());
		add(1);
		assertEquals(3, level());
	}

	@Test
	void theAllowedMaximumStopsSettingAndAdding() {
		setMaximum(UPGRADE, 2);
		setLevel(3);
		assertEquals(2, level());
		add(1);
		assertEquals(2, level());
		setMaximum(UPGRADE, -1);
		add(1);
		assertEquals(3, level());
	}

	@Test
	void anUpgradeThatRaisesTheMaximumOfATechWithoutLimitLeavesItWithout() {
		final CUpgradeEffectTechMaxAllowed oneMore = new CUpgradeEffectTechMaxAllowed(1, UPGRADE);
		setMaximum(UPGRADE, -1);
		oneMore.apply(this.simulation, 0, 1);
		assertEquals(-1, this.player.getTechtreeMaxAllowed(UPGRADE));
		oneMore.unapply(this.simulation, 0, 1);
		assertEquals(-1, this.player.getTechtreeMaxAllowed(UPGRADE));
		setMaximum(UPGRADE, 1);
		oneMore.apply(this.simulation, 0, 1);
		assertEquals(2, this.player.getTechtreeMaxAllowed(UPGRADE));
		oneMore.unapply(this.simulation, 0, 1);
		assertEquals(1, this.player.getTechtreeMaxAllowed(UPGRADE));
	}

	@Test
	void aResearchCancelledAfterItsLevelChangedPaysBackItsPrice() {
		setLevel(1);
		final int gold = this.player.getGold();
		final int lumber = this.player.getLumber();
		this.unit.queueResearch(this.simulation, UPGRADE);
		assertTrue(this.player.getGold() < gold);
		lower(1);
		this.unit.cancelBuildQueueItem(this.simulation, 0);
		assertEquals(gold, this.player.getGold());
		assertEquals(lumber, this.player.getLumber());
	}

	@Test
	void eachQueuedResearchKeepsItsOwnPrice() {
		final int gold = this.player.getGold();
		this.unit.queueResearch(this.simulation, COUNTER);
		setLevel(1);
		final int before = this.player.getGold();
		this.unit.queueResearch(this.simulation, UPGRADE);
		lower(1);
		this.unit.cancelBuildQueueItem(this.simulation, 0);
		assertEquals(gold - (before - priceLeft(before)), this.player.getGold());
		this.unit.cancelBuildQueueItem(this.simulation, 0);
		assertEquals(gold, this.player.getGold());
	}

	/** What is left of the gold after the second level of the upgrade is paid. */
	private int priceLeft(final int gold) {
		return gold - this.simulation.getUpgradeData().getType(UPGRADE).getGoldCost(1);
	}

	@Test
	void anItemRaisesAnUpgradeToItsLastLevelAtMost() throws ReflectiveOperationException {
		final CAbilityItemGlyph glyph = TestObjects.allocate(CAbilityItemGlyph.class);
		TestObjects.set(glyph, "upgrades", List.of(UPGRADE));
		TestObjects.set(glyph, "upgradeLevels", List.of(LEVELS + 2));
		final Method apply = CAbilityItemGlyph.class.getDeclaredMethod("applyUpgrades", CSimulation.class, CUnit.class);
		apply.setAccessible(true);
		apply.invoke(glyph, this.simulation, this.unit);
		assertEquals(LEVELS, level());
	}

	@Test
	void aLevelBeingResearchedCountsForTheAllowedMaximum() {
		setLevel(1);
		setMaximum(UPGRADE, 2);
		startResearch(UPGRADE);
		add(1);
		assertEquals(1, level());
		assertTrue(this.unit.isBuildQueueActive());
	}

	@Test
	void aRaisedLevelEndsTheResearchInProgressUnderAMaximumToo() {
		startResearch(UPGRADE);
		setMaximum(UPGRADE, 3);
		add(3);
		assertEquals(3, level());
		assertFalse(this.unit.isBuildQueueActive());
		assertEquals(0, this.player.getTechtreeInProgress(UPGRADE));
	}

	/** History, maximum, then one call: "s3 s0" is set 3, set 0; "a1" adds 1. The last number is the level after it. */
	@Test
	void levelsOnceGivenStayCountedForTheMaximum() throws ReflectiveOperationException {
		final String[][] rows = { { "", "2", "s3", "2" },
				{ "s1", "1", "s0", "1" }, { "s1", "2", "s0", "0" },
				{ "s2", "2", "s0", "2" }, { "s2", "2", "s1", "2" },
				{ "s2", "3", "s0", "0" }, { "s2", "3", "s1", "1" }, { "s2", "3", "s3", "3" },
				{ "s3", "2", "s2", "3" },
				{ "s1 s0", "1", "s1", "0" }, { "s1 s0", "1", "s2", "0" }, { "s1 s0", "1", "a1", "0" },
				{ "s1 s0", "1", "a3", "0" },
				{ "s1 s0", "2", "s1", "1" }, { "s1 s0", "2", "s2", "1" }, { "s1 s0", "2", "s3", "1" },
				{ "s1 s0", "2", "a1", "1" },
				{ "s3 s1", "1", "s0", "1" }, { "s3 s1", "1", "s3", "1" }, { "s3 s1", "1", "a1", "1" },
				{ "s3 s1", "2", "s0", "1" }, { "s3 s1", "2", "s2", "1" }, { "s3 s1", "2", "a1", "1" },
				{ "s3 s0", "1", "s1", "0" }, { "s3 s0", "1", "a1", "0" },
				{ "s3 s0", "2", "s1", "0" }, { "s3 s0", "2", "s3", "0" }, { "s3 s0", "2", "a1", "0" },
				{ "s2", "-1", "s0", "0" }, { "s2", "-1", "s1", "1" }, { "s2", "-1", "s2", "2" },
				{ "s2", "-1", "s3", "3" }, { "s2", "-1", "a1 a1", "3" }, { "s2", "-1", "a5", "3" } };
		for (final War3ID tech : new War3ID[] { UPGRADE, COUNTER }) {
			for (final String[] row : rows) {
				if (tech.equals(COUNTER) && "-1".equals(row[1])) {
					// has more than three levels
					continue;
				}
				buildSimulation();
				run(tech, row[0]);
				setMaximum(tech, Integer.parseInt(row[1]));
				run(tech, row[2]);
				assertEquals(Integer.parseInt(row[3]), this.player.getTechtreeUnlocked(tech),
						tech + " " + String.join(" | ", row));
			}
		}
	}

	private void run(final War3ID tech, final String calls) {
		for (final String call : calls.split(" ")) {
			if (!call.isEmpty()) {
				call(call.charAt(0) == 's' ? "SetPlayerTechResearched" : "AddPlayerTechResearched", tech,
						Integer.parseInt(call.substring(1)));
			}
		}
	}

	@Test
	void levelsOfAGameSavedWithoutTheirCountAreTheOnesGiven() {
		setLevel(2);
		((Map<?, ?>) TestObjects.get(this.player, "rawcodeToUpgradeLevelsGiven")).clear();
		setMaximum(UPGRADE, 3);
		setLevel(0);
		setLevel(3);
		assertEquals(1, level());
	}

	@Test
	void levelsOnceGivenDoNotBlockAResearch() {
		final CAbilityQueue queue = new CAbilityQueue(3, Collections.emptyList(), List.of(UPGRADE));
		addAbility(queue);
		this.player.setGold(1000);
		setLevel(1);
		setLevel(0);
		setMaximum(UPGRADE, 1);
		assertTrue(canUse(queue, UPGRADE.getValue()));
		this.unit.queueResearch(this.simulation, UPGRADE);
		updateUnit(3);
		assertEquals(1, level());
		setMaximum(UPGRADE, -1);
		setLevel(2);
		setLevel(1);
		setMaximum(UPGRADE, 2);
		assertTrue(canUse(queue, UPGRADE.getValue()));
	}

	@Test
	void aRaisedLevelEndsTheResearchInProgressAsFinished() throws ReflectiveOperationException {
		for (final int setTo : new int[] { 1, 3 }) {
			buildSimulation();
			this.player.setGold(1000);
			this.unit.queueResearch(this.simulation, UPGRADE);
			this.unit.queueResearch(this.simulation, COUNTER);
			updateUnit(1);
			final List<String> told = noteResearchEvents();
			setLevel(setTo);
			assertEquals(setTo, level());
			assertEquals(List.of("player FINISH 1", "unit FINISH 1", "player START 1", "unit START 1"), told);
			assertEquals(800, this.player.getGold());
			assertEquals(0, this.player.getTechtreeInProgress(UPGRADE));
			assertEquals(COUNTER, this.unit.getBuildQueue()[0]);
			assertEquals(0f, this.unit.getConstructionProgress());
			updateUnit(1.9f);
			assertEquals(0, this.player.getTechtreeUnlocked(COUNTER));
			updateUnit(0.2f);
			assertEquals(1, this.player.getTechtreeUnlocked(COUNTER));
			assertEquals(setTo, level());
		}
	}

	@Test
	void aLoweredOrEqualLevelLeavesTheResearchRunningToItsNormalEnd() throws ReflectiveOperationException {
		for (final int setTo : new int[] { 0, 1 }) {
			buildSimulation();
			this.player.setGold(1000);
			setLevel(1);
			this.unit.queueResearch(this.simulation, UPGRADE);
			final List<String> told = noteResearchEvents();
			updateUnit(1);
			setLevel(setTo);
			assertEquals(setTo, level());
			// the second level takes 3 s, the first one 2 s
			updateUnit(1.9f);
			assertEquals(List.of(), told);
			assertEquals(1, this.player.getTechtreeInProgress(UPGRADE));
			updateUnit(0.2f);
			assertEquals(setTo + 1, level());
			assertEquals(List.of("player FINISH " + (setTo + 1), "unit FINISH " + (setTo + 1)), told);
			assertEquals(850, this.player.getGold());
			assertFalse(this.unit.isBuildQueueActive());
			// the next one is timed by the present level again
			this.unit.queueResearch(this.simulation, UPGRADE);
			assertEquals(3f + setTo, this.unit.getBuildQueueTimeRemaining(this.simulation));
		}
	}

	@Test
	void withoutAMaximumAnUpgradeReadsItsNumberOfLevels() {
		assertEquals(LEVELS, maximum(UPGRADE));
		assertEquals(Integer.MAX_VALUE, maximum(War3ID.fromString("hfoo")));
		setMaximum(UPGRADE, 1);
		assertEquals(1, maximum(UPGRADE));
		setMaximum(UPGRADE, -1);
		assertEquals(LEVELS, maximum(UPGRADE));
	}

	@Test
	void settingToZeroPassesEveryLevel() {
		setLevel(2);
		this.effect.unitSteps.clear();
		this.effect.playerSteps.clear();
		setLevel(0);
		assertEquals(0, level());
		assertEquals(List.of("-2", "+1", "-1"), this.effect.unitSteps);
		assertEquals(this.effect.unitSteps, this.effect.playerSteps);
		assertTrue(this.unit.getAppliedUpgrades().isEmpty());
	}

	@Test
	void loweringStopsAtZero() {
		setLevel(2);
		this.effect.unitSteps.clear();
		lower(5);
		assertEquals(0, level());
		assertEquals(List.of("-2", "+1", "-1"), this.effect.unitSteps);
		setLevel(1);
		setLevel(-4);
		assertEquals(0, level());
	}

	@Test
	void noLevelsOrANegativeNumberOfThemDoNothing() {
		setLevel(2);
		this.effect.unitSteps.clear();
		add(0);
		add(-1);
		lower(0);
		lower(-1);
		setLevel(2);
		assertEquals(2, level());
		assertEquals(Collections.emptyList(), this.effect.unitSteps);
	}

	@Test
	void theMaximumTakesNoLevelAway() {
		setLevel(2);
		setMaximum(UPGRADE, 1);
		assertEquals(2, level());
		assertFalse(this.player.isTechtreeAllowedByMax(UPGRADE));
		add(1);
		assertEquals(2, level());
	}

	@Test
	void anAbilityIsRefusedRightAfterTheLevelItNeedsIsLowered() {
		final CAbility spell = addSpellThatNeedsLevel(2);
		assertFalse(canUse(spell, spell.getHandleId()));
		setLevel(2);
		assertTrue(canUse(spell, spell.getHandleId()));
		lower(1);
		assertFalse(canUse(spell, spell.getHandleId()));
		add(1);
		assertTrue(canUse(spell, spell.getHandleId()));
		setLevel(1);
		assertFalse(canUse(spell, spell.getHandleId()));
	}

	@Test
	void aResearchIsRefusedRightAfterTheLevelItNeedsIsLowered() {
		final CAbilityQueue queue = new CAbilityQueue(3, Collections.emptyList(), List.of(NEXT_UPGRADE));
		addAbility(queue);
		this.player.setGold(1000);
		setLevel(2);
		assertTrue(canUse(queue, NEXT_UPGRADE.getValue()));
		lower(1);
		assertFalse(canUse(queue, NEXT_UPGRADE.getValue()));
	}

	@Test
	void whatMayBeOrderedFollowsTheMaximumAtOnce() {
		final CAbilityQueue queue = new CAbilityQueue(3, Collections.emptyList(), List.of(UPGRADE));
		addAbility(queue);
		this.player.setGold(1000);
		assertTrue(canUse(queue, UPGRADE.getValue()));
		setMaximum(UPGRADE, 0);
		assertFalse(canUse(queue, UPGRADE.getValue()));
		setMaximum(UPGRADE, 1);
		assertTrue(canUse(queue, UPGRADE.getValue()));
	}

	@Test
	void itsOwnMaximumDoesNotBlockAnAbility() {
		final CAbilityAbilityBuilderPassive before = builderAbility(CAbilityAbilityBuilderPassive.class);
		addAbility(before);
		setMaximum(BUILDER_ABILITY, 0);
		assertFalse(before.isDisabled());
		final CAbilityAbilityBuilderPassive after = builderAbility(CAbilityAbilityBuilderPassive.class);
		addAbility(after);
		assertFalse(after.isDisabled());
		assertTrue(builderAbility(CAbilityAbilityBuilderActiveNoTarget.class).isRequirementsMet(this.simulation, this.unit));
		assertTrue(builderAbility(CAbilityAbilityBuilderNoIcon.class).isRequirementsMet(this.simulation, this.unit));
	}

	private static <T extends CAbility> T builderAbility(final Class<T> type) {
		final T ability = TestObjects.allocate(type);
		TestObjects.set(ability, "alias", BUILDER_ABILITY);
		TestObjects.set(ability, "level", 1);
		TestObjects.set(ability, "localStore", new HashMap<String, Object>());
		TestObjects.set(ability, "config", TestObjects.allocate(AbilityBuilderConfiguration.class));
		TestObjects.set(ability, "levelData",
				List.of(TestObjects.allocate(CAbilityTypeAbilityBuilderLevelData.class)));
		return ability;
	}

	@Test
	void aCounterOfMillionsOfLevelsIsSetInFewSteps() {
		final int[] walks = new int[1];
		TestObjects.set(this.simulation, "newUnits", new ArrayList<CUnit>() {
			@Override
			public Object[] toArray() {
				walks[0]++;
				return super.toArray();
			}
		});
		startResearch(COUNTER);
		call("SetPlayerTechResearched", COUNTER, 5000000);
		assertEquals(5000000, this.player.getTechtreeUnlocked(COUNTER));
		// the research ends at the first level and is not paid back
		assertFalse(this.unit.isBuildQueueActive());
		assertEquals(0, this.player.getGold());
		setMaximum(COUNTER, 6000000);
		call("AddPlayerTechResearched", COUNTER, 3000000);
		assertEquals(6000000, this.player.getTechtreeUnlocked(COUNTER));
		setMaximum(COUNTER, -1);
		call("AddPlayerTechResearched", COUNTER, Integer.MAX_VALUE);
		assertEquals(COUNTER_LEVELS, this.player.getTechtreeUnlocked(COUNTER));
		call("BlzDecPlayerTechResearched", COUNTER, 4000000);
		assertEquals(5999999, this.player.getTechtreeUnlocked(COUNTER));
		call("SetPlayerTechResearched", COUNTER, 0);
		assertEquals(0, this.player.getTechtreeUnlocked(COUNTER));
		assertEquals(6, walks[0]);
	}
}
