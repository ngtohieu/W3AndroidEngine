package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHarmfulAreas;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitSlots;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.CAbilityStormEarthAndFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCommandEvents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** What a script reads of illusions and their dead, and which orders they take. */
class IllusionScriptTest {
	private static final War3ID PRIEST = War3ID.fromString("hmpr");
	private static final War3ID FOOTMAN = War3ID.fromString("hfoo");
	private static final War3ID HEAL = War3ID.fromString("Ahea");
	private static final War3ID BUFF = War3ID.fromString("BIil");

	private static final class NoAbilityData extends CAbilityData {
		NoAbilityData() {
			super(null, 1, null);
		}

		@Override
		public boolean isCustomOrderId(final int orderId) {
			return false;
		}
	}

	private static final class Unit extends CUnit {
		Unit(final int handleId, final War3ID typeId, final int maximumMana, final CUnitType type) {
			super(handleId, 0, 0f, 0f, 290f, typeId, 0f, maximumMana, 290, 0f, maximumMana, 270, 522, 0, type);
		}

		// the length of a summoned unit's life is not what these tests are about
		@Override
		public void add(final CSimulation simulation, final CBuff ability) {
		}
	}

	private static class Simulation extends CSimulation {
		private IllusionScriptTest test;

		private Simulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		public CUnit createUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			return this.test.unit(typeId);
		}

		@Override
		public CUnit createUnitSimple(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			return this.test.unit(typeId);
		}
	}

	private final JassProgram program = new JassProgram();
	private final Simulation game = TestObjects.allocate(Simulation.class);
	private CPlayer player;
	private final Map<War3ID, CUnitType> types = new HashMap<>();
	private int made;

	@BeforeEach
	void makeGame() throws ReflectiveOperationException {
		this.game.test = this;
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		for (final String list : new String[] { "units", "newUnits", "removedUnits", "postUpdateCallbacks" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<Integer, Runnable>());
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility", "handleIdToDestructable",
				"handleIdToItem" }) {
			TestObjects.set(this.game, map, new HashMap<Integer, Object>());
		}
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		final CUnitData unitData = TestObjects.allocate(CUnitData.class);
		TestObjects.set(unitData, "unitIdToUnitType", this.types);
		TestObjects.set(this.game, "unitData", unitData);
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(-1024, -1024, 2048, 2048), 64f));
		TestObjects.set(this.game, "commandErrorListener", silent(CommandErrorListener.class));
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "abilityData", TestObjects.allocate(NoAbilityData.class));
		TestObjects.set(this.game, "commandEvents", new CCommandEvents());
		TestObjects.set(this.game, "computerCasting", TestObjects.allocate(
				Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CComputerCasting")));
		this.player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.player)));
		TestObjects.set(this.game, "defaultPlayerUnitOrderExecutors",
				new ArrayList<>(List.of(new CPlayerUnitOrderExecutor(this.game, 0))));
		for (final String natives : new String[] { "OrderNatives", "AbilityNatives", "UnitNatives", "PlayerNatives" }) {
			registerNatives(natives, null);
		}
		registerNatives("CampaignNatives", "registerUnits");
		this.program.getGlobalScope().loadTypeDefinition("unittype", "handle");
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private void registerNatives(final String name, final String part) throws ReflectiveOperationException {
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", this.game);
		final Class<?> natives = Class.forName("com.etheller.warsmash.parsers.jass." + name);
		final Object target;
		if (part == null) {
			final Constructor<?> constructor = natives.getDeclaredConstructor(CommonEnvironment.class);
			constructor.setAccessible(true);
			target = constructor.newInstance(environment);
		}
		else {
			target = TestObjects.allocate(natives);
			TestObjects.set(target, "program", this.program);
			TestObjects.set(target, "globals", this.program.getGlobalScope());
			TestObjects.set(target, "simulation", this.game);
		}
		final Method register = natives.getDeclaredMethod(part == null ? "register" : part);
		register.setAccessible(true);
		final String unknownType = "Unknown type: ";
		for (;;) {
			try {
				register.invoke(target);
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

	private CUnit unit(final War3ID typeId) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", typeId);
		TestObjects.set(type, "dependencyOr", List.of());
		TestObjects.set(type, "legacyName", typeId.asStringValue());
		TestObjects.set(type, "upgradesUsed", List.of());
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		this.types.put(typeId, type);
		final int handleId = 100 + (10 * this.made++);
		final boolean priest = PRIEST.equals(typeId);
		final CUnit unit = new Unit(handleId, typeId, priest ? 200 : 0, type);
		if (priest) {
			final CAbility heal = heal(handleId + 1);
			unit.getAbilities().add(heal);
			map("handleIdToAbility").put(heal.getHandleId(), heal);
		}
		this.game.getUnits().add(unit);
		map("handleIdToUnit").put(handleId, unit);
		return unit;
	}

	@SuppressWarnings("unchecked")
	private Map<Integer, Object> map(final String name) {
		return (Map<Integer, Object>) TestObjects.get(this.game, name);
	}

	private static CAbility heal(final int handleId) {
		final AbilityBuilderConfiguration config = TestObjects.allocate(AbilityBuilderConfiguration.class);
		TestObjects.set(config, "castId", "heal");
		TestObjects.set(config, "autoCastOnId", "healon");
		TestObjects.set(config, "autoCastOffId", "healoff");
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 250, 0, 1, 0, 0, Collections.<War3ID>emptyList(),
				Collections.<War3ID>emptyList(), 5, Collections.<String>emptyList(), null, Collections.emptyList());
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element("Ahea", new DataTable(null)));
		final CAbility heal = new CAbilityAbilityBuilderActiveUnitTarget(handleId, HEAL, HEAL,
				Collections.singletonList(level), config, localStore);
		TestObjects.set(heal, "manaCost", 5);
		return heal;
	}

	private CUnit illusionOf(final CUnit original) {
		return CIllusions.create(this.game, original, 0, 0f, 0f, 0f, 0f, 2f, 60f, BUFF);
	}

	private JassValue handle(final String type, final Object object) {
		return new HandleJassValue(this.program.getGlobalScope().getHandleType(type), object);
	}

	private JassValue call(final String nativeName, final JassValue... arguments) {
		return this.program.getJassNativeManager().getUndeclaredNative(nativeName)
				.call(new ArrayList<>(List.of(arguments)), this.program.getGlobalScope(), null);
	}

	private boolean ordered(final CUnit unit, final int orderId) {
		return call("IssueImmediateOrderById", handle("unit", unit), IntegerJassValue.of(orderId))
				.visit(BooleanJassValueVisitor.getInstance());
	}

	private int level(final CUnit unit, final War3ID ability) {
		return call("GetUnitAbilityLevel", handle("unit", unit), IntegerJassValue.of(ability.getValue()))
				.visit(IntegerJassValueVisitor.getInstance());
	}

	private int unitCount(final boolean includeIncomplete) {
		return call("GetPlayerUnitCount", handle("player", this.player), BooleanJassValue.of(includeIncomplete))
				.visit(IntegerJassValueVisitor.getInstance());
	}

	private int typedCount(final War3ID typeId) {
		return call("GetPlayerTypedUnitCount", handle("player", this.player),
				new StringJassValue(typeId.asStringValue()), BooleanJassValue.TRUE, BooleanJassValue.FALSE)
						.visit(IntegerJassValueVisitor.getInstance());
	}

	private boolean dead(final CUnit unit) {
		return call("IsUnitType", handle("unit", unit), handle("unittype", CUnitTypeJass.DEAD))
				.visit(BooleanJassValueVisitor.getInstance());
	}

	/** What a step does with the units; true if the unit is gone after it. */
	private boolean step(final CUnit unit) {
		final boolean gone = unit.update(this.game);
		if (gone) {
			this.game.getUnits().remove(unit);
			unit.onRemove(this.game);
		}
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
		return gone;
	}

	@Test
	void theCopyOfAPriestHasItsLifeAndManaAndTheLevelOfItsSpellsButTakesNoOrderForThem() {
		final CUnit priest = unit(PRIEST);
		priest.setMana(120);
		priest.setLife(this.game, 100);
		assertTrue(ordered(priest, OrderIds.healon));

		final CUnit image = illusionOf(priest);
		assertTrue(image.isIllusion());
		assertEquals(120f, image.getMana());
		assertEquals(200, image.getMaximumMana());
		assertEquals(100f, image.getLife());
		assertEquals(290, image.getMaximumLife());
		assertEquals(1, level(image, HEAL));
		assertFalse(ordered(image, OrderIds.healon));
		assertFalse(ordered(image, OrderIds.healoff));
		assertFalse(call("IssueTargetOrderById", handle("unit", image), IntegerJassValue.of(OrderIds.heal),
				handle("unit", priest)).visit(BooleanJassValueVisitor.getInstance()));
		assertEquals(0, level(image, War3ID.fromString("Aslo")));
		assertEquals(1, level(priest, HEAL), "the priest itself is as before");
		assertTrue(ordered(priest, OrderIds.healoff));
	}

	@Test
	void theCopyOfAFootmanHasNoMana() {
		final CUnit image = illusionOf(unit(FOOTMAN));
		assertEquals(0, image.getMaximumMana());
		assertEquals(0f, image.getMana());
	}

	@Test
	void theMaximumsAreTheOnesTheOriginalHasNow() {
		final CUnit priest = unit(PRIEST);
		priest.setMaximumLife(1000);
		priest.setMaximumMana(50);
		priest.setLife(this.game, 700);
		priest.setMana(20);
		final CUnit image = illusionOf(priest);
		assertEquals(1000, image.getMaximumLife());
		assertEquals(700f, image.getLife());
		assertEquals(50, image.getMaximumMana());
		assertEquals(20f, image.getMana());
	}

	@Test
	void theHandicapOfTheOwnerDoesNotChangeTheCopy() {
		final CUnit priest = unit(PRIEST);
		priest.setHandicap(0.7f);
		final int maximum = priest.getMaximumLife();
		assertTrue(maximum < 290);
		assertEquals(maximum, illusionOf(priest).getMaximumLife());
	}

	@Test
	void illusionsAreNotInThePlayersUnitCount() {
		assertEquals(0, unitCount(false));
		final CUnit footman = unit(FOOTMAN);
		assertEquals(1, unitCount(false));
		assertEquals(1, typedCount(FOOTMAN));
		illusionOf(footman);
		assertEquals(1, unitCount(false));
		assertEquals(1, unitCount(true));
		assertEquals(1, typedCount(FOOTMAN));
		unit(War3ID.fromString("osw1"));
		unit(War3ID.fromString("osw1"));
		assertEquals(3, unitCount(false), "summoned units are");
	}

	@Test
	void theElementalsOfStormEarthAndFireAreNotInThePlayersUnitCount() {
		final CUnit brewmaster = unit(War3ID.fromString("Nplh"));
		final CAbilityStormEarthAndFire split = new CAbilityStormEarthAndFire(5, War3ID.fromString("ANef"));
		final List<War3ID> types = new ArrayList<>();
		for (final String type : new String[] { "npn1", "npn2", "npn3" }) {
			types.add(War3ID.fromString(type));
		}
		TestObjects.set(split, "spiritTypes", types);
		assertTrue(split.doEffect(this.game, brewmaster, null));
		assertEquals(4, this.game.getUnits().size());
		assertEquals(1, unitCount(false));
		assertEquals(0, typedCount(types.get(0)));
	}

	/** Notes when it does something. */
	private static final class Noting extends AbilityGenericSingleIconPassiveAbility {
		private final List<String> noted = new ArrayList<>();

		Noting(final int handleId) {
			super(War3ID.fromString("Asal"), War3ID.fromString("Asal"), handleId);
		}

		@Override
		public void onTick(final CSimulation game, final CUnit unit) {
			this.noted.add("tick");
		}

		@Override
		public void onDeath(final CSimulation game, final CUnit unit) {
			this.noted.add("death");
		}
	}

	private static Noting givenNoting(final CUnit unit) {
		final Noting noting = new Noting(unit.getHandleId() + 2);
		unit.getAbilities().add(noting);
		return noting;
	}

	@Test
	void whatIsSwitchedOffDoesNothingWhileTheIllusionLivesOrWhenItDies() {
		final CUnit footman = unit(FOOTMAN);
		final Noting works = givenNoting(footman);
		assertFalse(step(footman));
		footman.kill(this.game);
		assertEquals(List.of("tick", "death"), works.noted);

		final CUnit image = unit(FOOTMAN);
		final Noting off = givenNoting(image);
		image.makeIllusion(this.game, 0f, 2f, BUFF);
		assertFalse(step(image));
		image.setPaused(true, this.game);
		assertFalse(step(image));
		image.kill(this.game);
		assertEquals(List.of(), off.noted);
		assertTrue(image.getAbilities().contains(off));
	}

	@Test
	void aDeadIllusionIsDeadToScriptsForAtLeast2_4Seconds() {
		final CUnit image = illusionOf(unit(FOOTMAN));
		assertFalse(dead(image));
		image.kill(this.game);
		assertTrue(dead(image));
		assertTrue(image.isHidden(), "nothing is left to see of it");
		int steps = 0;
		while (!step(image)) {
			steps++;
			assertTrue(steps < 100);
			assertTrue(dead(image));
		}
		assertEquals(49, steps);
		assertFalse(dead(image));
	}
}
