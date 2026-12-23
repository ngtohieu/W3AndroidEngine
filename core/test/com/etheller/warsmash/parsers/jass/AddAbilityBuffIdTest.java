package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityTypeLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Abilities and buffs of a unit live in one container: UnitAddAbility with the rawcode of a buff the unit carries
 * answers false and leaves the unit as it was.
 */
class AddAbilityBuffIdTest {
	private static final War3ID BUFF_ID = War3ID.fromString("B000");
	private static final War3ID ABILITY_ID = War3ID.fromString("A000");

	private CSimulation simulation;
	private CUnit unit;
	private JassProgram program;

	/** An ability the data knows, so that UnitAddAbility gets as far as looking at what the unit has. */
	private static CAbilityType<CAbilityTypeLevelData> knownType(final War3ID id) {
		return new CAbilityType<CAbilityTypeLevelData>(id, id, Collections.nCopies(4, null)) {
			@Override
			public CAbility createAbility(final int handleId) {
				return new CAbilityGenericDoNothing(id, id, handleId);
			}

			@Override
			public void setLevel(final CSimulation game, final CUnit unit, final CLevelingAbility existingAbility,
					final int level) {
			}
		};
	}

	@BeforeEach
	void createUnit() {
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		final Map<War3ID, CAbilityType<?>> types = new HashMap<>();
		types.put(BUFF_ID, knownType(BUFF_ID));
		types.put(ABILITY_ID, knownType(ABILITY_ID));
		TestObjects.set(abilityData, "aliasToAbilityType", types);
		TestObjects.set(abilityData, "abilityData", Proxy.newProxyInstance(ObjectData.class.getClassLoader(),
				new Class<?>[] { ObjectData.class }, (proxy, method, args) -> null));

		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "disabledAbilities", new java.util.HashSet<War3ID>());
		this.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.simulation, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.simulation, "handleIdToAbility", new HashMap<>());
		TestObjects.set(this.simulation, "abilityData", abilityData);
		TestObjects.set(this.simulation, "players", new ArrayList<>(Collections.singletonList(player)));

		final CUnitType unitType = TestObjects.allocate(CUnitType.class);
		TestObjects.set(unitType, "classifications", java.util.EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(unitType, "targetedAs", java.util.EnumSet.noneOf(CTargetType.class));
		TestObjects.set(unitType, "defenseType", CDefenseType.values()[0]);
		this.unit = new CUnit(1, 0, 0f, 0f, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 1f, 50, 270, 522, 0,
				unitType);

		this.program = new JassProgram();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", this.simulation);
		for (final String type : new String[] { "ability", "buff" }) {
			this.program.getGlobalScope().loadTypeDefinition(type, "handle");
		}
		TestObjects.call(new AbilityNatives(environment), "registerUnitAbilities", new Class<?>[0]);
	}

	private boolean unitAddAbility(final War3ID id) {
		final HandleJassType handle = this.program.getGlobalScope().getHandleType("handle");
		return this.program.getJassNativeManager().getUndeclaredNative("UnitAddAbility")
				.call(Arrays.asList(new HandleJassValue(handle, this.unit), IntegerJassValue.of(id.getValue())),
						this.program.getGlobalScope(), TriggerExecutionScope.EMPTY)
				.visit(BooleanJassValueVisitor.getInstance());
	}

	@Test
	void theIdOfABuffTheUnitCarriesIsRefused() {
		this.unit.add(this.simulation, new CBuffSpellArt(this.simulation.getHandleIdAllocator().createId(), BUFF_ID,
				true, false));
		final List<CAbility> before = new ArrayList<>(this.unit.getAbilities());
		assertEquals(1, before.size());

		assertFalse(unitAddAbility(BUFF_ID));
		assertEquals(before, this.unit.getAbilities());
	}

	@Test
	void otherIdsAreAddedNextToTheBuffAndOnlyOnce() {
		this.unit.add(this.simulation, new CBuffSpellArt(this.simulation.getHandleIdAllocator().createId(), BUFF_ID,
				true, false));

		assertTrue(unitAddAbility(ABILITY_ID));
		assertEquals(2, this.unit.getAbilities().size());
		assertFalse(unitAddAbility(ABILITY_ID));
		assertEquals(2, this.unit.getAbilities().size());
	}

	private int setUnitAbilityLevel(final War3ID id, final int level) {
		final HandleJassType handle = this.program.getGlobalScope().getHandleType("handle");
		return this.program.getJassNativeManager().getUndeclaredNative("SetUnitAbilityLevel")
				.call(Arrays.asList(new HandleJassValue(handle, this.unit), IntegerJassValue.of(id.getValue()),
						IntegerJassValue.of(level)), this.program.getGlobalScope(), TriggerExecutionScope.EMPTY)
				.visit(IntegerJassValueVisitor.getInstance());
	}

	private static final class LevelLog extends CAbilityGenericDoNothing {
		private final List<Integer> levels = new ArrayList<>();

		private LevelLog() {
			super(ABILITY_ID, ABILITY_ID, 77);
		}

		@Override
		public void setLevel(final CSimulation simulation, final CUnit unit, final int level) {
			super.setLevel(simulation, unit, level);
			this.levels.add(level);
		}
	}

	@Test
	void aLevelIsReachedOneAtATimeAndTheOneReachedIsReturned() {
		final LevelLog ability = new LevelLog();
		this.unit.add(this.simulation, ability);
		assertEquals(4, setUnitAbilityLevel(ABILITY_ID, 4));
		assertEquals(Arrays.asList(2, 3, 4), ability.levels);
		ability.levels.clear();
		assertEquals(2, setUnitAbilityLevel(ABILITY_ID, 2));
		assertEquals(Arrays.asList(3, 2), ability.levels);
		ability.levels.clear();
		assertEquals(1, setUnitAbilityLevel(ABILITY_ID, -5));
		assertEquals(Arrays.asList(1), ability.levels);
	}
}
