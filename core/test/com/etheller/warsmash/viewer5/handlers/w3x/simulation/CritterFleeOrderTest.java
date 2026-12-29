package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWander;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The order under which a player's unit that cannot strike back runs from a hit. */
class CritterFleeOrderTest {
	private static final int GRID_SIZE = 128;
	private static final int OWNER = 0;
	private static final int ENEMY = 1;
	private static final float X = 1000;
	private static final float Y = 1000;

	private CSimulation game;
	private OrderedUnit attacker;
	private int nextHandleId = 1;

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
		TestObjects.set(this.game, "units", new ArrayList<CUnit>());
		TestObjects.set(this.game, "newUnits", new ArrayList<CUnit>());
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f));
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "daytime", true);
		TestObjects.set(this.game, "regionManager",
				new CRegionManager(new Rectangle(0, 0, 4096, 4096), grid));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		final float[][] damageTable = new float[CAttackType.values().length][CDefenseType.values().length];
		for (final float[] row : damageTable) {
			Arrays.fill(row, 1f);
		}
		TestObjects.set(constants, "damageBonusTable", damageTable);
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
				alliances[j] = i == j ? EnumSet.of(CAllianceType.PASSIVE) : EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.game, "gameData",
				new GameDataConstants(1, null, players.size(), null, false, false, false, 0, false, false));
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[players.size()]);
		this.attacker = unit(ENEMY, CUnitRace.HUMAN, X - 100, Y);
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private OrderedUnit unit(final int owner, final CUnitRace race, final float x, final float y,
			final CUnitClassification... classifications) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		type.getClassifications().addAll(Arrays.asList(classifications));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "unitRace", race);
		TestObjects.set(type, "canFlee", true);
		TestObjects.set(type, "turnRate", 0.5f);
		TestObjects.set(type, "propWindow", 60f);
		TestObjects.set(type, "lifeRegenType", CRegenType.NONE);
		TestObjects.set(type, "movementType", PathingGrid.MovementType.FOOT);
		TestObjects.set(type, "collisionSize", 16f);
		final OrderedUnit unit = new OrderedUnit(this.nextHandleId++, owner, x, y, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.orders.currentBehavior = unit.getStopBehavior();
		add(unit, new CAbilityMove(this.nextHandleId++));
		return unit;
	}

	private OrderedUnit critter() {
		final OrderedUnit critter = unit(OWNER, CUnitRace.CRITTERS, X, Y);
		add(critter, new CAbilityWander(this.nextHandleId++, War3ID.fromString("Awan")));
		return critter;
	}

	private OrderedUnit soldier() {
		final OrderedUnit soldier = unit(OWNER, CUnitRace.HUMAN, X, Y);
		add(soldier, new CAbilityAttack(this.nextHandleId++));
		return soldier;
	}

	private void add(final CUnit unit, final CAbility ability) {
		unit.add(this.game, ability);
	}

	/** The attacker's hit and what the unit does about it at its next update. */
	private void hit(final OrderedUnit unit) {
		unit.damage(this.game, this.attacker, new CGenericDamageFlags(true, false), CAttackType.NORMAL,
				CDamageType.NORMAL, null, 5f);
		update(unit, 1);
	}

	private void update(final OrderedUnit unit, final int ticks) {
		for (int i = 0; i < ticks; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			CUnitUpdate.update(unit, this.game);
			for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
				if (processor != null) {
					processor.update(this.game);
				}
			}
		}
	}

	private static String pointOrder(final int orderId, final float x, final float y) {
		return orderId + " to " + Math.round(x) + "," + Math.round(y);
	}

	@Test
	void aCritterRunsUnderOneMoveOrder() {
		final OrderedUnit critter = critter();
		hit(critter);
		assertEquals(Collections.singletonList(pointOrder(851986, X + 500, Y)), critter.pointOrders);
		assertEquals(OrderIds.move, critter.getCurrentOrderId());
		assertSame(critter.getMoveBehavior(), critter.getCurrentBehavior());
		assertTrue(critter.isFleeing());
		update(critter, 10);
		assertEquals(OrderIds.move, critter.getCurrentOrderId());
		assertTrue(critter.getX() > (X + 50), "at " + critter.getX());
		assertEquals(1, critter.pointOrders.size());
	}

	@Test
	void aWorkerRunsUnderOneMoveOrder() {
		final OrderedUnit worker = unit(OWNER, CUnitRace.HUMAN, X, Y, CUnitClassification.PEON);
		hit(worker);
		assertEquals(Collections.singletonList(pointOrder(851986, X + 300, Y)), worker.pointOrders);
	}

	@Test
	void aSoldierRunsUnderOneAttackOrder() {
		final OrderedUnit soldier = soldier();
		hit(soldier);
		assertEquals(Collections.singletonList(pointOrder(851983, X + 300, Y)), soldier.pointOrders);
	}

	@Test
	void aUnitOnHoldPositionStays() {
		final OrderedUnit critter = critter();
		critter.order(this.game, OrderIds.holdposition, null);
		hit(critter);
		assertEquals(Collections.emptyList(), critter.pointOrders);
	}

	@Test
	void aSlowedUnitGetsItsOwnSpeedBackAfterItsRun() {
		final OrderedUnit soldier = soldier();
		TestObjects.set(soldier.getUnitType(), "speed", 270);
		soldier.setSpeed(40);
		final NonStackingStatBuff slow = new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "slow", -1f);
		soldier.addNonStackingStatBuff(this.game, slow);
		assertEquals(0f, soldier.getSpeed());
		final CHarmfulAreas areas = this.game.getHarmfulAreas();
		areas.runFrom(this.game, soldier, this.attacker, false);
		assertEquals(270f, soldier.getBaseSpeed());
		areas.onStopped(soldier);
		soldier.orders.currentBehavior = soldier.getStopBehavior();
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 100);
		areas.stepOut(this.game, soldier);
		soldier.removeNonStackingStatBuff(this.game, slow);
		assertEquals(40f, soldier.getSpeed());
	}

	/** Notes the point orders it announces. */
	private static final class OrderedUnit extends CUnit {
		private final List<String> pointOrders = new ArrayList<>();

		OrderedUnit(final int handleId, final int owner, final float x, final float y, final CUnitType type) {
			super(handleId, owner, x, y, 100f, War3ID.fromString("nshe"), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderTargetPoint order) {
			final AbilityPointTarget target = order.getTarget(game);
			this.pointOrders.add(pointOrder(order.getOrderId(), target.x, target.y));
			super.fireOrderEvents(game, order);
		}
	}
}
