package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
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

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaRegain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityTypeLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** Items of one cooldown group: a use starts the cooldown of all, a script changes that of the one it names. */
class ItemCooldownNativesTest {
	private static final War3ID GROUP = War3ID.fromString("AIhe");
	private static final War3ID MANA = War3ID.fromString("AIm1");
	private static final float COOLDOWN = 20f;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final JassProgram program = new JassProgram();
	private CUnit unit;

	@BeforeEach
	void setUp() throws Exception {
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "players",
				new ArrayList<>(Collections.singletonList(TestObjects.allocate(CPlayer.class))));
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		this.unit = new CUnit(1, 0, 0f, 0f, 50f, War3ID.fromString("Hpal"), 0f, 50f, 100, 0f, 100, 270, 522, 0, type);

		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", this.game);
		final Constructor<AbilityNatives> constructor = AbilityNatives.class
				.getDeclaredConstructor(CommonEnvironment.class);
		constructor.setAccessible(true);
		final AbilityNatives natives = constructor.newInstance(environment);
		for (int attempt = 0;; attempt++) {
			try {
				natives.register();
				break;
			}
			catch (final RuntimeException exc) {
				final String message = String.valueOf(exc.getMessage());
				if (!message.startsWith("Unknown type: ") || (attempt > 400)) {
					throw exc;
				}
				this.program.getGlobalScope().loadTypeDefinition(message.substring("Unknown type: ".length()),
						"handle");
			}
		}
	}

	private CItem item(final boolean ignoresCooldown) {
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "cooldownGroup", GROUP);
		TestObjects.set(type, "ignoreCooldown", ignoresCooldown);
		return new CItem(2, 0, 0, 75, War3ID.fromString("test"), type);
	}

	private <T extends CAbility> T hold(final T ability) {
		ability.setItemAbility(item(false), 0);
		this.unit.getAbilities().add(ability);
		return ability;
	}

	private CAbilityItemHeal heal(final int handleId, final String alias) {
		return hold(new CAbilityItemHeal(handleId, CAbilityItemHeal.CODE, War3ID.fromString(alias), 100, COOLDOWN, 0));
	}

	private CAbilityItemManaRegain mana(final int handleId) {
		return hold(new CAbilityItemManaRegain(handleId, CAbilityItemManaRegain.CODE, MANA, 100, COOLDOWN, 0));
	}

	private CAbilityAbilityBuilderActivePointTarget built(final int handleId, final String alias) {
		final War3ID id = War3ID.fromString(alias);
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 900, 0, COOLDOWN, 0, 0, Collections.<War3ID>emptyList(),
				Collections.<War3ID>emptyList(), 0, Collections.<String>emptyList(), null, Collections.emptyList());
		final AbilityBuilderConfiguration config = TestObjects.allocate(AbilityBuilderConfiguration.class);
		TestObjects.set(config, "castId", "blizzard");
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element(alias, new DataTable(null)));
		return hold(new CAbilityAbilityBuilderActivePointTarget(handleId, id, id, Collections.singletonList(level),
				config, localStore));
	}

	private JassValue call(final String nativeName, final String code, final float... seconds) {
		final GlobalScope globals = this.program.getGlobalScope();
		final List<JassValue> arguments = new ArrayList<>(
				List.of(new HandleJassValue(globals.getHandleType("handle"), this.unit),
						IntegerJassValue.of(War3ID.fromString(code).getValue())));
		for (final float value : seconds) {
			arguments.add(RealJassValue.of(value));
		}
		return this.program.getJassNativeManager().getUndeclaredNative(nativeName).call(arguments, globals, null);
	}

	private float left(final String code) {
		return call("BlzGetUnitAbilityCooldownRemaining", code).visit(RealJassValueVisitor.getInstance())
				.floatValue();
	}

	private boolean isUsable(final CAbility ability) {
		final BooleanAbilityActivationReceiver receiver = BooleanAbilityActivationReceiver.INSTANCE;
		ability.checkCanUse(this.game, this.unit, 0, 0, false, receiver);
		return receiver.isOk();
	}

	/** What a use of any item of the group does. */
	private void useOne() {
		this.unit.beginCooldown(this.game, GROUP, COOLDOWN);
	}

	private void pass(final int ticks) {
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + ticks);
	}

	@Test
	void aScriptEndsTheCooldownOfOneItemOfThree() {
		final CAbility heal = heal(10, "AIh1");
		final CAbility mana = mana(11);
		final CAbility built = built(12, "AItt");
		useOne();
		pass(10);
		for (final String code : new String[] { "AIh1", "AIhe", "AIm1", "AItt" }) {
			assertEquals(19.5f, left(code), 1e-4f, code);
		}

		call("BlzEndUnitAbilityCooldown", "AIm1");
		assertEquals(0f, left("AIm1"));
		assertTrue(isUsable(mana));
		assertEquals(19.5f, left("AIh1"), 1e-4f);
		assertEquals(19.5f, left("AIhe"), 1e-4f);
		assertEquals(19.5f, left("AItt"), 1e-4f);
		assertFalse(isUsable(heal));
		assertFalse(isUsable(built));

		call("BlzEndUnitAbilityCooldown", "AItt");
		assertTrue(isUsable(built));
		assertFalse(isUsable(heal));

		useOne();
		assertFalse(isUsable(mana), "the next use counts for the whole group again");
		assertFalse(isUsable(built));
		assertEquals(COOLDOWN, left("AIm1"), 1e-4f);
	}

	@Test
	void aScriptStartsTheCooldownOfOneItemOfThree() {
		final CAbility heal = heal(10, "AIh1");
		final CAbility second = heal(11, "AIh2");
		final CAbility mana = mana(12);
		call("BlzStartUnitAbilityCooldown", "AIh2", 5f);
		assertEquals(5f, left("AIh2"), 1e-4f);
		assertEquals(0f, left("AIh1"));
		assertEquals(0f, left("AIm1"));
		assertFalse(isUsable(second));
		assertTrue(isUsable(heal));
		assertTrue(isUsable(mana));
		pass(100);
		assertTrue(isUsable(second));
	}

	private void dropAndPickUp(final CAbilityInventory inventory, final CItem item) {
		inventory.dropItem(this.game, this.unit, 0, 0, 0, false);
		assertEquals(0, inventory.giveItem(this.game, this.unit, item, 0, false));
	}

	@Test
	void theCooldownOfOneItemStaysItsOwnOnTheGround() {
		final War3ID id = War3ID.fromString("AIh2");
		final CAbilityType<?> healing = new CAbilityType<CAbilityTypeLevelData>(id, CAbilityItemHeal.CODE,
				Collections.emptyList()) {
			@Override
			public CAbility createAbility(final int handleId) {
				return new CAbilityItemHeal(handleId, CAbilityItemHeal.CODE, id, 100, COOLDOWN, 0);
			}

			@Override
			public void setLevel(final CSimulation game, final CUnit unit, final CLevelingAbility ability,
					final int level) {
			}
		};
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "aliasToAbilityType", new HashMap<>(Map.of(id, healing)));
		TestObjects.set(this.game, "abilityData", abilityData);
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game.getPlayer(0), "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game.getPlayer(0), "disabledAbilities", new HashSet<>());
		TestObjects.set(this.game, "simulationRenderController", new NoRenderController(null));
		final CItem potion = new CItem(3, 0, 0, 75, War3ID.fromString("test"), item(false).getItemType()) {
			@Override
			public void setPointAndCheckUnstuck(final float newX, final float newY, final CSimulation game) {
			}
		};
		TestObjects.set(potion.getItemType(), "abilityList", List.of(id));
		final CAbilityInventory inventory = new CAbilityInventory(4, GROUP, GROUP, true, true, true, true, 6,
				Collections.emptyList());
		this.unit.getAbilities().add(inventory);
		final CAbility other = heal(10, "AIh1");
		assertEquals(0, inventory.giveItem(this.game, this.unit, potion, 0, false));

		call("BlzStartUnitAbilityCooldown", "AIh2", 5f);
		pass(20);
		dropAndPickUp(inventory, potion);
		assertEquals(4f, left("AIh2"), 1e-4f);
		assertTrue(isUsable(other), "the other items of the group stay ready");

		useOne();
		dropAndPickUp(inventory, potion);
		assertEquals(COOLDOWN, left("AIh2"), 1e-4f);
		call("BlzStartUnitAbilityCooldown", "AIh2", 5f);
		dropAndPickUp(inventory, potion);
		assertEquals(5f, left("AIh2"), 1e-4f);
		assertEquals(COOLDOWN, left("AIh1"), 1e-4f);
	}

	@Test
	void theDefaultCooldownOfOneItemStartsAlone() {
		final CAbility heal = heal(10, "AIh1");
		final CAbility built = built(11, "AItt");
		TestObjects.set(built, "cooldown", COOLDOWN);
		call("StartUnitAbilityDefaultCooldown", "AItt");
		assertFalse(isUsable(built));
		assertEquals(COOLDOWN, left("AItt"), 1e-4f);
		assertTrue(isUsable(heal));
	}

	@Test
	void theCodeOfTheGroupMeansItsFirstAbility() {
		final CAbility heal = heal(10, "AIh1");
		useOne();
		call("BlzEndUnitAbilityCooldown", "AIh1");
		assertEquals(0f, left("AIh1"));
		assertEquals(0f, left("AIhe"));
		assertTrue(isUsable(heal));
	}

	@Test
	void anItemThatIgnoresItsGroupTakesNoPart() {
		final CAbilityItemHeal alone = heal(10, "AIh1");
		alone.setItemAbility(item(true), 0);
		TestObjects.set(alone.getItem().getItemType(), "cooldownGroup", MANA);
		final CAbility mana = mana(11);
		TestObjects.set(mana.getItem().getItemType(), "cooldownGroup", MANA);
		this.unit.beginCooldown(this.game, MANA, COOLDOWN);
		assertFalse(isUsable(mana));
		assertTrue(isUsable(alone));
	}
}
