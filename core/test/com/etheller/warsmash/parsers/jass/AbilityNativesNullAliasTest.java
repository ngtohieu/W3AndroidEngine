package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAreaBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemShadowSight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemStaffHome;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemVampiricPotion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CAbilityPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CBuffPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilityConsecration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** A buff an ability builder made without an id has none: it reads as 0 and is never the buff that is looked for. */
class AbilityNativesNullAliasTest {
	private static final War3ID ALIAS = War3ID.fromString("AIxx");
	private static final War3ID BUFF = War3ID.fromString("BIxx");

	/** A unit whose buffs are only listed: what a buff does to its unit is not what these tests are about. */
	private static final class ListingUnit extends CUnit {
		private final List<CAbility> removed = new ArrayList<>();
		private final List<CAbility> added = new ArrayList<>();

		ListingUnit(final CUnitType type) {
			super(1, 0, 0f, 0f, 100f, War3ID.fromString("hfoo"), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
		}

		@Override
		public void add(final CSimulation simulation, final CBuff ability) {
			this.added.add(ability);
		}

		@Override
		public void remove(final CSimulation simulation, final CBuff ability) {
			this.removed.add(ability);
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
			return true;
		}

		@Override
		public void placeAroundStructure(final CSimulation simulation, final CUnit structure) {
		}
	}

	private static ListingUnit unit() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.of(CUnitClassification.TOWNHALL));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "upgradesTo", new ArrayList<War3ID>());
		return new ListingUnit(type);
	}

	private static CSimulation simulation(final CUnit... units) {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(simulation, "simulationRenderController", new NoRenderController(null));
		TestObjects.set(simulation, "units", new ArrayList<>(Arrays.asList(units)));
		TestObjects.set(simulation, "newUnits", new ArrayList<CUnit>());
		return simulation;
	}

	/** What applying a buff does on a unit that has only the given ones. */
	private interface Application {
		void apply(CSimulation simulation, CUnit unit);
	}

	/**
	 * The buff the application makes, put on the unit after one of the same class without an id and one with another
	 * id: only the buff itself is replaced.
	 */
	private static void assertReplacesOnlyItsOwn(final Application application) {
		final ListingUnit unit = unit();
		final CSimulation simulation = simulation(unit);
		final List<CAbility> held = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			application.apply(simulation, unit);
			held.add(unit.added.get(i));
		}
		assertEquals(List.of(), unit.removed);
		TestObjects.set(held.get(0), "alias", null);
		TestObjects.set(held.get(1), "alias", ALIAS);
		TestObjects.set(unit, "abilities", held);

		application.apply(simulation, unit);
		assertEquals(1, unit.removed.size());
		assertEquals(held.get(2).getHandleId(), unit.removed.get(0).getHandleId());
		assertEquals(4, unit.added.size());
	}

	private static <T extends CAbility> T withBuff(final T ability) {
		TestObjects.set(ability, "buffId", BUFF);
		return ability;
	}

	private static int call(final String nativeName, final CAbility ability) throws Exception {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", simulation());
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
				globals.loadTypeDefinition(message.substring("Unknown type: ".length()), "handle");
			}
		}
		final JassFunction function = program.getJassNativeManager().getUndeclaredNative(nativeName);
		return function.call(List.of(new HandleJassValue(globals.getHandleType("handle"), ability)), globals, null)
				.visit(IntegerJassValueVisitor.getInstance());
	}

	private static CAbility builderBuff(final War3ID alias) {
		return new ABTimedBuff(5, alias, new HashMap<>(), null, null, 1f, false, null, null, null, 0, false, true, true);
	}

	@Test
	void theNativesReadABuffWithoutAnIdAsZero() throws Exception {
		for (final String nativeName : new String[] { "GetAbilityAliasId", "BlzGetAbilityId", "GetAbilityCodeId" }) {
			assertEquals(0, call(nativeName, null), nativeName);
			assertEquals(0, call(nativeName, builderBuff(null)), nativeName);
			assertEquals(BUFF.getValue(), call(nativeName, builderBuff(BUFF)), nativeName);
		}
	}

	@Test
	void anAreaBuffReplacesOnlyItsOwnBuff() {
		final CAbilityItemAreaBuff ability = withBuff(
				new CAbilityItemAreaBuff(9, ALIAS, OrderIds.replenish, NonStackingStatBuffType.MVSPD));
		assertReplacesOnlyItsOwn((simulation, unit) -> TestObjects.call(ability, "applyBuff",
				new Class<?>[] { CSimulation.class, CUnit.class }, simulation, unit));
	}

	@Test
	void aVampiricPotionReplacesOnlyItsOwnBuff() {
		final CAbilityItemVampiricPotion ability = withBuff(new CAbilityItemVampiricPotion(9, ALIAS));
		assertReplacesOnlyItsOwn((simulation, unit) -> TestObjects.call(ability, "applyPotion",
				new Class<?>[] { CSimulation.class, CUnit.class }, simulation, unit));
	}

	@Test
	void shadowSightReplacesOnlyItsOwnBuff() {
		final CAbilityItemShadowSight ability = withBuff(new CAbilityItemShadowSight(9, ALIAS));
		assertReplacesOnlyItsOwn((simulation, unit) -> ability.doEffect(simulation, unit, unit));
	}

	@Test
	void sanctuaryReplacesOnlyItsOwnBuff() {
		final CAbilityItemStaffHome ability = withBuff(new CAbilityItemStaffHome(9, ALIAS, true));
		assertReplacesOnlyItsOwn((simulation, unit) -> ability.doEffect(simulation, unit, unit));
	}

	@Test
	void consecrationReplacesOnlyItsOwnBuff() {
		final CAbilityConsecration ability = new CAbilityConsecration(9, ALIAS);
		assertReplacesOnlyItsOwn((simulation, unit) -> TestObjects.call(ability, "refresh",
				new Class<?>[] { CSimulation.class, CUnit.class, War3ID.class, float.class, boolean.class }, simulation,
				unit, BUFF, 1f, true));
	}

	@Test
	void phoenixFireBurnsAUnitThatHasOnlyOtherBuffs() {
		final CAbilityPhoenixFire ability = new CAbilityPhoenixFire(9, ALIAS, ALIAS, 0f, 1f, 600f, 1f, 3f, BUFF,
				EnumSet.noneOf(CTargetType.class));
		final CBuffPhoenixFire unnamed = new CBuffPhoenixFire(10, null, 3f, null, 1f);
		final CBuffPhoenixFire other = new CBuffPhoenixFire(11, ALIAS, 3f, null, 1f);
		assertEquals(false, isBurning(ability, unnamed, other));
		assertEquals(true, isBurning(ability, unnamed, other, new CBuffPhoenixFire(12, BUFF, 3f, null, 1f)));
	}

	private static Object isBurning(final CAbilityPhoenixFire ability, final CAbility... buffs) {
		final ListingUnit unit = unit();
		TestObjects.set(unit, "abilities", new ArrayList<>(Arrays.asList(buffs)));
		return TestObjects.call(ability, "isBurning", new Class<?>[] { CUnit.class }, unit);
	}
}
