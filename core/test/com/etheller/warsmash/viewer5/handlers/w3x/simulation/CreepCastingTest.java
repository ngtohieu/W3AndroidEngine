package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityThunderBolt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityFrostNova;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** Which enemy a creep casts its spells at, and when: creeps of player 1 against units of player 0. */
class CreepCastingTest {
	private static final int CREEPS = 1;
	private static final int ENSNARE_RANGE = 500;
	private static final float HULL = 16;
	private static final int HALF_SECOND = 10;
	private static final int SECOND = 20;

	static final class TestPlayer extends CPlayer {
		int index;

		TestPlayer() {
			super(null, null, null, null);
		}

		@Override
		public boolean hasAlliance(final int otherPlayerIndex, final CAllianceType allianceType) {
			return otherPlayerIndex == this.index;
		}
	}

	static final class TestSimulation extends CSimulation {
		int tick;
		CWorldCollision collision;
		TestPlayer[] owners;
		boolean campaign;

		TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public int getGameTurnTick() {
			return this.tick;
		}

		@Override
		public CWorldCollision getWorldCollision() {
			return this.collision;
		}

		@Override
		public CPlayer getPlayer(final int index) {
			return this.owners[index];
		}

		@Override
		public boolean isNeutralAggressive(final int playerIndex) {
			return !this.campaign && (playerIndex == CREEPS);
		}

		@Override
		public boolean castsCreepSpells(final int playerIndex) {
			return playerIndex == CREEPS;
		}

		@Override
		public boolean isCampaignAiPlayer(final int playerIndex) {
			return this.campaign && (playerIndex == CREEPS);
		}
	}

	static final class TestAttack extends CBehaviorAttack {
		private final CUnit target;

		TestAttack(final CUnit unit, final CUnit target) {
			super(unit);
			this.target = target;
		}

		@Override
		public AbilityTarget getTarget() {
			return this.target;
		}

		@Override
		public boolean isWithinRange(final CSimulation simulation) {
			return true;
		}
	}

	static final class TestUnit extends CUnit {
		final List<String> casts = new ArrayList<>();
		CAbilityHero hero;
		List<CUnitAttack> attacks = new ArrayList<>();
		MovementType movementType = MovementType.FOOT;

		TestUnit(final int handleId, final int playerIndex, final float x, final float y, final CUnitType type) {
			super(handleId, playerIndex, x, y, 100f, War3ID.fromString("hfoo"), 0f, 100f, 100, 0f, 0, 0, 0, 0, type);
		}

		void attack(final TestUnit target) {
			this.orders.currentBehavior = target == null ? null : new TestAttack(this, target);
		}

		@Override
		public boolean isMovementDisabled() {
			return false;
		}

		@Override
		public MovementType getMovementType() {
			return this.movementType;
		}

		@Override
		public CAbilityHero getHeroData() {
			return this.hero;
		}

		@Override
		public List<CUnitAttack> getCurrentAttacks() {
			return this.attacks;
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			return true;
		}

		@Override
		public boolean isInvulnerable() {
			return false;
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target,
				final boolean autoOrder) {
			this.casts.add(simulation.getGameTurnTick() + ":" + ((CUnit) target).getHandleId());
			return true;
		}
	}

	private TestSimulation game;
	private final List<TestUnit> creeps = new ArrayList<>();
	private int nextHandle;

	@BeforeEach
	void setUp() {
		this.game = TestObjects.allocate(TestSimulation.class);
		this.game.collision = new CWorldCollision(new Rectangle(-4096, -4096, 16384, 16384), 64f);
		this.game.owners = new TestPlayer[2];
		for (int i = 0; i < 2; i++) {
			this.game.owners[i] = TestObjects.allocate(TestPlayer.class);
			this.game.owners[i].index = i;
			this.game.owners[i].setLastCreepOpeningCastTick(Integer.MIN_VALUE / 2);
		}
		this.creeps.clear();
		this.nextHandle = 1;
	}

	private TestUnit unit(final int playerIndex, final float x, final float y, final float life) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "collisionSize", HULL);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final TestUnit unit = new TestUnit(this.nextHandle++, playerIndex, x, y, type);
		TestObjects.set(unit, "life", life);
		unit.attacks.add(TestObjects.allocate(CUnitAttackInstant.class));
		this.game.collision.addUnit(unit);
		return unit;
	}

	private TestUnit enemy(final float x, final float y) {
		return unit(0, x, y, 420);
	}

	private TestUnit creep(final float x, final float y, final CAbilitySpellBase spell) {
		final TestUnit creep = unit(CREEPS, x, y, 500);
		spell.setCastRange(ENSNARE_RANGE);
		spell.setTargetsAllowed(EnumSet.of(CTargetType.GROUND));
		creep.getAbilities().add((CAbility) spell);
		this.creeps.add(creep);
		return creep;
	}

	private TestUnit trapper(final float x, final float y) {
		return creep(x, y, new CAbilityEnsnare(100 + this.nextHandle, War3ID.fromString("ANen")));
	}

	private TestUnit firebolter() {
		final CAbilityThunderBolt bolt = new CAbilityThunderBolt(100 + this.nextHandle, War3ID.fromString("ACfb"),
				OrderIds.firebolt);
		TestObjects.set(bolt, "damage", 100f);
		return creep(0, 0, bolt);
	}

	private TestUnit novaCaster() {
		final CAbilityFrostNova nova = new CAbilityFrostNova(100 + this.nextHandle, War3ID.fromString("ACfn"));
		TestObjects.set(nova, "areaDamage", 100f);
		TestObjects.set(nova, "areaOfEffect", 200f);
		return creep(0, 0, nova);
	}

	private void move(final TestUnit unit, final float x, final float y) {
		this.game.collision.removeUnit(unit);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		TestObjects.set(TestObjects.get(unit, "placement"), "collisionRectangle", null);
		this.game.collision.addUnit(unit);
	}

	private void run(final int ticks) {
		for (int i = 0; i < ticks; i++) {
			this.game.tick++;
			for (final TestUnit creep : this.creeps) {
				creep.tryCreepCast(this.game);
			}
		}
	}

	private static int castTick(final TestUnit creep) {
		return Integer.parseInt(creep.casts.get(0).split(":")[0]);
	}

	private static List<Integer> targets(final TestUnit creep) {
		final List<Integer> targets = new ArrayList<>();
		for (final String cast : creep.casts) {
			targets.add(Integer.parseInt(cast.split(":")[1]));
		}
		return targets;
	}

	@Test
	void ensnareComesWithinHalfASecondOfAnEnemyCrossingTheCircle() {
		final TestUnit trapper = trapper(0, 0);
		final TestUnit attacked = enemy(100, 0);
		final TestUnit walker = enemy(0, 1200);
		run(2 * SECOND);
		trapper.attack(attacked);
		run(SECOND);
		move(walker, 0, 700 + HULL + 1);
		run(SECOND);
		assertTrue(trapper.casts.isEmpty(), "outside the circle: " + trapper.casts);
		move(walker, 0, (700 + HULL) - 1);
		final int crossed = this.game.tick;
		run(SECOND);
		assertEquals(List.of(walker.getHandleId()), targets(trapper));
		assertTrue((castTick(trapper) - crossed) <= HALF_SECOND, trapper.casts.toString());
	}

	@Test
	void anEnemyThatStaysInsideIsNotEnsnaredUntilItComesBack() {
		final TestUnit trapper = trapper(0, 0);
		final TestUnit attacked = enemy(100, 0);
		final TestUnit standing = enemy(0, 500);
		run(2 * SECOND);
		trapper.attack(attacked);
		run(10 * SECOND);
		assertTrue(trapper.casts.isEmpty(), trapper.casts.toString());
		move(standing, 0, 900);
		run(SECOND);
		move(standing, 0, 500);
		run(SECOND);
		assertEquals(List.of(standing.getHandleId()), targets(trapper));
	}

	@Test
	void anIdleCreepMissesTheEnemyThatEnters() {
		final TestUnit trapper = trapper(0, 0);
		final TestUnit walker = enemy(0, 1200);
		run(2 * SECOND);
		move(walker, 0, 600);
		run(HALF_SECOND);
		assertTrue(trapper.casts.isEmpty());
		// The fight that begins after it came in does not make up for it.
		trapper.attack(walker);
		run(5 * SECOND);
		assertTrue(trapper.casts.isEmpty(), trapper.casts.toString());
	}

	@Test
	void theCreepsOwnTargetIsEnsnaredWhenItEnters() {
		final TestUnit trapper = trapper(0, 0);
		final TestUnit walker = enemy(0, 1200);
		run(2 * SECOND);
		trapper.attack(walker);
		run(SECOND);
		move(walker, 0, 600);
		run(SECOND);
		assertEquals(List.of(walker.getHandleId()), targets(trapper));
	}

	@Test
	void aCreepWithoutAnAttackNeedsNoTarget() {
		final TestUnit trapper = trapper(0, 0);
		trapper.attacks.clear();
		final TestUnit walker = enemy(0, 1200);
		run(2 * SECOND);
		move(walker, 0, 600);
		run(SECOND);
		assertEquals(List.of(walker.getHandleId()), targets(trapper));
	}

	@Test
	void campsFarApartShareOneSpellASecond() {
		final TestUnit first = trapper(0, 0);
		final TestUnit second = trapper(6000, 0);
		first.attack(enemy(100, 0));
		second.attack(enemy(6100, 0));
		final TestUnit walkerOne = enemy(0, 1200);
		final TestUnit walkerTwo = enemy(6000, 1200);
		run(3 * SECOND);
		first.casts.clear();
		second.casts.clear();
		move(walkerOne, 0, 600);
		run(6);
		move(walkerTwo, 6000, 600);
		run(5 * SECOND);
		assertEquals(1, first.casts.size() + second.casts.size(), first.casts + " " + second.casts);
	}

	@Test
	void twoTrappersOfOneCampCastOnce() {
		final TestUnit first = trapper(0, 0);
		final TestUnit second = trapper(50, 0);
		final TestUnit attacked = enemy(100, 0);
		final TestUnit walker = enemy(0, 1200);
		run(2 * SECOND);
		first.attack(attacked);
		second.attack(attacked);
		run(SECOND);
		move(walker, 0, 600);
		run(5 * SECOND);
		assertEquals(1, first.casts.size() + second.casts.size(), first.casts + " " + second.casts);
	}

	/** Measured on 1.29: a Trapper that is ready never throws its net on a unit another one has netted. */
	@Test
	void anEnemyInANetIsNotEnsnaredAgain() {
		final TestUnit trapper = trapper(0, 0);
		final TestUnit netted = enemy(0, 1200);
		netted.getAbilities().add(new CBuffEnsnare(500, War3ID.fromString("Beng"), 10f, false, 0));
		final TestUnit attacked = enemy(100, 0);
		run(2 * SECOND);
		trapper.attack(attacked);
		run(SECOND);
		move(netted, 0, 600);
		run(SECOND);
		assertTrue(trapper.casts.isEmpty(), trapper.casts.toString());
	}

	@Test
	void anotherSpellOfTheCampHoldsEnsnareBack() {
		final TestUnit bolter = firebolter();
		final TestUnit hero = enemy(100, 0);
		hero.hero = TestObjects.allocate(CAbilityHero.class);
		final TestUnit trapper = trapper(3000, 0);
		trapper.attack(enemy(3100, 0));
		final TestUnit walker = enemy(3000, 1200);
		run(3 * SECOND);
		trapper.casts.clear();
		bolter.attack(hero);
		while (bolter.casts.isEmpty()) {
			run(1);
		}
		move(walker, 3000, 600);
		run(HALF_SECOND);
		assertTrue(trapper.casts.isEmpty(), trapper.casts.toString());
	}

	@Test
	void aTargetStaysTheFirstCastersUntilTheThirdBeat() {
		final TestUnit first = firebolter();
		final TestUnit second = firebolter();
		final TestUnit hero = enemy(100, 0);
		hero.hero = TestObjects.allocate(CAbilityHero.class);
		run(1);
		first.attack(hero);
		while (first.casts.isEmpty()) {
			run(1);
		}
		final int cast = castTick(first);
		first.attack(null);
		second.attack(hero);
		while (second.casts.isEmpty()) {
			run(1);
		}
		final int thirdBeat = ((cast / HALF_SECOND) + 3) * HALF_SECOND;
		assertTrue(castTick(second) >= thirdBeat, "cast at " + cast + " and " + castTick(second));
	}

	@Test
	void fireboltGoesToHeroesAndToItsAttackerWithTheRightLife() {
		assertEquals(1, bolts(300, true, false), "hero");
		assertEquals(1, bolts(200, false, true), "between damage + 50 and damage + 150");
		assertEquals(1, bolts(150, false, true));
		assertEquals(1, bolts(250, false, true));
		assertEquals(0, bolts(149, false, true));
		assertEquals(0, bolts(251, false, true));
		assertEquals(0, bolts(200, false, false), "it attacks another creep");
	}

	private int bolts(final float life, final boolean hero, final boolean attacksCaster) {
		setUp();
		final TestUnit bolter = firebolter();
		final TestUnit friend = unit(CREEPS, 50, 50, 500);
		final TestUnit enemy = unit(0, 100, 0, life);
		if (hero) {
			enemy.hero = TestObjects.allocate(CAbilityHero.class);
		}
		enemy.attack(attacksCaster ? bolter : friend);
		bolter.attack(enemy);
		run(SECOND + HALF_SECOND);
		return bolter.casts.size();
	}

	@Test
	void frostNovaGoesToHeroesAndToGroupsOfThree() {
		assertEquals(1, novas(1, 50, true), "hero");
		assertEquals(0, novas(2, 420, false));
		assertEquals(1, novas(3, 420, false));
		assertEquals(0, novas(3, 99, false), "less life than the damage");
	}

	private int novas(final int enemies, final float life, final boolean hero) {
		setUp();
		final TestUnit caster = novaCaster();
		TestUnit enemy = null;
		for (int i = 0; i < enemies; i++) {
			enemy = unit(0, 100, i * 40, life);
			if (hero) {
				enemy.hero = TestObjects.allocate(CAbilityHero.class);
			}
		}
		caster.attack(enemy);
		run(SECOND + HALF_SECOND);
		return caster.casts.size();
	}

	@Test
	void aCampaignHeroStrikesOnlyEnemiesThatStandTogether() {
		final float edge = 200 + HULL;
		assertEquals(List.of(), campaignCasts(OrderIds.flamestrike, 300), "a lone enemy");
		assertEquals(List.of(3), campaignCasts(OrderIds.flamestrike, 300, (300 + edge) - 1), "two within the area");
		assertEquals(List.of(), campaignCasts(OrderIds.flamestrike, 300, 300 + edge + 1), "the other one outside");
		assertEquals(List.of(4), campaignCasts(OrderIds.flamestrike, 300, -200, 350), "past a lone one that is nearer");
		assertEquals(List.of(2), campaignCasts(OrderIds.shadowstrike, 300), "another spell needs no group");
	}

	/** Whom a hero of a campaign at 0 first casts the spell on, of enemies 2, 3... at these places; he attacks the first. */
	private List<Integer> campaignCasts(final int orderId, final float... enemies) {
		setUp();
		this.game.campaign = true;
		final TestUnit caster = creep(0, 0, new CAbilityThunderBolt(100, War3ID.fromString("AHfs"), orderId) {
			@Override
			public float getUIAreaOfEffect() {
				return 200;
			}
		});
		caster.hero = TestObjects.allocate(CAbilityHero.class);
		TestUnit first = null;
		for (final float x : enemies) {
			final TestUnit enemy = enemy(x, 0);
			first = first == null ? enemy : first;
		}
		caster.attack(first);
		run(SECOND + HALF_SECOND);
		return targets(caster).subList(0, Math.min(caster.casts.size(), 1));
	}

	@Test
	void aFlyingHeroIsEnsnaredOnlyWithLittleLife() {
		assertTrue(netsOnFlyer(299, true) > 0);
		assertEquals(0, netsOnFlyer(300, true));
		assertTrue(netsOnFlyer(420, false) > 0);
	}

	private int netsOnFlyer(final float life, final boolean hero) {
		setUp();
		final TestUnit trapper = trapper(0, 0);
		final TestUnit flyer = unit(0, 200, 0, life);
		flyer.movementType = MovementType.FLY;
		if (hero) {
			flyer.hero = TestObjects.allocate(CAbilityHero.class);
		}
		run(2 * SECOND);
		trapper.attack(flyer);
		run(2 * SECOND);
		return trapper.casts.size();
	}

	@Test
	void aSpellGainedOrLostWhileItWatchesIsNoticed() {
		final TestUnit creep = creep(0, 0, new CAbilityThunderBolt(100, War3ID.fromString("ACfb"), OrderIds.firebolt));
		final CAbility bolt = creep.getAbilities().get(0);
		creep.attacks.clear();
		final TestUnit walker = enemy(0, 1200);
		run(2 * SECOND);
		final CAbilityEnsnare net = new CAbilityEnsnare(101, War3ID.fromString("ANen"));
		net.setCastRange(ENSNARE_RANGE);
		net.setTargetsAllowed(EnumSet.of(CTargetType.GROUND));
		creep.getAbilities().set(0, net);
		run(SECOND);
		move(walker, 0, 600);
		run(SECOND);
		assertEquals(List.of(walker.getHandleId()), targets(creep));
		creep.casts.clear();
		creep.getAbilities().set(0, bolt);
		move(walker, 0, 1200);
		run(2 * SECOND);
		move(walker, 0, 600);
		run(2 * SECOND);
		assertTrue(creep.casts.isEmpty(), creep.casts.toString());
	}
}
