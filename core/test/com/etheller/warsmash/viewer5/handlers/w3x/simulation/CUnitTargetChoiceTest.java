package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** Which enemy a unit takes by itself. */
class CUnitTargetChoiceTest {
	private static final int GRID_SIZE = 128;
	static final int OWN = 0;
	static final int ENEMY = 1;
	/** Fights both OWN and ENEMY. */
	static final int OTHER = 2;
	/** Passive with OWN and helped by it. */
	private static final int ALLY = 3;
	/** Passive with OWN, not helped by it. */
	private static final int PASSIVE_ALLY = 4;
	private static final int NEUTRAL_HOSTILE = 12;
	private static final float X = 2000;
	private static final float Y = 2000;
	private static final EnumSet<CTargetType> GROUND_ONLY = EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE);
	private static final EnumSet<CTargetType> ALL = EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE, CTargetType.AIR);

	CSimulation game;
	private int nextHandleId = 1;
	private CUnit chooser;

	@BeforeEach
	void setUp() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = GRID_SIZE;
		wpm.getSize()[1] = GRID_SIZE;
		wpm.setPathing(new short[GRID_SIZE * GRID_SIZE]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "wayGates", new CWayGates());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "combatRandom", new Random(1));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f));
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "daytime", true);
		TestObjects.set(this.game, "regionManager", new CRegionManager(new Rectangle(0, 0, 4096, 4096), grid));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "reactionDelay", 0.25f);
		TestObjects.set(constants, "attackHalfAngle", 30f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(player, "handicapDamage", 1f);
			TestObjects.set(player, "disabledAbilities", new HashSet<>());
			TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(grid));
			final EnumSet<?>[] alliances = new EnumSet<?>[16];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = i == j ? EnumSet.of(CAllianceType.PASSIVE)
						: EnumSet.of(CAllianceType.SHARED_VISION);
			}
			if (i == OWN) {
				alliances[ALLY] = EnumSet.of(CAllianceType.PASSIVE, CAllianceType.HELP_RESPONSE);
				alliances[PASSIVE_ALLY] = EnumSet.of(CAllianceType.PASSIVE);
			}
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		final GameDataConstants data = TestObjects.allocate(GameDataConstants.class);
		TestObjects.set(data, "maxPlayers", 12);
		TestObjects.set(this.game, "gameData", data);
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[players.size()]);
		this.chooser = footman(OWN, 0);
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	/** A unit at the distance to the right of the chooser. */
	private CUnit unit(final int owner, final float distance, final CTargetType kind, final CUnitAttack attack,
			final boolean moves, final CUnitClassification... classifications) {
		return unitAt(owner, X + distance, Y, kind, attack, moves, classifications);
	}

	CUnit unitAt(final int owner, final float x, final float y, final CTargetType kind, final CUnitAttack attack,
			final boolean moves, final CUnitClassification... classifications) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		type.getClassifications().addAll(Arrays.asList(classifications));
		TestObjects.set(type, "targetedAs", EnumSet.of(kind));
		TestObjects.set(type, "defenseType", CDefenseType.MEDIUM);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "unitRace", CUnitRace.HUMAN);
		TestObjects.set(type, "turnRate", 0.5f);
		TestObjects.set(type, "propWindow", 60f);
		TestObjects.set(type, "lifeRegenType", CRegenType.NONE);
		TestObjects.set(type, "movementType", PathingGrid.MovementType.FOOT);
		TestObjects.set(type, "collisionSize", 31f);
		TestObjects.set(type, "defaultAcquisitionRange", 500f);
		TestObjects.set(type, "sightRadiusDay", 1400);
		TestObjects.set(type, "level", 2);
		final CUnit unit = new CUnit(this.nextHandleId++, owner, x, y, 100f, War3ID.fromString("hfoo"), 0f, 0f, 100, 0f, 0,
				270, 522, 0, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.orders.currentBehavior = unit.getStopBehavior();
		unit.setDefaultBehavior(unit.getStopBehavior());
		if (moves) {
			unit.add(this.game, new CAbilityMove(this.nextHandleId++));
		}
		if (attack != null) {
			final List<CUnitAttack> attacks = Collections.singletonList(attack);
			unit.setUnitSpecificAttacks(attacks);
			unit.setUnitSpecificCurrentAttacks(attacks);
			unit.add(this.game, new CAbilityAttack(this.nextHandleId++));
		}
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	static CUnitAttack weapon(final int range, final EnumSet<CTargetType> targets) {
		return new CUnitAttackNormal(0.5f, 0.5f, CAttackType.NORMAL, 1.35f, 10, 1, 1, 0, range, 250f, true, targets,
				"sound", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class));
	}

	private CUnit footman(final int owner, final float distance) {
		return unit(owner, distance, CTargetType.GROUND, weapon(90, GROUND_ONLY), true);
	}

	private CUnit peasant(final int owner, final float distance) {
		return unit(owner, distance, CTargetType.GROUND, weapon(90, GROUND_ONLY), true, CUnitClassification.PEON);
	}

	private CUnit building(final int owner, final float distance, final CUnitAttack attack) {
		final CUnit building = unit(owner, distance, CTargetType.STRUCTURE, attack, false);
		building.setStructure(true);
		building.setDefenseType(CDefenseType.FORT);
		return building;
	}

	static void attack(final CSimulation game, final CUnit attacker, final CUnit target) {
		attacker.getAttackBehavior().reset(game, OrderIds.attack, attacker.getCurrentAttacks().get(0), target, false,
				CBehaviorAttackListener.DO_NOTHING);
		attacker.orders.currentBehavior = attacker.getAttackBehavior();
	}

	private void attack(final CUnit attacker, final CUnit target) {
		attack(this.game, attacker, target);
	}

	private static CUnit targetOf(final CUnit unit) {
		CBehavior behavior = unit.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		return (behavior == unit.getAttackBehavior()) ? behavior.visit(BehaviorTargetUnitVisitor.INSTANCE) : null;
	}

	private void assertTakes(final CUnit expected) {
		assertTrue(this.chooser.autoAcquireAttackTargets(this.game, this.chooser.getMoveBehavior() == null));
		assertSame(expected, targetOf(this.chooser));
	}

	/** Holds the target as one it took by itself, then looks again. */
	private CUnit lookAgainHolding(final CUnit held) {
		attack(this.chooser, held);
		this.chooser.getAttackBehavior().markAutoAcquired();
		this.chooser.acquisition.nextRetargetScanTick = 0;
		this.chooser.reacquireBetterTarget(this.game, held, false);
		return targetOf(this.chooser);
	}

	@Test
	void ofTwoAlikeTheNearerOneIsTaken() {
		footman(ENEMY, 300);
		assertTakes(footman(ENEMY, 200));
	}

	@Test
	void aFighterComesBeforeAWorker() {
		peasant(ENEMY, 100);
		assertTakes(footman(ENEMY, 400));
	}

	@Test
	void aFighterBusyWithAnotherEnemyComesLast() {
		attack(footman(ENEMY, 100), footman(OTHER, 1500));
		final CUnit threat = footman(ENEMY, 400);
		attack(threat, peasant(OWN, 350));
		assertTakes(threat);
	}

	@Test
	void anIdleFighterComesBeforeABusyOne() {
		attack(footman(ENEMY, 100), footman(OTHER, 1500));
		assertTakes(footman(ENEMY, 400));
	}

	@Test
	void aPausedUnitComesBeforeABusyFighter() {
		attack(footman(ENEMY, 100), footman(OTHER, 1500));
		final CUnit paused = footman(ENEMY, 400);
		paused.setPaused(true, this.game);
		assertTakes(paused);
	}

	@Test
	void aFarmComesBeforeAFighterBusyWithACreep() {
		attack(footman(ENEMY, 100), footman(NEUTRAL_HOSTILE, 1500));
		assertTakes(building(ENEMY, 400, null));
	}

	@Test
	void aCreepThatAttacksTheUnitComesBeforeAWorkerAndATower() {
		peasant(ENEMY, 100);
		building(ENEMY, 150, weapon(700, ALL));
		final CUnit creep = footman(NEUTRAL_HOSTILE, 400);
		attack(creep, this.chooser);
		assertTakes(creep);
	}

	@Test
	void aWorkerThatAttacksTheUnitComesBeforeOneThatDoesNot() {
		peasant(ENEMY, 100);
		final CUnit attacker = peasant(ENEMY, 400);
		attack(attacker, this.chooser);
		assertTakes(attacker);
	}

	@Test
	void aWorkerComesBeforeAPausedFighter() {
		footman(ENEMY, 100).setPaused(true, this.game);
		assertTakes(peasant(ENEMY, 400));
	}

	@Test
	void aWorkerComesBeforeABuilding() {
		building(ENEMY, 100, null);
		assertTakes(peasant(ENEMY, 400));
	}

	@Test
	void anArmedTowerComesBeforeAPausedFighter() {
		footman(ENEMY, 100).setPaused(true, this.game);
		assertTakes(building(ENEMY, 400, weapon(700, ALL)));
	}

	@Test
	void aPausedFighterComesBeforeAFarm() {
		building(ENEMY, 100, null);
		final CUnit paused = footman(ENEMY, 400);
		paused.setPaused(true, this.game);
		assertTakes(paused);
	}

	@Test
	void onlyATowerThatReachesTheUnitComesBeforeAFarm() {
		final CUnit farm = building(ENEMY, 100, null);
		building(ENEMY, 400, weapon(100, ALL));
		assertTakes(farm);
		assertTakes(building(ENEMY, 450, weapon(700, ALL)));
	}

	@Test
	void aTowerBeingBuiltIsHarmless() {
		final CUnit tower = building(ENEMY, 100, weapon(700, ALL));
		tower.setConstructing(true);
		assertTakes(building(ENEMY, 400, weapon(700, ALL)));
	}

	@Test
	void anIllusionCountsAsTheUnitItCopies() {
		final CUnit illusion = footman(ENEMY, 100);
		illusion.illusionState.illusion = true;
		footman(ENEMY, 200);
		assertTakes(illusion);
	}

	@Test
	void aFighterThatCannotWalkHasNoSmallerRank() {
		footman(ENEMY, 400);
		assertTakes(unit(ENEMY, 100, CTargetType.GROUND, weapon(90, GROUND_ONLY), false));
	}

	@Test
	void aFighterThatCouldHitTheUnitHasNoLead() {
		final CUnit antiAir = unit(ENEMY, 100, CTargetType.GROUND, weapon(400, EnumSet.of(CTargetType.AIR)), true);
		footman(ENEMY, 400);
		assertTakes(antiAir);
	}

	@Test
	void theUnitsOwnAttackerComesBeforeThatOfItsSide() {
		attack(footman(ENEMY, 100), peasant(OWN, 150));
		final CUnit attacker = footman(ENEMY, 400);
		attack(attacker, this.chooser);
		assertTakes(attacker);
	}

	@Test
	void anAttackerOfAHelpedAllyComesBeforeAnIdleFighter() {
		footman(ENEMY, 100);
		final CUnit attacker = footman(ENEMY, 400);
		attack(attacker, footman(ALLY, 350));
		assertTakes(attacker);
	}

	@Test
	void anAttackerOfAnyAllyComesBeforeAnIdleFighter() {
		footman(ENEMY, 100);
		final CUnit attacker = footman(ENEMY, 400);
		attack(attacker, footman(PASSIVE_ALLY, 350));
		assertTakes(attacker);
	}

	@Test
	void anAttackerWhoseTargetIsOutOfReachHasNoLead() {
		final CUnit idle = footman(ENEMY, 100);
		attack(footman(ENEMY, 400), footman(ALLY, 1000));
		assertTakes(idle);
	}

	@Test
	void aCreepCountsAsAnyOtherFighter() {
		final CUnit creep = footman(NEUTRAL_HOSTILE, 100);
		footman(ENEMY, 400);
		assertTakes(creep);
	}

	@Test
	void aFlyerDoesNotPreferAFlyer() {
		this.chooser = unitAt(OWN, X, Y, CTargetType.AIR, weapon(300, ALL), true);
		unit(ENEMY, 400, CTargetType.AIR, weapon(300, ALL), true);
		assertTakes(unit(ENEMY, 100, CTargetType.GROUND, weapon(300, ALL), true));
	}

	@Test
	void aGroundUnitDoesNotPreferAFlyer() {
		this.chooser = unitAt(OWN, X, Y, CTargetType.GROUND, weapon(300, ALL), true);
		unit(ENEMY, 400, CTargetType.AIR, weapon(300, ALL), true);
		assertTakes(unit(ENEMY, 100, CTargetType.GROUND, weapon(300, ALL), true));
	}

	@Test
	void aCreepDoesNotPreferItsAttacker() {
		this.chooser.setHidden(true);
		this.chooser = unitAt(NEUTRAL_HOSTILE, X, Y, CTargetType.GROUND, weapon(90, GROUND_ONLY), true);
		final CUnit idle = footman(ENEMY, 100);
		attack(footman(ENEMY, 400), this.chooser);
		assertTakes(idle);
	}

	private CUnit targetOfOneHitFrom700Away(final int owner, final float otherDistance) {
		this.chooser.setHidden(true);
		this.chooser = unitAt(owner, X, Y, CTargetType.GROUND, weapon(90, GROUND_ONLY), true);
		if (owner == NEUTRAL_HOSTILE) {
			this.chooser.setGuardPosition(X, Y);
		}
		final CUnit attacker = footman(ENEMY, 700);
		final CUnit other = footman(ENEMY, otherDistance);
		peasant(ENEMY, 60);
		this.chooser.aggro.lastHitterId = attacker.getHandleId();
		assertTrue(CUnitAggro.attackBack(this.chooser, this.game, attacker));
		// its reaction is over
		this.chooser.beginBehavior(this.game,
				this.chooser.getMoveBehavior().reset(attacker, this.chooser.getAttackBehavior(), false));
		CUnitAggro.updateGuard(this.chooser, this.game);
		final CUnit taken = targetOf(this.chooser);
		assertTrue((taken == other) || (taken == attacker));
		return taken == other ? other : null;
	}

	@Test
	void aCreepLeavesAnAttackerFarAwayForAnotherEnemyBesideIt() {
		assertNotNull(targetOfOneHitFrom700Away(NEUTRAL_HOSTILE, 100));
	}

	@Test
	void aCreepLeavesAnAttackerFarAwayForAnotherEnemyThatIsNear() {
		assertNotNull(targetOfOneHitFrom700Away(NEUTRAL_HOSTILE, 200));
	}

	@Test
	void aCreepFollowsItsAttackerPastAnEnemyFartherOff() {
		assertNull(targetOfOneHitFrom700Away(NEUTRAL_HOSTILE, 400));
	}

	@Test
	void anotherUnitFollowsItsAttackerPastANearEnemy() {
		assertNull(targetOfOneHitFrom700Away(OWN, 100));
	}

	@Test
	void aUnitThatCannotWalkTakesOnlyWhatItHitsFromItsPlace() {
		this.chooser = building(OWN, 0, weapon(200, GROUND_ONLY));
		footman(ENEMY, 400);
		assertFalse(this.chooser.autoAcquireAttackTargets(this.game, false));
		assertNull(targetOf(this.chooser));
		assertTakes(peasant(ENEMY, 200));
	}

	@Test
	void aHeldTargetIsLeftForAnAttackerButNotForAnotherOnceItAttacksItself() {
		final CUnit held = footman(ENEMY, 200);
		final CUnit attacker = footman(ENEMY, 100);
		attack(attacker, this.chooser);
		assertSame(attacker, lookAgainHolding(held));
		attack(held, peasant(OWN, 250));
		assertSame(held, lookAgainHolding(held));
	}

	@Test
	void aHeldWorkerIsKeptWhenAnotherWorkerAttacks() {
		final CUnit held = peasant(ENEMY, 200);
		attack(peasant(ENEMY, 100), this.chooser);
		assertSame(held, lookAgainHolding(held));
	}

	@Test
	void aHeldBusyFighterIsLeftForAFarm() {
		final CUnit held = footman(ENEMY, 200);
		attack(held, footman(OTHER, 1500));
		final CUnit farm = building(ENEMY, 100, null);
		assertSame(farm, lookAgainHolding(held));
	}

	@Test
	void aHeldTargetIsLeftForOneOfAHigherClassNearby() {
		final CUnit held = peasant(ENEMY, 100);
		footman(ENEMY, 330);
		assertSame(held, lookAgainHolding(held));
		final CUnit near = footman(ENEMY, 300);
		assertSame(near, lookAgainHolding(held));
	}

	@Test
	void aUnitThatHoldsItsPositionIsNotDrawnAwayFromIt() {
		final CUnit worker = peasant(ENEMY, 100);
		footman(ENEMY, 250);
		this.chooser.setDefaultBehavior(this.chooser.getHoldPositionBehavior());
		assertEquals(worker, lookAgainHolding(worker));
		assertEquals(false, this.chooser.getCurrentBehavior() == this.chooser.getMoveBehavior());
		final CUnit inReach = footman(ENEMY, 110);
		assertEquals(inReach, lookAgainHolding(worker));
	}

	@Test
	void aHeldFighterThatTurnsToAnotherEnemyIsLeft() {
		final CUnit held = footman(ENEMY, 100);
		final CUnit idle = footman(ENEMY, 250);
		assertSame(held, lookAgainHolding(held));
		attack(held, footman(OTHER, 1500));
		assertSame(idle, lookAgainHolding(held));
	}
}
