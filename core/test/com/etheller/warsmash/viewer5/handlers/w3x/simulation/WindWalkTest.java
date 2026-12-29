package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderDupe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectileMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** What a unit does that is hit after it cast Wind Walk, run from the engine's own ability file. */
class WindWalkTest {
	private static final War3ID WIND_WALK = War3ID.fromString("AOwk");
	private static final float X = 2000;
	private static final float Y = 2500;

	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private CSimulation game;
	private CUnit caster;
	private CUnit enemy;
	private AbilityBuilderAbility windWalk;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		this.game = this.world.game;
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "spellEffectListeners", new ArrayList<>());
		TestObjects.set(this.game, "projectiles", new ArrayList<>());
		TestObjects.set(this.game, "newProjectiles", new ArrayList<>());
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToUnit", new HashMap<Integer, CUnit>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		this.caster = soldier(CUnitTargetChoiceTest.OWN, X, Y);
		TestObjects.set(this.caster.getUnitType(), "canFlee", true);
		this.enemy = soldier(CUnitTargetChoiceTest.ENEMY, X - 90, Y);

		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 0, 0, 5, 20, 20, List.of(War3ID.fromString("BOwk")),
				Collections.<War3ID>emptyList(), 0, List.of("0.6", "0.1", "40", "1", "0", "0", "0", "0", "0"),
				War3ID.NONE, Collections.emptyList());
		this.windWalk = (AbilityBuilderAbility) new CAbilityTypeAbilityBuilder(WIND_WALK, WIND_WALK,
				new Element("AOwk", new DataTable(null)), Collections.singletonList(level), configuration())
				.createAbility(500);
		this.caster.add(this.game, (CAbility) this.windWalk);
		this.windWalk.setLevel(this.game, this.caster, 1);
		// it looks for nobody until it is ordered or hit
		this.caster.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
		steps(1);
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			if (result.isInterface()) {
				return silent(result);
			}
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private static AbilityBuilderConfiguration configuration() throws IOException {
		try (Reader reader = Files.newBufferedReader(Path.of("assets/abilityBehaviors/orcHeroActives.json"))) {
			for (final AbilityBuilderParser parser : AbilityBuilderGsonBuilder.create()
					.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
				for (final AbilityBuilderDupe dupe : parser.getIds()) {
					if ("AOwk".equals(dupe.getId())) {
						return new AbilityBuilderConfiguration(parser, dupe);
					}
				}
			}
		}
		throw new IllegalStateException();
	}

	private CUnit soldier(final int owner, final float x, final float y) {
		final CUnit unit = this.world.unitAt(owner, x, y, CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(90, EnumSet.of(CTargetType.GROUND)), true);
		handles().put(unit.getHandleId(), unit);
		return unit;
	}

	@SuppressWarnings("unchecked")
	private Map<Integer, CUnit> handles() {
		return (Map<Integer, CUnit>) TestObjects.get(this.game, "handleIdToUnit");
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			CUnitUpdate.update(this.caster, this.game);
			for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
				if (processor != null) {
					processor.update(this.game);
				}
			}
		}
	}

	private void cast() {
		this.caster.order(this.game, new COrderNoTarget(0, this.windWalk.getHandleId(),
				((AbilityBuilderActiveAbility) this.windWalk).getBaseOrderId(), false), false);
		assertFalse(this.caster.isAttackingByItself(), "the fade has begun");
	}

	private void hit() {
		this.caster.queueAttackBack(this.game, this.enemy, true, false);
		steps(1);
	}

	private void assertRuns(final String what) {
		assertEquals(OrderIds.attack, this.caster.getCurrentOrderId(), what);
		final float x = this.caster.getX();
		steps(10);
		assertTrue(this.caster.getX() > (x + 50), what + ": at " + this.caster.getX());
		assertEquals(OrderIds.attack, this.caster.getCurrentOrderId(), what);
		steps(40);
		assertEquals(0, this.caster.getCurrentOrderId(), what + ", at the end of the run");
	}

	private void assertStands(final String what) {
		final float x = this.caster.getX();
		assertEquals(0, this.caster.getCurrentOrderId(), what);
		steps(10);
		assertEquals(x, this.caster.getX(), what);
	}

	@Test
	void aUnitTakenFromAnOrderedAttackRunsUnderAnAttackOrder() {
		this.caster.order(this.game, OrderIds.attack, this.enemy);
		steps(2);
		cast();
		assertEquals(OrderIds.stop, this.caster.getCurrentOrderId());
		hit();
		assertRuns("ordered attack");
	}

	@Test
	void aUnitTakenFromAWalkRunsUnderAnAttackOrder() {
		this.caster.order(this.game, OrderIds.move, new AbilityPointTarget(X, Y + 1000));
		steps(2);
		cast();
		hit();
		assertRuns("walk");
	}

	@Test
	void aHeroHitUnderItRunsNoFartherThanAnyOtherUnit() {
		this.caster.getAbilities().add(TestObjects.allocate(CAbilityHero.class));
		assertNotNull(this.caster.getHeroData());
		this.caster.order(this.game, OrderIds.attack, this.enemy);
		steps(2);
		cast();
		hit();
		final float x = this.caster.getX();
		steps(200);
		assertEquals(0, this.caster.getCurrentOrderId());
		assertEquals(x + 300, this.caster.getX(), 40);
	}

	@Test
	void aHeroHitUnderItWithoutAnOrderRunsToo() {
		this.caster.getAbilities().add(TestObjects.allocate(CAbilityHero.class));
		cast();
		hit();
		final float x = this.caster.getX();
		steps(200);
		assertEquals(x + 285, this.caster.getX(), 20);
	}

	@Test
	void aUnitTakenFromAFightOfItsOwnStands() {
		hit();
		assertTrue(this.caster.isInFightOfItsOwn());
		cast();
		steps(20);
		hit();
		assertStands("own fight");
		// the next order takes it out of that fight
		this.caster.order(this.game, OrderIds.move, new AbilityPointTarget(X, Y + 50));
		steps(30);
		hit();
		assertRuns("after a new order");
	}

	@Test
	void aUnitThatFightsOnTheWayOfAnAttackMoveStands() {
		this.caster.order(this.game, OrderIds.attack, new AbilityPointTarget(X, Y + 1000));
		CUnitTargetChoiceTest.attack(this.game, this.caster, this.enemy);
		assertTrue(this.caster.isInFightOfItsOwn());
		cast();
		hit();
		assertStands("attack-move");
	}

	@Test
	void whatAnEarlierWindWalkNotedEndsWithIt() {
		hit();
		cast();
		steps(1);
		assertTrue(this.caster.aggro.castInOwnFight);
		this.enemy.setHidden(true);
		steps(20 * 25);
		assertTrue(this.caster.isAttackingByItself());
		assertFalse(this.caster.aggro.castInOwnFight);
	}

	private CAttackProjectileMissile missile(final CUnit at) {
		final CUnitAttackMissile attack = new CUnitAttackMissile(0.5f, 0.5f, CAttackType.PIERCE, 1.5f, 100, 1, 1, 0, 600,
				250f, true, EnumSet.of(CTargetType.GROUND), "", CWeaponType.MISSILE, EnumSet.noneOf(SecondaryTag.class),
				0f, "", true, 900);
		final CAttackProjectileMissile missile = new CAttackProjectileMissile(X - 500, Y, 900, at, this.enemy, 100, attack,
				0, CUnitAttackListener.DO_NOTHING, attack.initialSettings());
		this.game.getProjectiles().add(missile);
		return missile;
	}

	/** Measured (1.29): a shot in the air when the unit goes out of sight does not hit it. */
	@Test
	void aShotInTheAirMissesTheUnitThatGoesOutOfSight() {
		cast();
		final CAttackProjectileMissile shot = missile(this.caster);
		final CAttackProjectileMissile other = missile(this.enemy);
		steps(10);
		assertSame(this.caster, shot.getTarget(), "still seen");
		steps(4);
		assertFalse(this.caster.getInvisLevels() == 0);
		assertTrue(shot.getTarget() instanceof AbilityPointTarget);
		assertSame(this.enemy, other.getTarget());
		final float life = this.caster.getLife();
		TestObjects.set(shot, "x", this.caster.getX());
		TestObjects.set(shot, "y", this.caster.getY());
		assertTrue(shot.update(this.game));
		steps(2);
		assertEquals(life, this.caster.getLife());
	}
}
