package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.farseer.CAbilityChainLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * When Chain Lightning hits: the first target 0.25 s after the spell effect, every jump 0.25 s after the hit before it.
 */
class ChainLightningTimingTest {
	private static final int START_TICK = 100;
	private static final int TICKS_PER_SECOND = 20;
	/** The last damage is 61.965. */
	private static final List<String> ALL_HITS = Arrays.asList("0.25 T 85.00", "0.50 A 76.50", "0.75 B 68.85",
			"1.00 C 61.96");

	private final List<String> hits = new ArrayList<>();
	private final List<String> lightnings = new ArrayList<>();
	private CWorldCollision collision;
	private CSimulation simulation;
	private CUnit caster;
	private NamedUnit target;
	private int tick;

	@BeforeEach
	void setUp() {
		this.tick = START_TICK;
		this.collision = new CWorldCollision(new Rectangle(0, 0, 4096, 2048), 64f);
		this.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.simulation, "worldCollision", this.collision);
		TestObjects.set(this.simulation, "projectiles", new ArrayList<>());
		TestObjects.set(this.simulation, "newProjectiles", new ArrayList<>());
		TestObjects.set(this.simulation, "seededRandom", new Random(1));
		TestObjects.set(this.simulation, "gameTurnTick", this.tick);
		TestObjects.set(this.simulation, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, arguments) -> {
							if (!method.getName().equals("createLightning")) {
								return null;
							}
							final String name = ((NamedUnit) arguments[3]).name;
							this.lightnings.add(seconds() + " +" + name);
							return Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
									new Class<?>[] { SimulationRenderComponentLightning.class },
									(lightning, call, none) -> {
										if (call.getName().equals("remove")) {
											this.lightnings.add(seconds() + " -" + name);
										}
										return null;
									});
						}));
		this.caster = unit("caster", 100);
		// Only the next one of the row is within a jump of 500.
		this.target = unit("T", 500);
		unit("A", 900);
		unit("B", 1300);
		unit("C", 1700);
	}

	private String seconds() {
		return String.format(Locale.ROOT, "%.2f", (this.tick - START_TICK) / (double) TICKS_PER_SECOND);
	}

	private NamedUnit unit(final String name, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final NamedUnit unit = TestObjects.allocate(NamedUnit.class);
		unit.name = name;
		unit.test = this;
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 1000f);
		for (final String part : new String[] { "Placement", "Death", "Movement" }) {
			TestObjects.set(unit, part.toLowerCase(Locale.ROOT), newState("CUnit" + part + "State"));
		}
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", 1000f);
		if (!name.equals("caster")) {
			this.collision.addUnit(unit);
		}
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

	private void cast() {
		final CAbilityChainLightning ability = new CAbilityChainLightning(1, War3ID.fromString("AOcl"));
		TestObjects.set(ability, "damagePerTarget", 85f);
		TestObjects.set(ability, "damageReductionPerTarget", 0.1f);
		TestObjects.set(ability, "numberOfTargetsHit", 4);
		TestObjects.set(ability, "areaOfEffect", 500f);
		ability.doEffect(this.simulation, this.caster, this.target);
	}

	/** Runs the effects of the game's steps up to the given time after the spell effect. */
	private void runTo(final double seconds) {
		final List<CEffect> effects = this.simulation.getProjectiles();
		final List<?> added = (List<?>) TestObjects.get(this.simulation, "newProjectiles");
		while (this.tick < (START_TICK + (int) Math.round(seconds * TICKS_PER_SECOND))) {
			this.tick++;
			TestObjects.set(this.simulation, "gameTurnTick", this.tick);
			takeAdded(effects, added);
			for (final Iterator<CEffect> iterator = effects.iterator(); iterator.hasNext();) {
				if (iterator.next().update(this.simulation)) {
					iterator.remove();
				}
			}
			takeAdded(effects, added);
		}
	}

	private static void takeAdded(final List<CEffect> effects, final List<?> added) {
		for (final Object effect : added) {
			effects.add((CEffect) effect);
		}
		added.clear();
	}

	@Test
	void everyHitComesAQuarterSecondAfterTheOneBefore() {
		cast();
		assertEquals(Collections.emptyList(), this.hits);
		assertEquals(Collections.singletonList("0.00 +T"), this.lightnings);
		runTo(4);
		assertEquals(ALL_HITS, this.hits);
		assertEquals(Arrays.asList("0.00 +T", "0.50 +A", "0.75 +B", "1.00 +C", "2.00 -T", "2.50 -A", "2.75 -B",
				"3.00 -C"), this.lightnings);
		assertEquals(Collections.emptyList(), this.simulation.getProjectiles());
	}

	@Test
	void aFirstTargetRemovedBeforeItsHitEndsTheChain() {
		for (final double removal : new double[] { 0.1, 0.2 }) {
			this.hits.clear();
			this.lightnings.clear();
			setUp();
			cast();
			runTo(removal);
			TestObjects.set(this.target, "removedFromGame", true);
			runTo(4);
			assertEquals(Collections.emptyList(), this.hits, "removed at " + removal);
			assertEquals(Arrays.asList("0.00 +T", "2.00 -T"), this.lightnings);
			assertEquals(Collections.emptyList(), this.simulation.getProjectiles());
		}
	}

	@Test
	void aFirstTargetWhoseRemovalIsStillToBeCarriedOutEndsTheChain() {
		cast();
		runTo(0.2);
		TestObjects.set(this.target, "removalPending", true);
		runTo(4);
		assertEquals(Collections.emptyList(), this.hits);
	}

	@Test
	void aFirstTargetRemovedAfterItsHitChangesNothing() {
		cast();
		runTo(0.3);
		TestObjects.set(this.target, "removedFromGame", true);
		runTo(4);
		assertEquals(ALL_HITS, this.hits);
	}

	/** May be targeted by everything and notes the hits it takes. */
	private static class NamedUnit extends CUnit {
		private String name;
		private ChainLightningTimingTest test;

		private NamedUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			return true;
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage) {
			this.test.hits.add(this.test.seconds() + " " + this.name + " "
					+ String.format(Locale.ROOT, "%.2f", damage));
			return damage;
		}
	}
}
