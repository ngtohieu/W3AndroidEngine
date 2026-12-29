package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Who of a computer player goes where when its town is hit, and how its captains keep time. */
class TownDefenseTest {
	private static final int COMPUTER = 0;
	private static final int ENEMY = 1;
	private static final int ALLY = 2;
	private static final int NEUTRAL_HOSTILE = 12;
	private static final float HOME = 2000;

	private CSimulation game;
	private final List<CUnit> units = new ArrayList<>();
	private AIController ai;
	private AIController ally;
	private int nextHandleId = 1;

	private static CBehavior behavior(final CBehaviorCategory category) {
		return (CBehavior) Proxy.newProxyInstance(CBehavior.class.getClassLoader(), new Class<?>[] { CBehavior.class },
				(proxy, method, args) -> method.getReturnType() == CBehaviorCategory.class ? category : null);
	}

	/** Notes the attack-moves and AI moves it is given as "x,y", and is under way from then on. */
	private static final class TownUnit extends CUnit {
		final List<String> orders = new ArrayList<>();
		CBehavior behavior;
		COrder order;
		boolean seen = true;
		boolean heldFast;

		TownUnit(final int handleId, final int owner, final float x, final float y, final float life,
				final CUnitType type) {
			super(handleId, owner, x, y, life, War3ID.fromString("hfoo"), 0, 0, 1000, 0, 0, 0, 0, 0, type);
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
			this.orders.add((orderId == OrderIds.attack ? "attack " : "move ") + (int) target.getX() + ","
					+ (int) target.getY());
			this.behavior = behavior(CBehaviorCategory.MOVEMENT);
			this.order = new COrderTargetPoint(0, 0, orderId, new AbilityPointTarget(target.getX(), target.getY()), false);
			return true;
		}

		@Override
		public boolean isVisible(final CSimulation simulation, final int toPlayerIndex) {
			return this.seen;
		}

		@Override
		public boolean isMovementDisabled() {
			return this.heldFast || ((getMoveBehavior() != null) && super.isMovementDisabled());
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed) {
			return true;
		}

		@Override
		public CBehavior getCurrentBehavior() {
			return this.behavior;
		}

		@Override
		public COrder getCurrentOrder() {
			return this.order;
		}

		@Override
		public void beginBehavior(final CSimulation simulation, final CBehavior next, final boolean interrupted) {
			this.behavior = next;
		}

		void arrive() {
			this.behavior = null;
			this.order = null;
		}
	}

	@BeforeEach
	void setUp() throws IOException {
		final DataTable constants = new DataTable(StringBundle.EMPTY);
		constants.readTXT(new ByteArrayInputStream(
				"[Misc]\nCallForHelp=600\nAICallForHelp=900\n".getBytes(StandardCharsets.UTF_8)), true);
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "gameplayConstants", new CGameplayConstants(constants));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 8192, 8192), 64f));
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		try {
			final Constructor<?> casting = Class
					.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CComputerCasting")
					.getDeclaredConstructor();
			casting.setAccessible(true);
			TestObjects.set(this.game, "computerCasting", casting.newInstance());
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = 256;
		wpm.getSize()[1] = 256;
		wpm.setPathing(new short[256 * 256]);
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		final GameDataConstants gameData = TestObjects.allocate(GameDataConstants.class);
		TestObjects.set(gameData, "maxPlayers", 16);
		TestObjects.set(this.game, "gameData", gameData);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[16];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = (i == j) || ((i + j) == ALLY) && (i != ENEMY) ? EnumSet.of(CAllianceType.PASSIVE)
						: EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "id", i);
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "mapControl", (i == ENEMY) ? CMapControl.USER : CMapControl.COMPUTER);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		this.ai = script(COMPUTER);
		this.ally = script(ALLY);
	}

	private AIController script(final int player) {
		final AIController controller = new AIController(this.game, null, player);
		controller.unitsSeen = true;
		controller.gatheringStopped = true;
		controller.towns.add(new AITown(0, HOME, HOME, null));
		controller.attackCaptain.setHome(HOME, HOME);
		controller.defenseCaptain.setHome(HOME, HOME);
		final JassAIEnvironment environment = TestObjects.allocate(JassAIEnvironment.class);
		TestObjects.set(environment, "controller", controller);
		TestObjects.set(this.game.getPlayer(player), "aiScript", environment);
		return controller;
	}

	private TownUnit unit(final int owner, final float x, final float y, final float life, final int level,
			final boolean building, final CUnitClassification... classifications) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", building ? MovementType.DISABLED : MovementType.FOOT);
		TestObjects.set(type, "building", building);
		TestObjects.set(type, "level", level);
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		final EnumSet<CUnitClassification> set = EnumSet.noneOf(CUnitClassification.class);
		set.addAll(Arrays.asList(classifications));
		TestObjects.set(type, "classifications", set);
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		final CUnitAttackNormal attack = TestObjects.allocate(CUnitAttackNormal.class);
		TestObjects.set(attack, "targetsAllowed", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "attacks", Collections.singletonList(attack));
		final TownUnit unit = new TownUnit(this.nextHandleId++, owner, x, y, life, type);
		TestObjects.set(unit, "unitSpecificCurrentAttacks", Collections.<CUnitAttack>singletonList(attack));
		this.game.getWorldCollision().addUnit(unit);
		this.units.add(unit);
		return unit;
	}

	private TownUnit building(final float x, final float life) {
		return unit(COMPUTER, x, HOME, life, 0, true);
	}

	private TownUnit enemy(final float x, final int level) {
		return unit(ENEMY, x, HOME, 1000, level, false);
	}

	private TownUnit hero(final float x, final int level) {
		return makeHero(enemy(x, 0), level);
	}

	private static TownUnit makeHero(final TownUnit hero, final int level) {
		final CAbilityHero data = TestObjects.allocate(CAbilityHero.class);
		TestObjects.set(data, "heroLevel", level);
		@SuppressWarnings("unchecked")
		final List<Object> abilities = (List<Object>) TestObjects.get(hero, "abilities");
		abilities.add(data);
		return hero;
	}

	private List<TownUnit> group(final AIController controller, final AICaptain captain, final int size, final float x) {
		final List<TownUnit> group = new ArrayList<>();
		for (int i = 0; i < size; i++) {
			final TownUnit unit = unit(controller.playerIndex, x + (i * 40), HOME - 300, 1000, 2, false);
			captain.addMember(unit);
			controller.guardPositions.put(unit, new float[] { unit.getX(), unit.getY() });
			controller.gatherOrdered.add(unit);
			group.add(unit);
		}
		return group;
	}

	/** A hit as far as calling for help goes. */
	private void hit(final CUnit victim, final CUnit attacker) {
		try {
			final Method call = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAggro")
					.getDeclaredMethod("callForHelp", CUnit.class, CSimulation.class, CUnit.class);
			call.setAccessible(true);
			call.invoke(null, victim, this.game, attacker);
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			this.ai.update();
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
		}
	}

	private static void assertSent(final String expected, final List<TownUnit> group) {
		for (final TownUnit unit : group) {
			assertEquals(expected == null ? Collections.emptyList() : Collections.singletonList(expected), unit.orders);
		}
	}

	private void assertAnswer(final TownUnit victim, final TownUnit attacker, final boolean attackGroup) {
		final List<TownUnit> defenders = group(this.ai, this.ai.defenseCaptain, 3, HOME);
		final List<TownUnit> attackers = group(this.ai, this.ai.attackCaptain, 3, HOME);
		final String place = "attack " + (int) attacker.getX() + "," + (int) attacker.getY();
		hit(victim, attacker);
		steps(1);
		assertSent(place, defenders);
		assertSent(attackGroup ? place : null, attackers);
		assertTrue(this.ai.isTownThreatened());
	}

	@Test
	void aHitOnABuildingInFairShapeBringsTheDefendersOnly() {
		assertAnswer(building(3000, 610), enemy(3300, 2), false);
	}

	@Test
	void aHitOnABadlyDamagedBuildingBringsTheAttackGroupToo() {
		assertAnswer(building(3000, 590), enemy(3300, 2), true);
	}

	@Test
	void aHitOnAWorkerNeverBringsTheAttackGroup() {
		final TownUnit attacker = enemy(3300, 4);
		for (int i = 1; i < 10; i++) {
			enemy(3300 + (i * 40), 4);
		}
		assertAnswer(unit(COMPUTER, 3000, HOME, 500, 1, false, CUnitClassification.PEON), attacker, false);
	}

	@Test
	void enemiesOfEightLevelsAreNotSerious() {
		final TownUnit attacker = enemy(3300, 4);
		enemy(3400, 4);
		assertAnswer(building(3000, 1000), attacker, false);
	}

	@Test
	void enemiesOfNineLevelsAreSerious() {
		final TownUnit attacker = enemy(3300, 4);
		enemy(3400, 5);
		assertAnswer(building(3000, 1000), attacker, true);
	}

	@Test
	void enemiesFarFromTheAttackerDoNotCount() {
		final TownUnit attacker = enemy(3300, 4);
		enemy(4600, 5);
		assertAnswer(building(3000, 1000), attacker, false);
	}

	@Test
	void aHeroCountsFourAndHalfHisLevel() {
		for (final int[] row : new int[][] { { 9, 0, 0 }, { 10, 0, 1 }, { 1, 4, 0 }, { 1, 5, 1 } }) {
			final TownUnit hero = hero(3300, row[0]);
			enemy(3400, row[1]);
			assertAnswer(building(3000, 1000), hero, row[2] == 1);
			for (final CUnit unit : this.units) {
				this.game.getWorldCollision().removeUnit(unit);
			}
			this.units.clear();
			this.ai = script(COMPUTER);
		}
	}

	@Test
	void theSecondAttackerIsLookedAtOnlyAfterTheNextPulse() {
		final List<TownUnit> defenders = group(this.ai, this.ai.defenseCaptain, 3, HOME);
		final TownUnit farm = building(3000, 1000);
		final TownUnit first = enemy(3600, 2);
		final TownUnit second = enemy(3300, 2);
		steps(1);
		hit(farm, first);
		steps(6);
		assertSent("attack 3600,2000", defenders);
		hit(unit(COMPUTER, 3050, HOME, 1000, 0, true), second);
		steps(1);
		assertSent("attack 3600,2000", defenders);
		steps(32);
		hit(farm, second);
		steps(1);
		for (final TownUnit unit : defenders) {
			assertEquals(Arrays.asList("attack 3600,2000", "attack 3300,2000"), unit.orders);
		}
	}

	@Test
	void anAttackerFartherOffThanTheThreatIsIgnored() {
		final List<TownUnit> defenders = group(this.ai, this.ai.defenseCaptain, 3, HOME);
		hit(building(3000, 1000), enemy(3300, 2));
		steps(41);
		hit(building(3100, 1000), enemy(3600, 2));
		steps(1);
		assertSent("attack 3300,2000", defenders);
	}

	@Test
	void aHeroIsTheThreatBeforeOtherUnits() {
		final List<TownUnit> defenders = group(this.ai, this.ai.defenseCaptain, 3, HOME);
		final TownUnit farm = building(3000, 1000);
		hit(farm, enemy(3600, 2));
		steps(41);
		hit(farm, hero(3500, 1));
		steps(40);
		hit(farm, enemy(3300, 2));
		steps(1);
		for (final TownUnit unit : defenders) {
			assertEquals(Arrays.asList("attack 3600,2000", "attack 3500,2000"), unit.orders);
		}
	}

	@Test
	void aComputersUnitCallsEveryHalfSecondOthersEveryThreeSeconds() {
		for (final int[] row : new int[][] { { COMPUTER, 10 }, { ENEMY, 60 } }) {
			final TownUnit victim = unit(row[0], 3000, HOME, 1000, 1, false);
			final TownUnit attacker = unit(row[0] == COMPUTER ? ENEMY : COMPUTER, 3300, HOME, 1000, 1, false);
			hit(victim, attacker);
			assertEquals(100 + row[1], TestObjects.get(TestObjects.get(victim, "aggro"), "nextCallForHelpTick"));
		}
	}

	/** Where a defender goes for an enemy that hits nobody, the attack group being at home. */
	private List<String> defenderSeeing(final int owner, final float x, final int level, final boolean attackGroup) {
		building(HOME, 1000);
		final CUnit hall = this.units.get(this.units.size() - 1);
		this.ai.towns.get(0).setHall(hall);
		final List<TownUnit> defenders = group(this.ai, this.ai.defenseCaptain, 1, HOME);
		final List<TownUnit> attackers = group(this.ai, this.ai.attackCaptain, 3, HOME);
		unit(owner, HOME + x, HOME, 1000, level, false);
		AIDefense.updateDefense(this.ai);
		this.ai.ticks += 60;
		AIDefense.updateDefense(this.ai);
		for (final TownUnit unit : attackers) {
			assertEquals(attackGroup, !unit.orders.isEmpty());
		}
		return defenders.get(0).orders;
	}

	@Test
	void aPeacefulEnemyInSightIsNoticedUpToTheMeasuredDistance() {
		assertEquals(Arrays.asList("attack 2380,2000"), defenderSeeing(ENEMY, 760, 2, false));
		setUpAgain();
		assertEquals(Arrays.asList("attack 2400,2000"), defenderSeeing(ENEMY, 800, 2, false));
		setUpAgain();
		assertEquals(Collections.emptyList(), defenderSeeing(ENEMY, 850, 2, false));
		setUpAgain();
		assertEquals(Collections.emptyList(), defenderSeeing(NEUTRAL_HOSTILE, 640, 3, false), "an idle creep");
	}

	/** Steps from the enemy's coming into view, so many steps after the last look, until the defender sets out. */
	private int answerAfter(final float away, final int before) {
		setUpAgain();
		final TownUnit hall = unit(COMPUTER, HOME, HOME, 1000, 0, true, CUnitClassification.TOWNHALL);
		this.ai.towns.get(0).setHall(hall);
		final TownUnit defender = group(this.ai, this.ai.defenseCaptain, 1, HOME).get(0);
		steps(before);
		unit(ENEMY, HOME + away, HOME, 1000, 2, false);
		int steps = 0;
		while (defender.orders.isEmpty()) {
			assertTrue(steps < 200);
			steps(1);
			steps++;
		}
		return steps;
	}

	@Test
	void anEnemyInTheTownIsAnsweredWithinHalfASecondAndOneAtTheLimitOfSightAfterThreeToFiveSeconds() {
		for (int before = 1; before <= 20; before++) {
			for (final float away : new float[] { 394, 600, 800 }) {
				final int steps = answerAfter(away, before);
				assertTrue(steps <= 10, away + " away: " + steps + " steps");
			}
			final int steps = answerAfter(815, before);
			assertTrue((steps >= 60) && (steps <= 100), steps + " steps");
		}
	}

	@Test
	void anEnemyThatComesNearerOrDrawsBackIsNotWaitedForAgain() {
		final TownUnit hall = unit(COMPUTER, HOME, HOME, 1000, 0, true, CUnitClassification.TOWNHALL);
		this.ai.towns.get(0).setHall(hall);
		final TownUnit defender = group(this.ai, this.ai.defenseCaptain, 1, HOME).get(0);
		final TownUnit enemy = unit(ENEMY, HOME + 820, HOME, 1000, 2, false);
		steps(20);
		assertTrue(this.ai.isTownThreatened());
		assertEquals(Collections.emptyList(), defender.orders);
		place(enemy, HOME + 480);
		steps(20);
		assertEquals(Arrays.asList("attack 2240,2000"), defender.orders);
		place(enemy, HOME + 820);
		steps(20);
		assertEquals(Arrays.asList("attack 2240,2000", "attack 2410,2000"), defender.orders);
	}

	@Test
	void strongPeacefulEnemiesInSightBringTheAttackGroup() {
		assertEquals(Arrays.asList("attack 2380,2000"), defenderSeeing(ENEMY, 760, 9, true));
	}

	private void setUpAgain() {
		this.units.clear();
		try {
			setUp();
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
	}

	@Test
	void theThreatIsOverOnceTheDefendersStandWithoutAFight() {
		final List<TownUnit> defenders = group(this.ai, this.ai.defenseCaptain, 3, HOME);
		hit(building(3000, 1000), enemy(3300, 2));
		steps(79);
		assertTrue(this.ai.isTownThreatened());
		for (final TownUnit unit : defenders) {
			unit.arrive();
			TestObjects.set(unit, "x", 3300f);
		}
		steps(1);
		assertFalse(this.ai.isTownThreatened());
		for (final TownUnit unit : defenders) {
			assertEquals(2, unit.orders.size());
			assertTrue(unit.orders.get(1).startsWith("move "), unit.orders.toString());
		}
	}

	private List<TownUnit> attackGroupAfterASeriousHit(final int size, final float x) {
		final List<TownUnit> attackers = group(this.ai, this.ai.attackCaptain, size, x);
		hit(building(3000, 500), enemy(3300, 2));
		steps(1);
		return attackers;
	}

	@Test
	void twoUnitsAwayFromHomeDoNotCome() {
		assertSent(null, attackGroupAfterASeriousHit(2, 6000));
	}

	@Test
	void twoUnitsAtHomeCome() {
		assertSent("attack 3300,2000", attackGroupAfterASeriousHit(2, HOME));
	}

	@Test
	void threeUnitsAwayFromHomeCome() {
		assertSent("attack 3300,2000", attackGroupAfterASeriousHit(3, 6000));
	}

	@Test
	void aGroupUnderASuicideOrderDoesNotCome() {
		this.ai.attackCaptain.setGoal(null, 7000, HOME);
		this.ai.suicideTarget = this.game.getPlayer(ENEMY);
		assertSent(null, attackGroupAfterASeriousHit(3, 6000));
	}

	@Test
	void theAttackGroupOfAnAlliedComputerComesInAMeleeGame() {
		final List<TownUnit> allies = group(this.ally, this.ally.attackCaptain, 3, HOME);
		hit(building(3000, 500), enemy(3300, 2));
		steps(1);
		assertSent("attack 3300,2000", allies);
	}

	@Test
	void theAttackGroupOfAnAlliedComputerStaysInACampaign() {
		this.ai.setCampaign(true);
		final List<TownUnit> allies = group(this.ally, this.ally.attackCaptain, 3, HOME);
		hit(building(3000, 500), enemy(3300, 2));
		steps(1);
		assertSent(null, allies);
	}

	@Test
	void aUnitWithoutAPostFarFromTheTownCallsNobody() {
		final List<TownUnit> defenders = group(this.ai, this.ai.defenseCaptain, 3, HOME);
		final TownUnit scout = unit(COMPUTER, 6000, HOME, 1000, 2, false);
		scout.removeGuardPosition();
		hit(scout, enemy(6200, 2));
		steps(1);
		assertSent(null, defenders);
	}

	private void assertHomes(final TownUnit hall, final TownUnit mine, final float defenseX, final float attackX) {
		final AITown town = new AITown(0, HOME, HOME, mine);
		town.setHall(hall);
		this.ai.towns.clear();
		this.ai.towns.add(town);
		this.ai.resetCaptainLocations();
		assertEquals(defenseX, this.ai.defenseCaptain.getHomeX(), 0.1f);
		assertEquals(attackX, this.ai.attackCaptain.getHomeX(), 0.1f);
		assertEquals(HOME, this.ai.defenseCaptain.getHomeY(), 0.1f);
		assertEquals(HOME, this.ai.attackCaptain.getHomeY(), 0.1f);
	}

	@Test
	void theAttackHomeIsAFixedWayBeyondTheHall() {
		TestObjects.set(this.game.getPlayer(COMPUTER), "startLocation", new float[] { 1000, 1000 });
		final TownUnit hall = building(4000, 1000);
		for (final float mineDistance : new float[] { 500, 775, 1500 }) {
			assertHomes(hall, unit(15, 4000 - mineDistance, HOME, 1000, 0, true), 4000 - (mineDistance / 2),
					4300);
		}
		assertHomes(hall, null, 4000, 4000);
		assertHomes(null, unit(15, 3000, HOME, 1000, 0, true), 3000, 3000);
	}

	/** What a guard this far from its post does when the guards are called back. */
	private List<String> calledBack(final float distance, final CBehavior busy, final boolean disarmed) {
		final TownUnit guard = unit(COMPUTER, 3000 + distance, HOME, 1000, 2, false);
		this.ai.guardPositions.put(guard, new float[] { 3000, HOME });
		guard.behavior = busy;
		TestObjects.set(guard, "disableAttacks", disarmed);
		this.ai.returnGuardPosts();
		return guard.orders;
	}

	@Test
	void guardsOffTheirPostsAreCalledBackUnlessTheyFight() {
		assertEquals(Arrays.asList("attack 3000,2000"), calledBack(51, null, false));
		assertEquals(Collections.emptyList(), calledBack(50, null, false));
		assertEquals(Arrays.asList("attack 3000,2000"),
				calledBack(300, behavior(CBehaviorCategory.MOVEMENT), false), "sent away by a script");
		assertEquals(Collections.emptyList(), calledBack(300, TestObjects.allocate(CBehaviorAttack.class), false),
				"in a fight");
		assertEquals(Collections.emptyList(), calledBack(300, null, true), "attack switched off");
	}

	@Test
	void aGroupThatStandsBeforeAGoalOutOfReachGivesItUpAtTheThirdLook() {
		final List<TownUnit> group = group(this.ai, this.ai.attackCaptain, 4, 4000);
		this.ai.attackMoveXY(7000, HOME);
		int ticks = 0;
		while (this.ai.attackCaptain.hasGoal() && (ticks < 400)) {
			steps(1);
			ticks++;
			for (final TownUnit unit : group) {
				// It ends its move where it stands.
				unit.arrive();
			}
		}
		assertTrue((ticks >= 60) && (ticks <= 100), "given up after " + ticks + " steps");
	}

	@Test
	void aGroupOfWhichOneGetsOnKeepsItsGoal() {
		final List<TownUnit> group = group(this.ai, this.ai.attackCaptain, 4, 4000);
		this.ai.attackMoveXY(7000, HOME);
		for (int i = 0; i < 200; i++) {
			steps(1);
			final TownUnit walker = group.get(0);
			TestObjects.set(walker, "x", walker.getX() + 5);
		}
		assertTrue(this.ai.attackCaptain.hasGoal());
	}

	@Test
	void aGroupThatIsWipedOutIsNotStuck() {
		final TownUnit creep = unit(NEUTRAL_HOSTILE, 7000, HOME, 1000, 5, false);
		this.ai.attackMoveKill(creep);
		steps(200);
		assertFalse(this.ai.unreachable.contains(creep));
		assertTrue(this.ai.attackCaptain.hasGoal());
	}

	/** The unit strikes the target, or walks up to it for that. */
	private static void fight(final TownUnit unit, final CUnit target, final boolean walking) {
		final CBehaviorAttack attack = TestObjects.allocate(CBehaviorAttack.class);
		TestObjects.set(attack, "unit", unit);
		TestObjects.set(attack, "target", target);
		TestObjects.set(attack, "unitAttack", unit.getCurrentAttacks().get(0));
		unit.behavior = attack;
		unit.order = new COrderTargetPoint(0, 0, OrderIds.attack, new AbilityPointTarget(target.getX(), target.getY()), false);
		if (walking) {
			final CBehaviorMove walk = TestObjects.allocate(CBehaviorMove.class);
			TestObjects.set(walk, "rangedBehavior", attack);
			unit.behavior = walk;
		}
	}

	private static void place(final CUnit unit, final float x) {
		TestObjects.set(unit, "x", x);
	}

	/** A group on its march, its orders forgotten. */
	private List<TownUnit> marching(final int size) {
		final List<TownUnit> group = group(this.ai, this.ai.attackCaptain, size, HOME);
		this.ai.attackMoveXY(7000, (int) HOME - 300);
		steps(20);
		for (final TownUnit unit : group) {
			assertEquals(OrderIds.AImove, unit.order.getOrderId());
			unit.orders.clear();
		}
		return group;
	}

	@Test
	void aGroupSentHomeWalksPastEverything() {
		final List<TownUnit> group = marching(2);
		this.ai.captainGoHome();
		for (final TownUnit unit : group) {
			assertEquals(OrderIds.move, unit.order.getOrderId());
		}
	}

	@Test
	void theCaptainsLookAtTheirGroupsOnceASecond() {
		final List<TownUnit> group = marching(2);
		fight(group.get(1), enemy(2100, 2), false);
		fight(group.get(0), enemy(900, 2), false);
		place(group.get(0), group.get(1).getX() - 1040);
		steps(20);
		place(group.get(0), group.get(1).getX() - 1060);
		steps(19);
		assertEquals(Collections.emptyList(), group.get(0).orders);
		steps(1);
		assertEquals(Collections.singletonList("move 2040,1700"), group.get(0).orders);
	}

	@Test
	void aMemberDrawnOffIsCalledBackToTheFight() {
		final List<TownUnit> group = marching(2);
		fight(group.get(1), enemy(2100, 2), false);
		fight(group.get(0), enemy(900, 2), false);
		place(group.get(0), group.get(1).getX() - 1040);
		steps(20);
		assertEquals(Collections.emptyList(), group.get(0).orders);
		place(group.get(0), group.get(1).getX() - 1060);
		steps(20);
		assertEquals(Collections.singletonList("move 2040,1700"), group.get(0).orders);
		assertEquals(OrderIds.move, group.get(0).order.getOrderId());
		assertEquals(Collections.emptyList(), group.get(1).orders);
		steps(50);
		assertEquals(1, group.get(0).orders.size());
	}

	@Test
	void aMemberThatStrikesWhatTheGroupFightsIsLeftAlone() {
		final List<TownUnit> group = marching(2);
		final TownUnit enemy = enemy(2100, 2);
		fight(group.get(1), enemy, false);
		fight(group.get(0), enemy, false);
		place(group.get(0), 900);
		steps(10);
		assertEquals(Collections.emptyList(), group.get(0).orders);
	}

	@Test
	void aMemberCalledBackTakesTheGroupsOrderAgainOnceItIsIn() {
		final List<TownUnit> group = marching(12);
		place(group.get(0), 700);
		steps(20);
		assertEquals(OrderIds.move, group.get(0).order.getOrderId());
		place(group.get(0), 1100);
		steps(20);
		assertEquals(OrderIds.move, group.get(0).order.getOrderId());
		place(group.get(0), 1300);
		steps(20);
		assertEquals(OrderIds.AImove, group.get(0).order.getOrderId());
	}

	@Test
	void oneOfTwelveLeftBehindIsCalledTwoBringTheWholeGroupBackIntoFormation() {
		final List<TownUnit> group = marching(12);
		place(group.get(0), 700);
		steps(20);
		assertEquals(OrderIds.move, group.get(0).order.getOrderId());
		for (final TownUnit unit : group.subList(1, 12)) {
			assertEquals(Collections.emptyList(), unit.orders);
		}
		group.get(0).orders.clear();
		place(group.get(1), 700);
		steps(20);
		for (final TownUnit unit : group) {
			assertEquals(1, unit.orders.size());
			assertEquals(OrderIds.AImove, unit.order.getOrderId());
		}
	}

	private static void makeInvulnerable(final CUnit unit) {
		TestObjects.set(TestObjects.get(unit, "invulnerability"), "invulnerable", true);
	}

	private boolean inCombat() {
		return this.ai.isCaptainInCombat(true);
	}

	@Test
	void aGroupIsInCombatFromTheEnemyItGoesForNotFromTheFirstBlow() {
		final List<TownUnit> group = marching(2);
		assertFalse(inCombat());
		fight(group.get(1), enemy(2740, 2), true);
		steps(20);
		assertTrue(inCombat());
		group.get(1).arrive();
		steps(20);
		assertTrue(inCombat());
	}

	@Test
	void anEnemyThatCannotBeFoughtIsNoCombat() {
		marching(2);
		makeInvulnerable(enemy(2300, 2));
		steps(10);
		assertFalse(inCombat());
	}

	@Test
	void theCombatIsOverTheMomentItsOnlyTargetDies() {
		final List<TownUnit> group = marching(2);
		final TownUnit enemy = enemy(2100, 2);
		fight(group.get(0), enemy, false);
		steps(20);
		assertTrue(inCombat());
		TestObjects.set(enemy, "life", 0f);
		assertFalse(inCombat());
	}

	@Test
	void theNextTargetTakesThePlaceOfTheFirst() {
		final List<TownUnit> group = marching(2);
		final TownUnit first = enemy(2100, 2);
		final TownUnit next = enemy(2140, 2);
		fight(group.get(0), first, false);
		fight(group.get(1), next, false);
		steps(20);
		TestObjects.set(first, "life", 0f);
		assertTrue(inCombat());
		TestObjects.set(next, "life", 0f);
		assertFalse(inCombat());
	}

	@Test
	void aTargetThatRunsOffIsGivenUpAfterSixSeconds() {
		final List<TownUnit> group = marching(2);
		final TownUnit enemy = enemy(2940, 2);
		fight(group.get(1), enemy, true);
		steps(20);
		for (final TownUnit unit : group) {
			unit.behavior = behavior(CBehaviorCategory.MOVEMENT);
		}
		for (int i = 0; i < 5; i++) {
			assertTrue(inCombat());
			for (final TownUnit unit : group) {
				place(unit, unit.getX() + ((i % 2) == 0 ? -10 : 10));
			}
			steps(20);
		}
		assertTrue(inCombat());
		steps(20);
		assertFalse(inCombat());
	}

	@Test
	void clearCaptainTargetsEndsTheCombatUntilTheNextLook() {
		final List<TownUnit> group = marching(2);
		fight(group.get(0), enemy(2100, 2), false);
		steps(20);
		this.ai.clearCaptainTargets();
		assertFalse(inCombat());
		steps(20);
		assertTrue(inCombat());
	}

	@Test
	void aGroupOnItsWayHomeIsInNoCombat() {
		final List<TownUnit> group = marching(2);
		fight(group.get(0), enemy(2100, 2), false);
		steps(10);
		for (final TownUnit unit : group) {
			place(unit, 5000);
		}
		this.ai.captainGoHome();
		assertFalse(inCombat());
		fight(group.get(0), enemy(5100, 2), false);
		steps(10);
		assertFalse(inCombat());
	}

	/** Lets the unit look for targets itself within 500 and strike within 100. */
	private void armed(final TownUnit unit) {
		TestObjects.set(unit.getUnitType(), "defaultAcquisitionRange", 500f);
		TestObjects.set(unit.getCurrentAttacks().get(0), "range", 100);
		TestObjects.set(unit, "acquisitionRange", 500f);
		TestObjects.set(unit, "attackBehavior", new CBehaviorAttack(unit));
		TestObjects.set(unit, "moveBehavior", new CBehaviorMove(unit));
		@SuppressWarnings("unchecked")
		final List<Object> abilities = (List<Object>) TestObjects.get(unit, "abilities");
		abilities.add(TestObjects.allocate(CAbilityAttack.class));
	}

	/** A hero 100 beside the way of the groups. */
	private TownUnit heroBeside(final float x) {
		final TownUnit hero = hero(x, 1);
		TestObjects.set(hero, "y", HOME - 200);
		return hero;
	}

	private List<TownUnit> armedGroup() {
		final List<TownUnit> group = marching(1);
		armed(group.get(0));
		return group;
	}

	@Test
	void aUnitSentAtHeroesTakesAHeroBeforeNearerEnemies() {
		TestObjects.set(this.game, "seededRandom", new Random(1));
		final TownUnit unit = armedGroup().get(0);
		final TownUnit nearest = enemy(2100, 2);
		final TownUnit hero = hero(2250, 1);
		unit.autoAcquireAttackTargets(this.game, false);
		assertSame(nearest, AIAttack.targetOf(unit));
		this.ai.setTargetHeroes(true);
		unit.autoAcquireAttackTargets(this.game, false);
		assertSame(hero, AIAttack.targetOf(unit));
		this.ai.attackCaptain.removeMember(unit);
		unit.autoAcquireAttackTargets(this.game, false);
		assertSame(nearest, AIAttack.targetOf(unit));
	}

	@Test
	void aUnitOnItsWayToAnEnemyTurnsToAHeroInReachWithoutAnOrder() {
		final TownUnit unit = armedGroup().get(0);
		final TownUnit walkedTo = enemy(2400, 2);
		final TownUnit hero = heroBeside(1950);
		fight(unit, walkedTo, true);
		steps(20);
		assertSame(walkedTo, AIAttack.targetOf(unit));
		this.ai.setTargetHeroes(true);
		unit.orders.clear();
		steps(20);
		assertSame(hero, AIAttack.targetOf(unit));
		assertEquals(Collections.emptyList(), unit.orders);
	}

	@Test
	void aHeroOutOfReachIsLeftAndAUnitThatStrikesFinishesItsTarget() {
		final TownUnit unit = armedGroup().get(0);
		this.ai.setTargetHeroes(true);
		hero(1400, 1);
		final TownUnit walkedTo = enemy(2400, 2);
		fight(unit, walkedTo, true);
		steps(20);
		assertSame(walkedTo, AIAttack.targetOf(unit));
		heroBeside(1900);
		final TownUnit struck = enemy(2050, 2);
		TestObjects.set(struck, "y", HOME - 300);
		fight(unit, struck, false);
		steps(20);
		assertSame(struck, AIAttack.targetOf(unit));
		assertEquals(Collections.emptyList(), unit.orders);
	}

	private static void life(final CUnit unit, final float life, final int maximumLife) {
		TestObjects.set(unit, "life", life);
		TestObjects.set(TestObjects.get(unit, "stats"), "maximumLife", maximumLife);
	}

	@Test
	void readinessCountsTheLifeLeftWithoutHeroesAndWithTheUnitsLost() {
		final List<TownUnit> group = group(this.ai, this.ai.attackCaptain, 2, HOME);
		life(group.get(0), 420, 420);
		life(group.get(1), 210, 420);
		assertEquals(75, this.ai.getCaptainReadinessHP());
		final TownUnit hero = makeHero(unit(COMPUTER, HOME, HOME, 1000, 0, false), 1);
		life(hero, 10, 1000);
		this.ai.attackCaptain.addMember(hero);
		assertEquals(75, this.ai.getCaptainReadinessHP());
		life(group.get(1), 0, 420);
		// 421 of 421 and 400 for the one that fell
		assertEquals(51, this.ai.getCaptainReadinessHP());
		this.ai.initAssault();
		this.ai.attackCaptain.addMember(group.get(0));
		assertEquals(100, this.ai.getCaptainReadinessHP());
	}

	private boolean retreatsFrom(final float enemyLife, final float ownLife, final boolean enemyHero, final float heroLife) {
		setUpAgain();
		this.ai.setGroupsFlee(true);
		final List<TownUnit> group = marching(2);
		for (final TownUnit unit : group) {
			life(unit, ownLife * 1000, 1000);
		}
		if (heroLife > 0) {
			final TownUnit hero = makeHero(group.get(1), 1);
			life(hero, heroLife * 1000, 1000);
		}
		for (int i = 0; i < 2; i++) {
			life(enemy(2300, 2), enemyLife * 1000, 1000);
		}
		if (enemyHero) {
			hero(2300, 1);
			hero(2300, 1);
		}
		steps(20);
		return this.ai.attackCaptain.isRetreating();
	}

	@Test
	void aGroupThatFleesGivesWayToThreeFifthsMoreLevelsWeighedByLife() {
		assertFalse(retreatsFrom(1, 0.61f, false, 0));
		assertTrue(retreatsFrom(1, 0.6f, false, 0));
		assertFalse(retreatsFrom(0.5f, 0.31f, false, 0));
	}

	@Test
	void aGroupWithFewerHeroesAllBadlyHurtGivesWaySooner() {
		// one soldier of level 2 against two at 40 % of their life: more than 0.6, less than 1.5 of them
		assertFalse(retreatsFrom(0.4f, 1, true, 0.41f));
		assertTrue(retreatsFrom(0.4f, 1, true, 0.4f));
		assertFalse(retreatsFrom(0.4f, 1, false, 0.4f));
		assertFalse(retreatsFrom(0.3f, 1, true, 0.4f));
	}

	/** Whether two soldiers in a fight, or heroes instead, give way once these enemies stand near. */
	private boolean givesWayTo(final boolean inFight, final int heroLevel, final Consumer<TownUnit> foe, final int owner) {
		setUpAgain();
		this.ai.setGroupsFlee(true);
		final List<TownUnit> group = marching(2);
		if (heroLevel > 0) {
			for (final TownUnit unit : group) {
				makeHero(unit, heroLevel);
			}
		}
		if (inFight) {
			fight(group.get(0), unit(NEUTRAL_HOSTILE, 2300, HOME, 1000, 0, false), false);
		}
		for (int i = 0; i < 4; i++) {
			foe.accept(unit(owner, 2900, HOME, 1000, 2, false));
		}
		steps(20);
		return this.ai.attackCaptain.isRetreating();
	}

	@Test
	void aGroupThatFleesGivesWayOnlyInAFight() {
		assertTrue(givesWayTo(true, 0, (foe) -> {
		}, ENEMY));
		assertFalse(givesWayTo(false, 0, (foe) -> {
		}, ENEMY));
	}

	@Test
	void aGroupThatFleesDoesNotCountSleepingCreeps() {
		assertTrue(givesWayTo(true, 0, (foe) -> {
		}, NEUTRAL_HOSTILE));
		assertFalse(givesWayTo(true, 0,
				(foe) -> TestObjects.set(TestObjects.get(foe, "acquisition"), "naturalSleep", TestObjects.allocate(StateModBuff.class)), NEUTRAL_HOSTILE));
	}

	@Test
	void aGroupThatFleesDoesNotCountEnemiesItCannotSee() {
		assertFalse(givesWayTo(true, 0, (foe) -> foe.seen = false, ENEMY));
	}

	@Test
	void aGroupOfHeroesAloneIsWeighedByItsHeroes() {
		// two heroes of level 1 weigh 8, of level 6 14; the enemies 8, or with five levels each 20
		assertFalse(givesWayTo(true, 1, (foe) -> {
		}, ENEMY));
		final Consumer<TownUnit> strong = (foe) -> TestObjects.set(foe.getUnitType(), "level", 5);
		assertTrue(givesWayTo(true, 1, strong, ENEMY));
		assertFalse(givesWayTo(true, 6, strong, ENEMY));
	}

	/** Whether a group whose units stand like this keeps its creep as target, or gives it up for good. */
	private void assertWaits(final String how, final Consumer<TownUnit> hold) {
		setUpAgain();
		final TownUnit creep = unit(NEUTRAL_HOSTILE, 7000, HOME, 1000, 5, false);
		final List<TownUnit> group = group(this.ai, this.ai.attackCaptain, 2, 4000);
		this.ai.attackMoveKill(creep);
		for (int i = 0; i < 200; i++) {
			steps(1);
			for (final TownUnit unit : group) {
				unit.arrive();
			}
			hold.accept(group.get(0));
		}
		assertTrue(this.ai.attackCaptain.hasGoal(), how);
		assertFalse(this.ai.unreachable.contains(creep), how);
		steps(1);
		for (int i = 0; i < 200; i++) {
			TestObjects.set(TestObjects.get(group.get(0), "movement"), "moveDisabled", false);
			((List<?>) TestObjects.get(group.get(0), "stateModBuffs")).clear();
			for (final TownUnit unit : group) {
				unit.arrive();
			}
			steps(1);
		}
		assertTrue(this.ai.unreachable.contains(creep), how + ", over");
	}

	private static void state(final TownUnit unit, final StateModBuffType type) {
		@SuppressWarnings("unchecked")
		final List<Object> states = (List<Object>) TestObjects.get(unit, "stateModBuffs");
		if (states.isEmpty()) {
			states.add(new StateModBuff(type, 1));
		}
	}

	@Test
	void aGroupHeldUpIsNotStuck() {
		assertWaits("channelling", (unit) -> unit.behavior = behavior(CBehaviorCategory.SPELL));
		assertWaits("stunned", (unit) -> state(unit, StateModBuffType.STUN));
		assertWaits("asleep", (unit) -> state(unit, StateModBuffType.SLEEPING));
		assertWaits("rooted", (unit) -> {
			TestObjects.set(unit, "moveBehavior", new CBehaviorMove(unit));
			TestObjects.set(TestObjects.get(unit, "movement"), "moveDisabled", true);
		});
	}

	@Test
	void comparingTwoAttackersUsesTheArraysKeptReady() {
		group(this.ai, this.ai.defenseCaptain, 3, HOME);
		final TownUnit first = enemy(3300, 2);
		final TownUnit nearer = enemy(3200, 2);
		hit(building(3000, 1000), first);
		steps(41);
		final AIWalking spare = this.ai.walkingSpare;
		hit(building(3000, 1000), nearer);
		steps(1);
		assertSame(nearer, this.ai.hitThreat);
		assertNotSame(spare, this.ai.walkingSpare);
		assertSame(TestObjects.get(spare, "distances"), TestObjects.get(this.ai.walkingSpare, "distances"));
	}

	private void assertThere(final float x, final boolean there, final BooleanSupplier question) {
		for (final CUnit unit : this.ai.attackCaptain.getMembers()) {
			TestObjects.set(unit, "x", x);
			TestObjects.set(unit, "y", HOME);
		}
		assertEquals(there, question.getAsBoolean(), "at " + x);
	}

	@Test
	void aGroupIsAtItsHomeOrGoalWithinSevenHundredAndTen() {
		group(this.ai, this.ai.attackCaptain, 2, HOME);
		assertThere(HOME + 710, true, this.ai::isCaptainHome);
		assertThere(HOME + 712, false, this.ai::isCaptainHome);
		this.ai.attackCaptain.setGoal(null, 6000, HOME);
		assertThere(6000 - 710, true, this.ai::isCaptainAtGoal);
		assertThere(6000 - 712, false, this.ai::isCaptainAtGoal);
	}

	@Test
	void aPlaceAsksForItsNextUnitTenSecondsAfterTheLast() {
		final TownUnit first = unit(COMPUTER, 3000, HOME, 1000, 2, false);
		final AIController.AIReplacement place = new AIController.AIReplacement(first);
		this.ai.replacements.add(place);
		TestObjects.set(first, "life", 0f);
		AIDefense.updateReplacements(this.ai);
		assertTrue(place.pending, "at once");
		place.pending = false;
		place.unit = unit(COMPUTER, 3000, HOME, 0, 2, false);
		TestObjects.set(this.ai, "ticks", 199);
		AIDefense.updateReplacements(this.ai);
		assertFalse(place.pending);
		TestObjects.set(this.ai, "ticks", 200);
		AIDefense.updateReplacements(this.ai);
		assertTrue(place.pending);
		assertEquals(2, place.used);
	}

	@Test
	void unitsTheAttackGroupHasLetGoArePlacedEveryTwoSeconds() {
		final int footman = War3ID.fromString("hfoo").getValue();
		final List<TownUnit> group = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			final TownUnit unit = unit(COMPUTER, 5000 + (i * 40), HOME, 1000, 2, false);
			this.ai.guardPositions.put(unit, new float[] { unit.getX(), HOME });
			group.add(unit);
		}
		this.ai.initAssault();
		assertTrue(AIAttack.addAssault(this.ai, 4, footman));
		group.sort(Comparator.comparingInt(this.ai.attackCaptain.getMembers()::indexOf));
		this.ai.initAssault();
		assertTrue(AIAttack.addAssault(this.ai, 1, footman));
		this.ai.addGuardPost(footman, 5500, HOME);
		group.get(3).behavior = behavior(CBehaviorCategory.MOVEMENT);
		steps(39);
		assertTrue(this.ai.defenseCaptain.getMembers().isEmpty());
		steps(1);
		assertSent("attack 5500,2000", group.subList(1, 2));
		assertSent("move 2000,2000", group.subList(2, 3));
		assertEquals(Collections.singletonList(group.get(2)), this.ai.defenseCaptain.getMembers());
		assertTrue(group.get(3).orders.isEmpty(), "busy");
		group.get(3).arrive();
		steps(40);
		assertSent("move 2000,2000", group.subList(3, 4));
	}

	@Test
	void aWaveWalksInGroupsOfTwelveEachInItsOwnFormation() {
		final CUnitData unitData = TestObjects.allocate(CUnitData.class);
		TestObjects.set(unitData, "unitData", new DataTable(StringBundle.EMPTY));
		TestObjects.set(this.game, "unitData", unitData);
		final List<TownUnit> group = group(this.ai, this.ai.attackCaptain, 14, 5000);
		for (final TownUnit unit : group) {
			TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
			TestObjects.set(unit, "finalSpeed", 270);
		}
		this.ai.captainGoHome();
		assertMiddle(HOME, group.subList(0, 12));
		assertMiddle(HOME, group.subList(12, 14));
	}

	private static void assertMiddle(final float expected, final List<TownUnit> group) {
		float x = 0;
		float y = 0;
		for (final TownUnit unit : group) {
			assertEquals(1, unit.orders.size());
			final AbilityTarget place = unit.order.getTarget(null);
			x += place.getX() / group.size();
			y += place.getY() / group.size();
		}
		assertEquals(expected, x, 1f);
		assertEquals(expected, y, 1f);
	}

	@Test
	void aMemberThatStandsDuringTheRetreatIsSentOn() {
		final List<TownUnit> group = marching(2);
		for (final TownUnit unit : group) {
			TestObjects.set(unit, "x", 5000f);
		}
		this.ai.attackCaptain.clearGoal();
		this.ai.attackCaptain.setRetreating(true);
		TestObjects.set(this.ai, "retreatTick", this.ai.ticks);
		group.get(0).arrive();
		steps(20);
		assertSent("move 2000,2000", group.subList(0, 1));
		assertTrue(group.get(1).orders.isEmpty(), "still walking");
	}

	@Test
	void aMemberWhoseWayIsStillSearchedKeepsItsOrderWhenTheGroupFormsUpAgain() {
		final List<TownUnit> group = marching(12);
		final CBehaviorMove searching = TestObjects.allocate(CBehaviorMove.class);
		TestObjects.set(searching, "pathfindingActive", true);
		group.get(5).behavior = searching;
		place(group.get(10), 5000);
		place(group.get(11), 5000);
		steps(20);
		assertTrue(group.get(5).orders.isEmpty(), "still searching");
		assertEquals(1, group.get(4).orders.size(), "walking");
	}

	@Test
	void aMemberThatStandsFarFromAFightWithoutAGoalGoesToGather() {
		final List<TownUnit> group = marching(4);
		this.ai.clearCaptainTargets();
		place(group.get(0), 5000);
		place(group.get(1), 4800);
		fight(group.get(0), enemy(5100, 2), false);
		group.get(1).arrive();
		group.get(2).arrive();
		place(group.get(2), 4100);
		place(group.get(3), 4100);
		steps(20);
		assertEquals(1, group.get(2).orders.size());
		assertEquals(OrderIds.AImove, group.get(2).order.getOrderId());
		assertTrue(group.get(1).orders.isEmpty(), "beside it");
		assertTrue(group.get(3).orders.isEmpty(), "under way");
	}

	@Test
	void aDefenderThatFindsItsPlaceTakenStaysBesideTheOthers() {
		final TownUnit unit = group(this.ai, this.ai.defenseCaptain, 1, HOME).get(0);
		this.ai.guardPositions.put(unit, new float[] { HOME, HOME });
		final List<String> sent = new ArrayList<>();
		for (final float y : new float[] { HOME - 800, HOME - 130, HOME - 125, HOME - 125, HOME - 125 }) {
			TestObjects.set(unit, "y", y);
			unit.arrive();
			unit.orders.clear();
			steps(20);
			sent.add((int) (HOME - y) + " " + unit.orders.size());
		}
		assertEquals(Arrays.asList("800 1", "130 1", "125 0", "125 0", "125 0"), sent);
		TestObjects.set(unit, "y", HOME - 300);
		steps(20);
		assertEquals(1, unit.orders.size(), "drawn off again");
	}

	@Test
	void aDefenderThatCannotGetHomeKeepsTrying() {
		final TownUnit unit = group(this.ai, this.ai.defenseCaptain, 1, HOME).get(0);
		this.ai.guardPositions.put(unit, new float[] { HOME, HOME });
		TestObjects.set(unit, "y", HOME - 900);
		steps(10);
		unit.arrive();
		unit.orders.clear();
		steps(10);
		assertEquals(1, unit.orders.size());
	}

	@Test
	void aMemberAlreadyWalkingUpToTheSharedTargetIsNotSentAgain() {
		final List<TownUnit> group = marching(3);
		final TownUnit enemy = enemy(2200, 2);
		fight(group.get(0), enemy, false);
		fight(group.get(1), enemy, true);
		fight(group.get(2), enemy(2300, 2), true);
		final Map<Integer, CUnit> handles = new HashMap<>();
		handles.put(enemy.getHandleId(), enemy);
		TestObjects.set(this.game, "handleIdToUnit", handles);
		group.get(1).order = new COrderTargetWidget(0, 0, OrderIds.attack, enemy.getHandleId(), false);
		for (final TownUnit unit : group) {
			TestObjects.set(unit, "acquisitionRange", 600f);
			TestObjects.set(unit.getCurrentAttacks().get(0), "range", 500);
		}
		steps(20);
		assertEquals(Collections.emptyList(), group.get(1).orders);
		assertEquals(1, group.get(2).orders.size(), "walks up to another one");
	}

	@Test
	void unitsOnTheirWayToAHitAreNotSentThereAgain() {
		final TownUnit victim = building(3000, 590);
		final TownUnit attacker = enemy(3300, 2);
		final List<TownUnit> all = group(this.ai, this.ai.defenseCaptain, 3, HOME);
		all.addAll(group(this.ai, this.ai.attackCaptain, 3, HOME));
		for (int i = 0; i < 3; i++) {
			hit(victim, attacker);
			steps(50);
		}
		assertSent("attack 3300,2000", all);
		place(attacker, 3400);
		hit(victim, attacker);
		steps(1);
		for (final TownUnit unit : all) {
			assertEquals(Arrays.asList("attack 3300,2000", "attack 3400,2000"), unit.orders);
		}
	}

	@Test
	void aGuardLeftOutOfTheNextWaveWalksBackToItsOwnPlace() {
		final int footman = War3ID.fromString("hfoo").getValue();
		final TownUnit guard = unit(COMPUTER, 4000, HOME, 1000, 2, false);
		this.ai.unitsSeen = false;
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
		steps(10);
		final TownUnit trained = unit(COMPUTER, 2500, HOME, 1000, 2, false);
		steps(10);
		trained.arrive();
		trained.orders.clear();
		this.ai.addGuardPost(footman, 5500, HOME);
		this.ai.initAssault();
		assertTrue(AIAttack.addAssault(this.ai, 2, footman));
		this.ai.initAssault();
		for (final TownUnit unit : Arrays.asList(guard, trained)) {
			place(unit, 3000);
			unit.arrive();
		}
		steps(40);
		assertSent("attack 4000,2000", Collections.singletonList(guard));
		assertSent("attack 5500,2000", Collections.singletonList(trained));
		assertFalse(this.ai.defenseCaptain.isMember(guard));
	}

	@Test
	void aMemberThatFailsToWalkHomeIsSentAgainOnlyAfterFiveSeconds() {
		for (final boolean retreat : new boolean[] { true, false }) {
			final List<TownUnit> group = marching(3);
			this.ai.clearCaptainTargets();
			place(group.get(0), 5000);
			if (retreat) {
				this.ai.attackCaptain.setRetreating(true);
				TestObjects.set(this.ai, "retreatTick", this.ai.ticks);
			}
			else {
				fight(group.get(0), enemy(5100, 2), false);
			}
			group.get(2).heldFast = true;
			for (int i = 1; i < 3; i++) {
				place(group.get(i), 4000);
				group.get(i).arrive();
			}
			final List<Integer> sent = new ArrayList<>();
			for (int second = 0; second < 11; second++) {
				steps(20);
				sent.add(group.get(1).orders.size());
				group.get(1).arrive();
			}
			assertEquals(Arrays.asList(1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3), sent);
			assertTrue(group.get(2).orders.isEmpty(), "held fast");
			this.ai = script(COMPUTER);
		}
	}

	private boolean attackGroupComesForAnAlly(final boolean defend, final boolean allied, final CUnit victim) {
		TestObjects.set(this.ally, "attackCaptain", new AICaptain());
		this.ally.attackCaptain.setHome(HOME, HOME);
		this.ally.setDefendPlayer(defend);
		this.ally.setCampaign(true);
		for (final int[] pair : new int[][] { { COMPUTER, ALLY }, { ALLY, COMPUTER } }) {
			if (allied) {
				@SuppressWarnings("unchecked")
				final EnumSet<CAllianceType>[] alliances = (EnumSet<CAllianceType>[]) TestObjects
						.get(this.game.getPlayer(pair[0]), "alliances");
				alliances[pair[1]].addAll(EnumSet.of(CAllianceType.HELP_REQUEST, CAllianceType.HELP_RESPONSE));
			}
		}
		final List<TownUnit> attackers = group(this.ally, this.ally.attackCaptain, 3, HOME);
		final List<TownUnit> defenders = group(this.ally, this.ally.defenseCaptain, 3, HOME);
		hit(victim, enemy(3300, 2));
		this.ally.update();
		assertSent(null, defenders);
		final boolean comes = !attackers.get(0).orders.isEmpty();
		assertSent(comes ? "attack 3300,2000" : null, attackers);
		return comes;
	}

	@Test
	void theAttackGroupComesForAnAllyItsScriptDefends() {
		assertTrue(attackGroupComesForAnAlly(true, true, building(3000, 1000)));
		setUpAgain();
		assertFalse(attackGroupComesForAnAlly(false, true, building(3000, 1000)), "not told to");
		setUpAgain();
		assertFalse(attackGroupComesForAnAlly(true, false, building(3000, 1000)), "no ally of help");
		setUpAgain();
		assertTrue(attackGroupComesForAnAlly(true, true, unit(COMPUTER, 3000, HOME, 500, 1, false, CUnitClassification.PEON)));
		setUpAgain();
		assertFalse(attackGroupComesForAnAlly(true, true, unit(COMPUTER, 3000, HOME, 500, 1, false)), "nobody passes it on");
	}

	@Test
	void unitsThatAreGoneAreNotRememberedForEver() {
		this.ai.ignoredUnits.addAll(Arrays.asList(enemy(3000, 1), enemy(3100, 1)));
		this.ai.unreachable.addAll(this.ai.ignoredUnits);
		steps(10);
		assertEquals(2, this.ai.ignoredUnits.size());
		for (final CUnit unit : this.units) {
			TestObjects.set(unit, "life", 0f);
		}
		steps(10);
		assertTrue(this.ai.ignoredUnits.isEmpty() && this.ai.unreachable.isEmpty());
	}
}
