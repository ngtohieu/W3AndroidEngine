package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityTornadoDamage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityTornadoWander;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** When and how hard a Tornado hits structures, and where it wanders. */
class TornadoTest {
	private static final int START_TICK = 100;
	private static final float X = 4096;
	private static final float Y = 4096;
	private static final War3ID ALIAS = War3ID.fromString("Atdg");

	private final List<String> hits = new ArrayList<>();
	private final Set<CUnit> sources = new HashSet<>();
	private CWorldCollision collision;
	private TestSimulation simulation;
	private TestUnit tornado;
	private int tick;

	@BeforeEach
	void setUp() {
		this.hits.clear();
		this.sources.clear();
		this.tick = START_TICK;
		this.collision = new CWorldCollision(new Rectangle(0, 0, 8192, 8192), 64f);
		this.simulation = TestObjects.allocate(TestSimulation.class);
		TestObjects.set(this.simulation, "worldCollision", this.collision);
		TestObjects.set(this.simulation, "seededRandom", new Random(3));
		TestObjects.set(this.simulation, "gameTurnTick", this.tick);
		TestObjects.set(this.simulation, "playableMapArea", new Rectangle(0, 0, 8192, 8192));
		this.tornado = unit("tornado", X, false);
	}

	private TestUnit unit(final String name, final float x, final boolean building) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 0f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final TestUnit unit = TestObjects.allocate(TestUnit.class);
		unit.name = name;
		unit.building = building;
		unit.test = this;
		unit.goals = new ArrayList<>();
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 1000f);
		TestObjects.set(unit, "abilities", new ArrayList<CAbility>());
		TestObjects.set(unit, "classifications", EnumSet.noneOf(CUnitClassification.class));
		for (final String part : new String[] { "Placement", "Death", "Movement", "Order" }) {
			TestObjects.set(unit, part.equals("Order") ? "orders" : part.toLowerCase(Locale.ROOT),
					newState("CUnit" + part + "State"));
		}
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", Y);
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

	private static CAbilityTornadoDamage damageAbility() {
		final CAbilityTornadoDamage ability = new CAbilityTornadoDamage(1, ALIAS);
		ability.setAreaOfEffect(650);
		TestObjects.set(ability, "damage", 14f);
		TestObjects.set(ability, "closeRange", 125f);
		TestObjects.set(ability, "closeDamage", 100f);
		TestObjects.set(ability, "buffId", War3ID.NONE);
		return ability;
	}

	/** The time a script sees when the unit part of the present step is over. */
	private String seconds() {
		return String.format(Locale.ROOT, "%.2f", ((this.tick + 1) - START_TICK) / 20.0);
	}

	/** Runs the unit part of the game's steps, up to where a script's timer of the given time would fire. */
	private void runTo(final CAbility ability, final double seconds) {
		while ((this.tick - START_TICK) < Math.round(seconds * 20)) {
			ability.onTick(this.simulation, this.tornado);
			this.tick++;
			TestObjects.set(this.simulation, "gameTurnTick", this.tick);
		}
	}

	@Test
	void theFirstDamageComesExactlyOneSecondAfterTheTornado() {
		unit("near", X + 80, true);
		unit("far", X + 400, true);
		unit("out", X + 700, true);
		unit("footman", X + 60, false);
		final CAbilityTornadoDamage ability = damageAbility();
		ability.onAdd(this.simulation, this.tornado);
		runTo(ability, 0.95);
		assertEquals(Collections.emptyList(), this.hits);
		runTo(ability, 1);
		Collections.sort(this.hits);
		assertEquals(Arrays.asList("1.00 far 14", "1.00 near 100"), this.hits);
		this.hits.clear();
		runTo(ability, 3.5);
		Collections.sort(this.hits);
		assertEquals(Arrays.asList("2.00 far 14", "2.00 near 100", "3.00 far 14", "3.00 near 100"), this.hits);
	}

	@Test
	void aTornadoASpellMadeInsideTheUnitPartOfAStepWaitsASecondToo() {
		unit("near", X + 80, true);
		final CAbilityTornadoDamage ability = damageAbility();
		ability.onAdd(this.simulation, this.tornado);
		// Units made there join the others for the next step.
		this.tick++;
		TestObjects.set(this.simulation, "gameTurnTick", this.tick);
		runTo(ability, 1.5);
		assertEquals(Collections.singletonList("1.05 near 100"), this.hits);
	}

	@Test
	void theInnermostRingCounts() {
		unit("inner", X + 40, true);
		unit("near", X + 80, true);
		unit("far", X + 400, true);
		final CAbilityTornadoDamage ability = damageAbility();
		TestObjects.set(ability, "innerRange", 50f);
		TestObjects.set(ability, "innerDamage", 300f);
		ability.onAdd(this.simulation, this.tornado);
		runTo(ability, 1);
		Collections.sort(this.hits);
		assertEquals(Arrays.asList("1.00 far 14", "1.00 inner 300", "1.00 near 100"), this.hits);
	}

	@Test
	void aRingWithoutDamageOrRadiusIsSkipped() {
		unit("near", X + 80, true);
		final CAbilityTornadoDamage ability = damageAbility();
		TestObjects.set(ability, "closeDamage", 0f);
		ability.onAdd(this.simulation, this.tornado);
		runTo(ability, 1);
		assertEquals(Collections.singletonList("1.00 near 14"), this.hits);
		TestObjects.set(ability, "damage", 0f);
		runTo(ability, 2);
		assertEquals(1, this.hits.size());
	}

	@Test
	void switchingTheAbilityOffAndOnStartsItsSecondOver() {
		unit("far", X + 400, true);
		final CAbilityTornadoDamage ability = damageAbility();
		ability.onAdd(this.simulation, this.tornado);
		runTo(ability, 0.5);
		TestObjects.set(ability, "disabled", (byte) 1);
		runTo(ability, 0.75);
		TestObjects.set(ability, "disabled", (byte) 0);
		runTo(ability, 1.7);
		assertEquals(Collections.emptyList(), this.hits);
		runTo(ability, 2);
		assertEquals(Collections.singletonList("1.75 far 14"), this.hits);
	}

	@Test
	void theCasterOfTheSpellDoesTheDamage() {
		final CAbilityTornadoDamage ability = damageAbility();
		ability.onAdd(this.simulation, this.tornado);
		unit("far", X + 400, true);
		runTo(ability, 1);
		assertEquals(Collections.singleton(this.tornado), this.sources);

		this.sources.clear();
		TestObjects.set(this.tornado, "abilities", new ArrayList<CAbility>(Collections.singletonList(ability)));
		this.simulation.created = this.tornado;
		TestObjects.set(this.simulation, "players",
				new ArrayList<>(Collections.singletonList(TestObjects.allocate(CPlayer.class))));
		final CUnit caster = unit("caster", X, false);
		final ABAction create = AbilityBuilderGsonBuilder.create().fromJson(new StringReader("{\"type\":\"createUnit\","
				+ "\"id\":{\"type\":\"getWar3IDFromString\",\"id\":\"ntor\"},"
				+ "\"loc\":{\"type\":\"getUnitLocation\",\"unit\":{\"type\":\"getCastingUnit\"}},"
				+ "\"addSummonedTag\":{\"type\":\"rawBoolean\",\"value\":\"false\"}}"), ABAction.class);
		create.runAction(this.simulation, caster, new HashMap<>(), 1);
		runTo(ability, 2);
		assertEquals(1, this.sources.size());
		assertSame(caster, this.sources.iterator().next());
	}

	private static CAbilityTornadoWander wanderAbility() {
		final CAbilityTornadoWander ability = new CAbilityTornadoWander(2, War3ID.fromString("Atwa"));
		ability.setCastRange(1400);
		ability.setAreaOfEffect(1500);
		ability.setDuration(2);
		return ability;
	}

	@Test
	void everyLegGoesToAPointAroundTheStart() {
		final CAbilityTornadoWander ability = wanderAbility();
		ability.onAdd(this.simulation, this.tornado);
		double farthest = 0;
		for (int leg = 1; leg <= 100; leg++) {
			runTo(ability, leg * 0.05);
			assertEquals(leg, this.tornado.goals.size(), "an order at once when the one before is over");
			final float[] goal = this.tornado.goals.get(leg - 1);
			farthest = Math.max(farthest, Math.hypot(goal[0] - X, goal[1] - Y));
			TestObjects.set(this.tornado, "x", goal[0]);
			TestObjects.set(this.tornado, "y", goal[1]);
		}
		assertTrue(farthest <= 1400.1, "farthest " + farthest);
		assertTrue(farthest > 1200, "farthest " + farthest);
	}

	@Test
	void theGoalStaysOnTheMap() {
		TestObjects.set(this.simulation, "playableMapArea", new Rectangle(X - 300, Y - 200, 700, 500));
		final CAbilityTornadoWander ability = wanderAbility();
		ability.onAdd(this.simulation, this.tornado);
		runTo(ability, 5);
		assertEquals(100, this.tornado.goals.size());
		for (final float[] goal : this.tornado.goals) {
			assertTrue((goal[0] >= (X - 300)) && (goal[0] <= (X + 400)), "x " + goal[0]);
			assertTrue((goal[1] >= (Y - 200)) && (goal[1] <= (Y + 300)), "y " + goal[1]);
		}
	}

	@Test
	void aTornadoOutsideItsAreaTurnsBackAtTheNextCheck() {
		final CAbilityTornadoWander ability = wanderAbility();
		ability.onAdd(this.simulation, this.tornado);
		runTo(ability, 0.05);
		TestObjects.set(TestObjects.get(this.tornado, "orders"), "currentBehavior",
				TestObjects.get(this.tornado, "moveBehavior"));
		TestObjects.set(this.tornado, "x", X + 1490);
		runTo(ability, 2.05);
		assertEquals(1, this.tornado.goals.size());
		TestObjects.set(this.tornado, "x", X + 1510);
		runTo(ability, 4);
		assertEquals(1, this.tornado.goals.size());
		runTo(ability, 4.05);
		assertEquals(2, this.tornado.goals.size());
		final float[] goal = this.tornado.goals.get(1);
		assertTrue(Math.hypot(goal[0] - X, goal[1] - Y) <= 1400.1);
	}

	@Test
	void aTornadoWithoutAnAreaFinishesItsLegs() {
		final CAbilityTornadoWander ability = wanderAbility();
		ability.setAreaOfEffect(0);
		ability.onAdd(this.simulation, this.tornado);
		runTo(ability, 0.05);
		TestObjects.set(TestObjects.get(this.tornado, "orders"), "currentBehavior",
				TestObjects.get(this.tornado, "moveBehavior"));
		TestObjects.set(this.tornado, "x", X + 1490);
		runTo(ability, 10);
		assertEquals(1, this.tornado.goals.size());
	}

	private static class TestSimulation extends CSimulation {
		private CUnit created;

		private TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		public CUnit createUnitSimple(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			return this.created;
		}
	}

	/** Notes the damage it takes and the places it is sent to. */
	private static class TestUnit extends CUnit {
		private String name;
		private boolean building;
		private TornadoTest test;
		private List<float[]> goals;

		private TestUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public boolean isBuilding() {
			return this.building;
		}

		@Override
		public boolean order(final CSimulation game, final int orderId, final AbilityTarget target) {
			assertEquals(OrderIds.move, orderId);
			this.goals.add(new float[] { target.getX(), target.getY() });
			return true;
		}

		@Override
		public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
				final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed,
				final AbilityTargetCheckReceiver<CWidget> receiver) {
			return true;
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage) {
			this.test.hits.add(this.test.seconds() + " " + this.name + " "
					+ String.format(Locale.ROOT, "%.0f", damage));
			this.test.sources.add(source);
			return damage;
		}
	}
}
