package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityForkedLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * Whom the cone of Forked Lightning hits besides the main target: the allies of its owner only around a main
 * target that is an ally of another player, the own units whenever the target list allows them.
 */
class ForkedLightningSidesTest {
	private static final int OWN = 0;
	private static final int ALLY = 1;
	private static final int ENEMY = 2;
	private static final float CASTER_X = 500f;
	private static final float CASTER_Y = 1000f;

	private final List<CUnit> hits = new ArrayList<>();
	private CWorldCollision collision;
	private CSimulation simulation;
	private CUnit caster;

	@BeforeEach
	void setUp() {
		final CPlayer casterOwner = TestObjects.allocate(CPlayer.class);
		TestObjects.set(casterOwner, "alliances", new EnumSet[] { EnumSet.of(CAllianceType.PASSIVE),
				EnumSet.of(CAllianceType.PASSIVE), EnumSet.noneOf(CAllianceType.class) });
		this.collision = new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f);
		this.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.simulation, "players", Arrays.asList(casterOwner, null, null));
		TestObjects.set(this.simulation, "worldCollision", this.collision);
		TestObjects.set(this.simulation, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, arguments) -> null));
		// Outside the collision, so that only the units of each test are in the cone.
		this.caster = unit(OWN, CASTER_X, CASTER_Y);
	}

	private void cast(final CUnit target, final int maximumTargets) {
		final CAbilityForkedLightning ability = new CAbilityForkedLightning(1, War3ID.fromString("ACfl"));
		TestObjects.set(ability, "damage", 100f);
		TestObjects.set(ability, "maximumTargets", maximumTargets);
		TestObjects.set(ability, "distance", 600f);
		TestObjects.set(ability, "finalArea", 200f);
		TestObjects.set(ability, "areaOfEffect", 100f);
		ability.doEffect(this.simulation, this.caster, target);
	}

	private CUnit unit(final int owner, final float x, final float y) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final HitUnit unit = TestObjects.allocate(HitUnit.class);
		unit.hits = this.hits;
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		for (final String part : new String[] { "Placement", "Death", "Movement" }) {
			TestObjects.set(unit, part.toLowerCase(Locale.ROOT), newState("CUnit" + part + "State"));
		}
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "playerIndex", owner);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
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

	private CUnit inCone(final int owner, final float forward, final float side) {
		final CUnit unit = unit(owner, CASTER_X + forward, CASTER_Y + side);
		this.collision.addUnit(unit);
		return unit;
	}

	@Test
	void anEnemyMainTargetSparesTheAllies() {
		final CUnit main = inCone(ENEMY, 300, 0);
		inCone(ALLY, 100, 20);
		final CUnit own = inCone(OWN, 150, 20);
		final CUnit enemy = inCone(ENEMY, 200, -20);
		cast(main, 10);
		assertEquals(Arrays.asList(main, own, enemy), this.hits);
	}

	@Test
	void anAllyOfAnotherPlayerAsMainTargetLetsTheConeHitTheAllies() {
		final CUnit main = inCone(ALLY, 300, 0);
		final CUnit ally = inCone(ALLY, 100, 20);
		final CUnit own = inCone(OWN, 150, 20);
		final CUnit enemy = inCone(ENEMY, 200, -20);
		cast(main, 10);
		assertEquals(Arrays.asList(main, ally, own, enemy), this.hits);
	}

	@Test
	void aMainTargetOfTheCastersOwnPlayerSparesTheOtherAllies() {
		final CUnit main = inCone(OWN, 300, 0);
		inCone(ALLY, 100, 20);
		final CUnit own = inCone(OWN, 150, 20);
		final CUnit enemy = inCone(ENEMY, 200, -20);
		cast(main, 10);
		assertEquals(Arrays.asList(main, own, enemy), this.hits);
	}

	@Test
	void aTargetListWithoutOwnUnitsSparesThemForEveryMainTarget() {
		for (final int owner : new int[] { ENEMY, ALLY, OWN }) {
			this.hits.clear();
			setUp();
			refuseAreaTarget(this.caster);
			this.collision.addUnit(this.caster);
			final CUnit main = inCone(owner, 300, 0);
			refuseAreaTarget(inCone(OWN, 150, 20));
			final CUnit enemy = inCone(ENEMY, 200, -20);
			cast(main, 10);
			assertEquals(Arrays.asList(main, enemy), this.hits, "owner " + owner);
		}
	}

	@Test
	void theCasterIsHitForEveryMainTargetWhenTheTargetListAllowsIt() {
		for (final int owner : new int[] { ENEMY, ALLY, OWN }) {
			this.hits.clear();
			setUp();
			this.collision.addUnit(this.caster);
			final CUnit main = inCone(owner, 300, 0);
			cast(main, 10);
			assertEquals(Arrays.asList(main, this.caster), this.hits, "owner " + owner);
		}
	}

	@Test
	void ownUnitsTakePlacesInTheLimitByTheirDistance() {
		final CUnit main = inCone(ENEMY, 400, 0);
		inCone(ENEMY, 300, 20);
		final CUnit second = inCone(ENEMY, 200, -20);
		final CUnit own = inCone(OWN, 100, 20);
		cast(main, 3);
		assertEquals(Arrays.asList(main, own, second), this.hits);
	}

	@Test
	void aCasterThatAimsAtItselfSparesTheOtherAllies() {
		this.collision.addUnit(this.caster);
		inCone(ALLY, 100, 20);
		final CUnit own = inCone(OWN, 150, 20);
		final CUnit enemy = inCone(ENEMY, 200, -20);
		cast(this.caster, 10);
		assertEquals(Arrays.asList(this.caster, own, enemy), this.hits);
	}

	@Test
	void theMainTargetCountsTowardTheLimitForEveryOwner() {
		for (final int owner : new int[] { ENEMY, ALLY, OWN }) {
			this.hits.clear();
			setUp();
			final CUnit main = inCone(owner, 400, 0);
			inCone(ENEMY, 300, 20);
			final CUnit second = inCone(ENEMY, 200, -20);
			final CUnit first = inCone(ENEMY, 100, 20);
			cast(main, 3);
			assertEquals(Arrays.asList(main, first, second), this.hits, "owner " + owner);
		}
	}

	@Test
	void sparedAlliesTakeNoPlaceInTheLimit() {
		final CUnit main = inCone(OWN, 400, 0);
		inCone(ALLY, 50, 0);
		inCone(ALLY, 80, 0);
		final CUnit first = inCone(ENEMY, 100, 20);
		final CUnit second = inCone(ENEMY, 200, -20);
		cast(main, 3);
		assertEquals(Arrays.asList(main, first, second), this.hits);
	}

	private static void refuseAreaTarget(final CUnit unit) {
		((HitUnit) unit).refusesAreaTarget = true;
	}

	/** Notes the hits it takes; the target list allows it unless a test says otherwise. */
	private static class HitUnit extends CUnit {
		private List<CUnit> hits;
		private boolean refusesAreaTarget;

		private HitUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
				final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed,
				final AbilityTargetCheckReceiver<CWidget> receiver) {
			return !this.refusesAreaTarget;
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage) {
			this.hits.add(this);
			return damage;
		}
	}
}
