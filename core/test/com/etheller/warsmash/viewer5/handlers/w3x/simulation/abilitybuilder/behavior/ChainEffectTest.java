package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.Reader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** When, whom and how much Healing Wave and Chain Lightning hit, and how long their lightnings stay. */
class ChainEffectTest {
	private static final int START_TICK = 100;
	private static final int CAST_ID = 1;

	private final List<String> hits = new ArrayList<>();
	private final List<Long> hitThousandths = new ArrayList<>();
	private final List<String> lightnings = new ArrayList<>();
	private CWorldCollision collision;
	private CSimulation simulation;
	private TestUnit caster;
	private int tick;

	@BeforeEach
	void setUp() {
		this.tick = START_TICK;
		this.collision = new CWorldCollision(new Rectangle(0, 0, 4096, 2048), 64f);
		this.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.simulation, "worldCollision", this.collision);
		TestObjects.set(this.simulation, "gameTurnTick", this.tick);
		TestObjects.set(this.simulation, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.simulation, "timerQueue", new CTimerQueue());
		TestObjects.set(this.simulation, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.simulation, "addedTimers", new ArrayList<CTimer>());
		TestObjects.set(this.simulation, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, arguments) -> {
							if (method.getName().equals("createAbilityLightning")) {
								this.lightnings.add(seconds() + " " + arguments[2] + ">" + arguments[3] + " for "
										+ arguments[5]);
							}
							return null;
						}));
		this.caster = unit("caster", 100, 1000, 1000);
	}

	private String seconds() {
		return String.format(Locale.ROOT, "%.2f", (this.tick - START_TICK) / 20.0);
	}

	private TestUnit unit(final String name, final float x, final float y, final float life) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final TestUnit unit = TestObjects.allocate(TestUnit.class);
		unit.name = name;
		unit.test = this;
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", life);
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

	private static AbilityBuilderParser parser(final String abilityId) throws Exception {
		try (Reader reader = Files.newBufferedReader(Path.of("assets/abilityBehaviors/Chains.json"),
				StandardCharsets.UTF_8)) {
			final Map<String, AbilityBuilderParser> parsers = new HashMap<>();
			for (final AbilityBuilderParser parser : AbilityBuilderGsonBuilder.create()
					.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
				if (parser.getParentId() != null) {
					parser.updateFromParent(parsers.get(parser.getParentId()));
				}
				parsers.put(parser.getIds().get(0).getId(), parser);
			}
			return parsers.get(abilityId);
		}
	}

	private void cast(final String abilityId, final String amount, final String targets, final String reduction,
			final CUnit target) throws Exception {
		final AbilityBuilderParser parser = parser(abilityId);
		final AbilityBuilderConfiguration config = new AbilityBuilderConfiguration(parser, parser.getIds().get(0));
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITY,
				Proxy.newProxyInstance(AbilityBuilderActiveAbility.class.getClassLoader(),
						new Class<?>[] { AbilityBuilderActiveAbility.class }, (proxy, method, arguments) -> {
							switch (method.getName()) {
							case "getArea":
								return 500f;
							case "getConfig":
								return config;
							case "getTargetsAllowed":
								return EnumSet.noneOf(CTargetType.class);
							default:
								throw new UnsupportedOperationException(method.getName());
							}
						}));
		localStore.put(ABLocalStoreKeys.ALIAS, War3ID.fromString(abilityId));
		localStore.put(ABLocalStoreKeys.CURRENTLEVEL, 1);
		localStore.put(ABLocalStoreKeys.LEVELDATA,
				Collections.singletonList(new CAbilityTypeAbilityBuilderLevelData(EnumSet.noneOf(CTargetType.class),
						500, 700, 0, 0, 0, 0, null, null, 0, Arrays.asList(amount, targets, reduction), null, null)));
		localStore.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + CAST_ID, target);
		for (final ABAction action : config.getOnEndCasting()) {
			action.runAction(this.simulation, this.caster, localStore, CAST_ID);
		}
	}

	private void healingWave(final CUnit target) throws Exception {
		cast("AOhw", "130", "3", "0.25", target);
	}

	/** Runs the timers of the game's steps up to the given time after the spell effect. */
	private void runTo(final double seconds) {
		while (this.tick < (START_TICK + (int) Math.round(seconds * 20))) {
			this.tick++;
			TestObjects.set(this.simulation, "gameTurnTick", this.tick);
			TestObjects.call(this.simulation, "fireDueTimers", new Class<?>[0]);
		}
	}

	@Test
	void healingWaveHealsEveryTargetAQuarterSecondAfterTheOneBefore() throws Exception {
		final TestUnit target = unit("T", 500, 1000, 200);
		unit("A", 800, 1000, 300);
		unit("B", 1100, 1000, 400);
		unit("C", 1400, 1000, 500);
		healingWave(target);
		assertEquals(Collections.emptyList(), this.hits);
		assertEquals(Collections.singletonList("0.00 caster>T for 2.0"), this.lightnings);
		runTo(5);
		assertEquals(Arrays.asList("0.25 T 130.0", "0.50 A 97.5", "0.75 B 73.1"), this.hits);
		assertEquals(Arrays.asList("0.00 caster>T for 2.0", "0.25 T>A for 2.0", "0.50 A>B for 2.0"),
				this.lightnings);
	}

	@Test
	void theHitsAreCountedFromTheExactMomentOfTheEffect() throws Exception {
		final TestUnit target = unit("T", 500, 1000, 200);
		unit("A", 800, 1000, 300);
		// The cast point is over 0.02 s before the end of the step.
		TestObjects.set(this.simulation, "timerFiringExactTime", (START_TICK * 0.05) - 0.02);
		healingWave(target);
		TestObjects.set(this.simulation, "timerFiringExactTime", Double.NaN);
		runTo(5);
		assertEquals(Arrays.asList(230L, 480L), this.hitThousandths);
	}

	@Test
	void healingWaveGoesToTheOneMissingTheMostLife() throws Exception {
		final TestUnit target = unit("T", 1000, 1000, 200);
		unit("near", 1050, 1000, 900);
		unit("worst", 1400, 1000, 100.5f);
		unit("whole", 1040, 1000, 1000);
		unit("bad", 1200, 1000, 101);
		healingWave(target);
		runTo(5);
		assertEquals(Arrays.asList("0.25 T 130.0", "0.50 worst 97.5", "0.75 bad 73.1"), this.hits);
	}

	@Test
	void healingWaveDoesNotBringBackATargetThatDiedMeanwhile() throws Exception {
		final TestUnit target = unit("T", 1000, 1000, 200);
		healingWave(target);
		runTo(0.2);
		TestObjects.set(target, "life", 0f);
		runTo(5);
		assertEquals(Collections.emptyList(), this.hits);
	}

	@Test
	void chainLightningGoesToTheNearestAndStaysOneSecond() throws Exception {
		final TestUnit target = unit("T", 1000, 1000, 1000);
		// Found in another order than that of their distances, on both sides.
		unit("far", 1400, 1000, 1000);
		unit("second", 1000, 1250, 1000);
		unit("first", 900, 1000, 1000);
		unit("middle", 1300, 1000, 1000);
		unit("other side", 1000, 700, 1000);
		cast("AOcl", "100", "3", "0.25", target);
		runTo(5);
		assertEquals(Arrays.asList("0.25 T 100.0", "0.50 first 75.0", "0.75 second 56.3"), this.hits);
		assertEquals(Arrays.asList("0.00 caster>T for 1.0", "0.25 T>first for 1.0", "0.50 first>second for 1.0"),
				this.lightnings);
	}

	@Test
	void aNextTargetRemovedBeforeItsHitEndsTheChain() throws Exception {
		final TestUnit target = unit("T", 1000, 1000, 1000);
		final TestUnit next = unit("next", 1100, 1000, 1000);
		unit("other", 1200, 1000, 1000);
		cast("AOcl", "100", "3", "0.25", target);
		runTo(0.4);
		TestObjects.set(next, "removedFromGame", true);
		runTo(5);
		assertEquals(Collections.singletonList("0.25 T 100.0"), this.hits);
	}

	/** May be seen by everybody and notes the hits it takes. */
	private static class TestUnit extends CUnit {
		private String name;
		private ChainEffectTest test;

		private TestUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		private void hit(final float amount) {
			this.test.hitThousandths
					.add(Math.round((CTimer.currentTime(this.test.simulation) - (START_TICK * 0.05)) * 1000));
			this.test.hits.add(this.test.seconds() + " " + this.name + " "
					+ String.format(Locale.ROOT, "%.1f", amount));
		}

		@Override
		public boolean isVisible(final CSimulation simulation, final int toPlayerIndex) {
			return !this.name.equals("caster");
		}

		@Override
		public boolean isUnitType(final CUnitTypeJass whichType) {
			return false;
		}

		@Override
		public int getMaximumLife() {
			return 1000;
		}

		@Override
		public boolean isIllusion() {
			return false;
		}

		@Override
		public void heal(final CSimulation game, final float lifeToRegain) {
			hit(lifeToRegain);
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage) {
			hit(damage);
			return damage;
		}

		@Override
		public String toString() {
			return this.name;
		}
	}
}
