package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit.ABActionSetSpeed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectMovementSpeedPcnt;

/** A unit's speed keeps its fraction from the base through bonuses, slows and limits into the steps it walks. */
class FractionalSpeedTest {
	private static final War3ID TYPE = War3ID.fromString("hfoo");
	private static final int CELLS = 256;
	private static final float START = 512f;

	private static CUnit unit(final int speed) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "movementType", PathingGrid.MovementType.FOOT);
		TestObjects.set(type, "speed", speed);
		TestObjects.set(type, "turnRate", 0.6f);
		TestObjects.set(type, "propWindow", 60f);
		final CUnit unit = new CUnit(1, 0, START, START, 100f, TYPE, 0f, 0f, 100, 0f, 0, speed,
				522, 0, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		return unit;
	}

	private static void slow(final CUnit unit, final float part) {
		unit.nonStackingStatBuffs
				.add(new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "slow", -part));
		CUnitStats.computeDerivedFields(unit, NonStackingStatBuffType.MVSPDPCT);
	}

	private static CUnit upgradedAndSlowed() {
		final CUnit unit = unit(270);
		new CUpgradeEffectMovementSpeedPcnt(0.1f, 0f).apply(null, unit, 1);
		slow(unit, 0.05f);
		return unit;
	}

	@Test
	void anUpgradeAndASlowLeaveTheFraction() {
		assertEquals(282.15f, upgradedAndSlowed().getSpeed(), 0.0001f);
		assertEquals(-14.85f, upgradedAndSlowed().getSpeedBonus(), 0.0001f);
	}

	@Test
	void anUpgradeOfAPartOfTheTypesSpeedIsNotRounded() {
		final CUnit unit = unit(275);
		final CUpgradeEffectMovementSpeedPcnt upgrade = new CUpgradeEffectMovementSpeedPcnt(0.05f, 0f);
		upgrade.apply(null, unit, 1);
		assertEquals(288.75f, unit.getSpeed(), 0.0001f);
		upgrade.unapply(null, unit, 1);
		assertEquals(275f, unit.getSpeed(), 0.0001f);
	}

	@Test
	void theLimitsAreFractions() {
		final CUnit unit = new CUnit(1, 0, 0f, 0f, 100f, TYPE, 0f, 0f, 100, 0f, 0, 300, 400.5f,
				100.25f, unit(300).getUnitType());
		unit.setSpeed(500);
		assertEquals(400.5f, unit.getSpeed());
		unit.setSpeed(400.25f);
		assertEquals(400.25f, unit.getSpeed());
		unit.setSpeed(100);
		assertEquals(100.25f, unit.getSpeed());
		unit.setMinSpeed(90.5f);
		unit.setSpeed(1);
		assertEquals(90.5f, unit.getSpeed());
	}

	/** A game whose limits for units are fractions, with one unit type that sets none of its own. */
	private static CSimulation gameWithLimits(final CUnitType type) {
		return gameWithLimits(type, 150.5f, 400.25f, 0, 0);
	}

	private static CSimulation gameWithLimits(final CUnitType type, final float minUnit, final float maxUnit,
			final float minBuilding, final float maxBuilding) {
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "minUnitSpeed", minUnit);
		TestObjects.set(constants, "maxUnitSpeed", maxUnit);
		TestObjects.set(constants, "minBldgSpeed", minBuilding);
		TestObjects.set(constants, "maxBldgSpeed", maxBuilding);
		final Map<War3ID, CUnitType> types = new HashMap<>();
		types.put(TYPE, type);
		final CUnitData unitData = TestObjects.allocate(CUnitData.class);
		TestObjects.set(unitData, "unitData", new DataTable(null));
		TestObjects.set(unitData, "unitIdToUnitType", types);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "gameplayConstants", constants);
		TestObjects.set(simulation, "unitData", unitData);
		return simulation;
	}

	private static CUnit create(final CSimulation simulation) {
		return simulation.getUnitData().create(simulation, 0, TYPE, 0f, 0f, 0f, null, new HandleIdAllocator(), -1, -1);
	}

	private static void percent(final CUnit unit, final String key, final float value) {
		unit.nonStackingStatBuffs.add(new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, key, value));
		CUnitStats.computeDerivedFields(unit, NonStackingStatBuffType.MVSPDPCT);
	}

	@Test
	void anUpgradeAnAuraAndASlowTogetherLeaveTheFraction() {
		final CSimulation simulation = gameWithLimits(unit(275).getUnitType(), 150, 522, 25, 400);
		final CUnit unit = create(simulation);
		final CUpgradeEffectMovementSpeedPcnt upgrade = new CUpgradeEffectMovementSpeedPcnt(0.05f, 0f);
		upgrade.apply(simulation, unit, 1);
		percent(unit, "aura", 0.1f);
		assertEquals(317.625f, unit.getSpeed(), 0.0001f);
		percent(unit, "slow", -0.25f);
		assertEquals(245.4375f, unit.getSpeed(), 0.0001f);
		upgrade.unapply(simulation, unit, 1);
		assertEquals(233.75f, unit.getSpeed(), 0.0001f);
	}

	@Test
	void theUsualLimitsHoldTheSumOfAllBonusesAndNotItsParts() {
		final CSimulation simulation = gameWithLimits(unit(275).getUnitType(), 150, 522, 25, 400);
		final CUnit unit = create(simulation);
		percent(unit, "haste", 0.89f);
		assertEquals(519.75f, unit.getSpeed(), 0.0001f);
		percent(unit, "aura", 0.1f);
		assertEquals(522f, unit.getSpeed());
		percent(unit, "slow", -0.45f);
		assertEquals(423.5f, unit.getSpeed(), 0.0001f);
		percent(unit, "frost", -0.99f);
		assertEquals(151.25f, unit.getSpeed(), 0.0001f);
		percent(unit, "mud", -0.01f);
		assertEquals(150f, unit.getSpeed());
	}

	/** The map's limits for structures hold an uprooted Ancient's kind of type, those for units do not. */
	@Test
	void aStructureHasTheMapsLimitsForStructures() {
		final CUnitType type = unit(40).getUnitType();
		TestObjects.set(type, "building", true);
		final CSimulation simulation = gameWithLimits(type, 150, 522, 30.5f, 60.25f);
		final CUnit structure = create(simulation);
		assertEquals(40f, structure.getSpeed());
		percent(structure, "aura", 0.1f);
		assertEquals(44f, structure.getSpeed(), 0.0001f);
		percent(structure, "haste", 0.5f);
		assertEquals(60.25f, structure.getSpeed());
		percent(structure, "slow", -0.99f);
		assertEquals(30.5f, structure.getSpeed());
	}

	@Test
	void aTypesOwnLimitsComeBeforeTheMaps() {
		final CUnitType type = unit(40).getUnitType();
		TestObjects.set(type, "building", true);
		TestObjects.set(type, "minSpeed", 10);
		TestObjects.set(type, "maxSpeed", 100);
		final CSimulation simulation = gameWithLimits(type, 150, 522, 30.5f, 60.25f);
		final CUnit structure = create(simulation);
		structure.setSpeed(99.5f);
		assertEquals(99.5f, structure.getSpeed());
		structure.setSpeed(200);
		assertEquals(100f, structure.getSpeed());
		structure.setSpeed(1);
		assertEquals(10f, structure.getSpeed());
	}

	@Test
	void aNewUnitTakesTheFractionsOfTheGamesLimits() {
		final CSimulation simulation = gameWithLimits(unit(300).getUnitType());
		final CUnit unit = simulation.getUnitData().create(simulation, 0, TYPE, 0f, 0f, 0f, null,
				new HandleIdAllocator(), -1, -1);
		unit.setSpeed(500);
		assertEquals(400.25f, unit.getSpeed());
		unit.setSpeed(1);
		assertEquals(150.5f, unit.getSpeed());
	}

	@Test
	void aFormsMinimumSpeedIsAFraction() {
		final CUnit unit = unit(300);
		final ABActionSetSpeed action = new ABActionSetSpeed();
		TestObjects.set(action, "unit", new ABUnitCallback() {
			@Override
			public CUnit callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				return caster;
			}
		});
		TestObjects.set(action, "value", new ABIntegerCallback() {
			@Override
			public Integer callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				return 100;
			}
		});
		TestObjects.set(action, "minSpeedOfType", new ABIDCallback() {
			@Override
			public War3ID callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				return TYPE;
			}
		});
		action.runAction(gameWithLimits(unit(300).getUnitType()), unit, new HashMap<>(), 0);
		assertEquals(150.5f, unit.getSpeed());
	}

	@Test
	void aGroupWalksAtTheFractionOfItsSlowestUnit() {
		final CUnit slow = unit(270);
		slow.setSpeed(270.5f);
		final CUnit fast = unit(320);
		for (final CUnit member : Arrays.asList(slow, fast)) {
			member.moveBehavior = new CBehaviorMove(member);
			member.orders.currentBehavior = member.moveBehavior;
			member.moveBehavior.reset(OrderIds.move, new AbilityPointTarget(2000f, 2000f));
		}
		CGroupMove.linkMoving(Arrays.asList(slow, fast), true);
		assertEquals(270.5f, fast.moveBehavior.getGroup().limitSpeed(fast, fast.getSpeed()));
	}

	/** Calls the native of a script. */
	private static JassValue call(final String name, final CUnit unit, final Double... arguments)
			throws ReflectiveOperationException {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		globals.registerHandleType("unit");
		globals.registerHandleType("destructable");
		globals.registerHandleType("location");
		final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
		final Object environment = TestObjects.allocate(environmentType);
		TestObjects.set(environment, "jassProgramVisitor", program);
		final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives")
				.getDeclaredConstructor(environmentType);
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(environment), "registerPositionAndMovement", new Class<?>[0]);
		final List<JassValue> values = new ArrayList<>();
		values.add(new HandleJassValue(globals.getHandleType("handle"), unit));
		for (final Double argument : arguments) {
			values.add(RealJassValue.of(argument));
		}
		return program.getJassNativeManager().getUndeclaredNative(name).call(values, globals,
				TestObjects.allocate(TriggerExecutionScope.class));
	}

	@Test
	void aScriptSetsAndReadsAFraction() throws ReflectiveOperationException {
		final CUnit unit = unit(270);
		call("SetUnitMoveSpeed", unit, 282.75);
		assertEquals(282.75f, unit.getSpeed());
		assertEquals(282.75, ((RealJassValue) call("GetUnitMoveSpeed", unit)).getValue());
	}

	@Test
	void aSpeedThatIsNoNumberOrEndlessStaysOneTheBonusesCanBeTakenFrom() throws ReflectiveOperationException {
		final CUnit unit = unit(270);
		slow(unit, 0.5f);
		call("SetUnitMoveSpeed", unit, Double.POSITIVE_INFINITY);
		assertEquals(522f, unit.getSpeed());
		call("SetUnitMoveSpeed", unit, Double.NaN);
		assertEquals(0f, unit.getSpeed());
	}

	private static CSimulation openGround() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		final Rectangle bounds = new Rectangle(0, 0, CELLS * 32f, CELLS * 32f);
		TestObjects.set(simulation, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		TestObjects.set(simulation, "worldCollision", new CWorldCollision(bounds, 64f));
		TestObjects.set(simulation, "regionManager", new CRegionManager(bounds, simulation.getPathingGrid()));
		return simulation;
	}

	/** Sends the unit off along the x axis and makes the steps of the game. */
	private static void walk(final CUnit unit, final float distance, final int steps) throws IOException {
		final CSimulation simulation = openGround();
		unit.setPathingDisabled(true);
		final CBehaviorMove move = new CBehaviorMove(unit);
		move.reset(OrderIds.move, new AbilityPointTarget(START + distance, START));
		// The first update pushes the unit off others and tells the render side, which is not there.
		TestObjects.set(move, "firstUpdate", false);
		for (int i = 0; i < steps; i++) {
			TestObjects.set(simulation, "gameTurnTick", i);
			move.update(simulation);
		}
	}

	/** The time walked in 100 game steps: all but the first unit tick, at the end of which the unit sets out. */
	private static final float WALKED_TIME = (100 * WarsmashConstants.SIMULATION_STEP_TIME) - 0.03f;

	@Test
	void aHundredStepsCoverTheExactDistance() throws IOException {
		final CUnit unit = upgradedAndSlowed();
		walk(unit, 4000f, 100);
		assertEquals(282.15f * WALKED_TIME, unit.getX() - START, 0.02f);
		assertEquals(START, unit.getY());
	}

	@Test
	void aWholeSpeedCoversTheExactDistance() throws IOException {
		final CUnit unit = unit(270);
		walk(unit, 4000f, 100);
		assertEquals(270 * WALKED_TIME, unit.getX() - START, 0.02f);
		assertEquals(START, unit.getY());
	}
}
