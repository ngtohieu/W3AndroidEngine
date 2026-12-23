package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;

/** Whom the bouncing missile of an ability goes to next. */
class BouncingProjectileTest {
	private static final int CAST_ID = 1;

	private final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, 4096, 2048), 64f);
	private int units;

	private TestSimulation simulation;
	private CUnit target;

	@BeforeEach
	void setUp() {
		this.simulation = TestObjects.allocate(TestSimulation.class);
		this.simulation.targets = new ArrayList<>();
		TestObjects.set(this.simulation, "worldCollision", this.collision);
		this.target = unit("target", 1000, 1000);
	}

	private List<String> targetsOf(final int bounces, final boolean severalHitsPerUnit) {
		final CUnit caster = TestObjects.allocate(TestUnit.class);
		final ABAction action = AbilityBuilderGsonBuilder.create()
				.fromJson("{\"type\":\"createUnitTargetedBouncingProjectile\","
						+ "\"source\":{\"type\":\"getAbilityTargetedUnit\"},"
						+ "\"target\":{\"type\":\"getAbilityTargetedUnit\"},"
						+ "\"id\":{\"type\":\"getWar3IDFromString\",\"id\":\"Adcn\"},"
						+ "\"range\":{\"type\":\"rawFloat\",\"value\":500},"
						+ "\"bounces\":{\"type\":\"rawInteger\",\"value\":" + bounces + "},"
						+ "\"allowMultipleBouncesPerUnit\":{\"type\":\"rawBoolean\",\"value\":\"" + severalHitsPerUnit
						+ "\"}}", ABAction.class);
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + CAST_ID, this.target);
		action.runAction(this.simulation, caster, localStore, CAST_ID);
		return this.simulation.targets;
	}

	@Test
	void theMissileGoesFromEachUnitToTheNearestOneNotHitYet() {
		// Found in another order than that of their distances.
		unit("fourth", 1400, 1000);
		unit("second", 1000, 1250);
		unit("first", 900, 1000);
		unit("third", 1300, 1000);
		unit("out of reach", 3000, 1000);
		assertEquals(Arrays.asList("target", "first", "second", "third", "fourth"), targetsOf(4, false));
	}

	@Test
	void theMissileStopsAfterItsBounces() {
		unit("first", 1100, 1000);
		unit("second", 1200, 1000);
		unit("third", 1300, 1000);
		assertEquals(Arrays.asList("target", "first", "second"), targetsOf(2, false));
	}

	@Test
	void aMissileThatMayHitAUnitTwiceGoesBackAndForth() {
		unit("near", 1100, 1000);
		unit("far", 1400, 1000);
		assertEquals(Arrays.asList("target", "near", "target", "near"), targetsOf(3, true));
	}

	@Test
	void aUnitThatDiesUnderTheMissilePassesItOnAndIsNotHitAgain() {
		final CUnit first = unit("first", 1100, 1000);
		unit("second", 1200, 1000);
		unit("third", 1300, 1000);
		this.simulation.dies = first;
		this.simulation.collision = this.collision;
		assertEquals(Arrays.asList("target", "first", "target", "second", "third"), targetsOf(4, true));
	}

	private CUnit unit(final String name, final float x, final float y) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final TestUnit unit = TestObjects.allocate(TestUnit.class);
		unit.name = name;
		TestObjects.set(unit, "handleId", ++this.units);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		for (final String part : new String[] { "Placement", "Death", "Movement" }) {
			TestObjects.set(unit, part.toLowerCase(Locale.ROOT), newState("CUnit" + part + "State"));
		}
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		this.collision.addUnit(unit);
		return unit;
	}

	private static Object newState(final String name) {
		try {
			final Constructor<?> constructor = Class.forName(CUnit.class.getPackage().getName() + "." + name)
					.getDeclaredConstructor();
			constructor.setAccessible(true);
			return constructor.newInstance();
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private static final class TestUnit extends CUnit {
		private String name;

		private TestUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}
	}

	/** Every missile arrives at once. */
	private static final class TestSimulation extends CSimulation {
		private List<String> targets;
		private CUnit dies;
		private CWorldCollision collision;

		private TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		public CAbilityProjectile createProjectile(final CUnit source, final War3ID spellAlias, final float launchX,
				final float launchY, final float launchFacing, final Float speed, final Boolean homing,
				final AbilityTarget target, final CAbilityProjectileListener projectileListener) {
			this.targets.add(((TestUnit) target).name);
			if (this.targets.size() > 20) {
				throw new AssertionError("no end: " + this.targets);
			}
			if (target == this.dies) {
				TestObjects.set(target, "life", 0f);
				this.collision.removeUnit(this.dies);
			}
			projectileListener.onHit(this, null, target);
			return null;
		}
	}
}
