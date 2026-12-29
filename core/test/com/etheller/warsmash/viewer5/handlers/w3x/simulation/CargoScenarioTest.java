package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityBattleStations;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldBurrow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDrop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDropInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityStandDown;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDropCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold.CargoReach;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** Transports and burrows with units that really walk and fly to each other, on open ground. */
class CargoScenarioTest {
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final int CELLS = 128;
	private static final float SIZE = CELLS * 32f;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final short[] pathing = new short[CELLS * CELLS];
	private final Map<Integer, CUnit> units = new HashMap<>();
	private final List<CUnit> inOrder = new ArrayList<>();
	private int nextHandleId = 1;

	CargoScenarioTest() throws IOException {
		final Rectangle bounds = new Rectangle(0, 0, SIZE, SIZE);
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(this.pathing);
		TestObjects.set(this.game, "wayGates", new CWayGates());
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "gameplayConstants", new CGameplayConstants(new DataTable(StringBundle.EMPTY) {
			{
				put("Misc", new Element("Misc", this));
			}
		}));
		TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "handleIdToUnit", this.units);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(bounds, 64f));
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		TestObjects.set(this.game, "regionManager", new CRegionManager(bounds, this.game.getPathingGrid()));
		TestObjects.set(this.game, "terrainData", new CTerrainData(
				CTerrainDataTest.map(40, 40, (column, row) -> 2, (column, row) -> 0, (column, row) -> 0), 'L'));
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[1]);
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<>());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<>());
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "commandErrorListener", silent(CommandErrorListener.class));
		TestObjects.set(this.game, "unitData", new CUnitData(null, null, null, null, null, 0, 1) {
			@Override
			public CUnitType getUnitType(final War3ID rawcode) {
				return CargoScenarioTest.this.inOrder.get(0).getUnitType();
			}
		});
		final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		player.setController(CMapControl.USER);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					final Class<?> result = method.getReturnType();
					if (result.isInterface()) {
						return silent(result);
					}
					return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
				}));
	}

	private CUnit unit(final float x, final float y, final MovementType movementType) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "abilityList", new ArrayList<>());
		TestObjects.set(type, "dependencyOr", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "cargoSize", 1);
		TestObjects.set(type, "turnRate", 0.5f);
		TestObjects.set(type, "propWindow", 60f);
		TestObjects.set(type, "lifeRegenType", CRegenType.NONE);
		TestObjects.set(type, "movementType", movementType);
		final CUnit unit = new CUnit(this.nextHandleId++, 0, x, y, 1000f, ID, 0f, 0f, 1000, 0f, 0,
				movementType == MovementType.DISABLED ? 0 : 270, 522, 0, type);
		unit.setUnitSpecificAttacks(new ArrayList<>());
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.orders.currentBehavior = unit.getStopBehavior();
		if (movementType != MovementType.DISABLED) {
			unit.add(this.game, new CAbilityMove(this.nextHandleId++));
		}
		this.game.getWorldCollision().addUnit(unit);
		this.units.put(unit.getHandleId(), unit);
		this.inOrder.add(unit);
		return unit;
	}

	private CUnit footman(final float x, final float y) {
		return unit(x, y, MovementType.FOOT);
	}

	private CUnit zeppelin(final float x, final float y) {
		final CUnit zeppelin = unit(x, y, MovementType.FLY);
		zeppelin.add(this.game, new CAbilityCargoHold(this.nextHandleId++, ID, ID, 8, 0.5f, 100f, 200f,
				EnumSet.of(CTargetType.GROUND)));
		zeppelin.add(this.game, new CAbilityDrop(this.nextHandleId++, ID, ID, 100f));
		zeppelin.add(this.game, new CAbilityLoad(this.nextHandleId++, ID, ID, 100f, new HashSet<>()));
		return zeppelin;
	}

	private CUnit burrow(final float x, final float y) {
		final CUnit burrow = unit(x, y, MovementType.DISABLED);
		burrow.add(this.game, new CAbilityCargoHoldBurrow(this.nextHandleId++, War3ID.fromString("Abun"),
				War3ID.fromString("Abun"), 4, 0f, 100f, EnumSet.of(CTargetType.GROUND)));
		final CAbilityBattleStations stations = new CAbilityBattleStations(this.nextHandleId++,
				War3ID.fromString("Abtl"));
		TestObjects.set(stations, "allowedUnitType", ID);
		TestObjects.set(stations, "area", 2000f);
		TestObjects.set(stations, "summonBusyUnits", true);
		burrow.add(this.game, stations);
		return burrow;
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			for (final CUnit unit : this.inOrder) {
				CUnitUpdate.update(unit, this.game);
			}
			for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
				if (processor != null) {
					processor.update(this.game);
				}
			}
			this.game.fireDueTimers();
		}
	}

	private static int orderOf(final CUnit unit) {
		final COrder order = unit.getCurrentOrder();
		return order == null ? 0 : order.getOrderId();
	}

	private void load(final CUnit transport, final CUnit... passengers) {
		for (final CUnit passenger : passengers) {
			assertTrue(CAbilityLoad.loadUnit(this.game, transport, passenger, false));
		}
	}

	private static AbilityPointTarget at(final float x, final float y) {
		return new AbilityPointTarget(x, y);
	}

	@Test
	void theFirstTransportStopsForAUnitSentToAnotherOne() {
		final CUnit first = zeppelin(300, 1000);
		final CUnit second = zeppelin(3700, 1000);
		final CUnit footman = footman(1800, 1000);
		footman.order(this.game, OrderIds.smart, first);
		steps(10);
		assertEquals(OrderIds.load, orderOf(first));
		footman.order(this.game, OrderIds.smart, second);
		steps(2);
		assertEquals(0, orderOf(first));
		assertEquals(OrderIds.load, orderOf(second));
		steps(300);
		assertEquals(second, footman.getLoadedIn());
	}

	@Test
	void aTransportCalledForAUnitTheOtherOneFetchesTakesItOver() {
		final CUnit first = zeppelin(300, 1000);
		final CUnit second = zeppelin(3700, 1000);
		final CUnit footman = footman(1800, 1000);
		first.order(this.game, OrderIds.load, footman);
		steps(10);
		second.order(this.game, OrderIds.load, footman);
		steps(2);
		assertEquals(0, orderOf(first));
		steps(300);
		assertEquals(second, footman.getLoadedIn());
	}

	@Test
	void whoWalkedPastTheTransportStaysWhereItIsPutDown() {
		final CUnit zeppelin = zeppelin(1000, 1000);
		final CUnit footman = footman(1060, 1000);
		footman.order(this.game, OrderIds.move, at(3000, 1000));
		steps(2);
		zeppelin.order(this.game, OrderIds.load, footman);
		steps(2);
		assertTrue(footman.isLoaded());
		zeppelin.order(this.game, OrderIds.unloadall, at(1000, 1000));
		steps(200);
		assertFalse(footman.isLoaded());
		assertEquals(1000, footman.getX(), 64);
	}

	@Test
	void onlyAsManyGoInAsThereIsRoomFor() {
		final CUnit zeppelin = zeppelin(1000, 1000);
		final List<CUnit> group = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			group.add(footman(1200 + ((i % 4) * 40), 800 + ((i / 4) * 40)));
		}
		for (final CUnit unit : group) {
			unit.order(this.game, OrderIds.smart, zeppelin);
		}
		steps(400);
		assertEquals(8, zeppelin.getCargoData().getCargoCount());
		int outside = 0;
		for (final CUnit unit : group) {
			if (!unit.isLoaded()) {
				outside++;
				assertFalse(unit.isPaused() || unit.isHidden());
				assertEquals(0, orderOf(unit));
			}
		}
		assertEquals(4, outside);
		assertEquals(0, orderOf(zeppelin));
	}

	/** A script takes the hold away while a unit walks to it, is fetched or is flown to where it comes off. */
	@Test
	void theOrdersEndWithTheHold() {
		for (int way = 0; way < 3; way++) {
			final CUnit zeppelin = zeppelin(1000, 1000 + (way * 300));
			final CUnit footman = footman(1900, 1000 + (way * 300));
			if (way == 0) {
				footman.order(this.game, OrderIds.smart, zeppelin);
			}
			else if (way == 1) {
				zeppelin.order(this.game, OrderIds.load, footman);
			}
			else {
				load(zeppelin, footman);
				zeppelin.order(this.game, OrderIds.unloadall, at(3000, 1000));
			}
			steps(3);
			zeppelin.remove(this.game, (CAbility) zeppelin.getCargoData());
			steps(3);
			assertEquals(0, orderOf(zeppelin), "way " + way);
			assertEquals(0, orderOf(footman), "way " + way);
			assertFalse(footman.isHidden());
		}
	}

	@Test
	void aTransportWithoutAHoldTakesNoOrderToEmptyIt() {
		final CUnit zeppelin = zeppelin(1000, 1000);
		zeppelin.add(this.game, new CAbilityDropInstant(this.nextHandleId++, ID, ID));
		zeppelin.remove(this.game, (CAbility) zeppelin.getCargoData());
		assertFalse(zeppelin.order(this.game, OrderIds.unloadallinstant, null));
		final CUnit burrow = burrow(2000, 1000);
		final CAbilityStandDown standDown = new CAbilityStandDown(this.nextHandleId++, ID, ID);
		burrow.add(this.game, standDown);
		burrow.remove(this.game, (CAbility) burrow.getCargoData());
		assertFalse(burrow.order(this.game, OrderIds.standdown, null));
		// As the order of a player arrives, whose button was still lit when it was pressed.
		burrow.order(this.game, new COrderNoTarget(0, standDown.getHandleId(), OrderIds.standdown, false), false);
	}

	@Test
	void aSecondBurrowLeavesTheWorkersOfTheFirstAlone() {
		final CUnit left = burrow(1000, 1000);
		final CUnit right = burrow(1300, 1000);
		final List<CUnit> workers = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			workers.add(footman(1000 + (i * 40), 1700));
		}
		left.order(this.game, OrderIds.battlestations, null);
		steps(2);
		final List<CUnit> called = new ArrayList<>();
		for (final CUnit worker : workers) {
			if (orderOf(worker) == OrderIds.smart) {
				called.add(worker);
			}
		}
		assertEquals(4, called.size());
		// Pressed again, it does not send for more than there is room for.
		left.order(this.game, OrderIds.battlestations, null);
		right.order(this.game, OrderIds.battlestations, null);
		steps(400);
		assertEquals(4, left.getCargoData().getCargoCount());
		assertEquals(4, right.getCargoData().getCargoCount());
		for (final CUnit worker : called) {
			assertEquals(left, worker.getLoadedIn());
		}
	}

	@Test
	void aComputerPlayerMansItsBurrowWhileAnEnemyIsNear() throws Exception {
		final CUnit burrow = burrow(1000, 1000);
		final CAbilityStandDown standDown = new CAbilityStandDown(this.nextHandleId++, ID, ID);
		burrow.add(this.game, standDown);
		final CUnit worker = footman(1200, 1000);
		final CUnit enemy = footman(1600, 1000);
		enemy.add(this.game, new CAbilityAttack(this.nextHandleId++));
		TestObjects.set(enemy, "playerIndex", 1);
		final CPlayer other = new CPlayer(null, new float[2], new War3MapConfigPlayer(1, 2), null);
		other.setController(CMapControl.USER);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.game.getPlayer(0), other)));
		TestObjects.set(this.game, "units", this.inOrder);
		TestObjects.set(this.game.getGameData(), "maxPlayers", 16);
		final Class<?> controller = Class.forName("com.etheller.warsmash.parsers.jass.ai.AIController");
		final Object ai = TestObjects.allocate(controller);
		TestObjects.set(ai, "simulation", this.game);
		TestObjects.set(ai, "player", new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 16), null));
		final Method man = Class.forName("com.etheller.warsmash.parsers.jass.ai.AIDefense")
				.getDeclaredMethod("manBurrows", controller);
		man.setAccessible(true);

		// At work, as a computer's workers are: an order to go somewhere far.
		final AbilityPointTarget away = new AbilityPointTarget(1200, 2500);
		worker.order(this.game, OrderIds.move, away);
		steps(5);
		man.invoke(null, ai);
		steps(20);
		assertEquals(OrderIds.move, worker.getCurrentOrder().getOrderId(), "an enemy that cannot attack alarms nobody");

		TestObjects.set(enemy, "unitSpecificCurrentAttacks", List.of(TestObjects.allocate(CUnitAttackNormal.class)));
		man.invoke(null, ai);
		TestObjects.set(enemy, "unitSpecificCurrentAttacks", null);
		steps(100);
		assertTrue(worker.isHidden());
		man.invoke(null, ai);
		assertTrue(worker.isHidden(), "it is quiet for five seconds only");

		TestObjects.set(enemy, "unitSpecificCurrentAttacks", List.of(TestObjects.allocate(CUnitAttackNormal.class)));
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 120);
		man.invoke(null, ai);
		assertFalse(worker.isHidden(), "out again though the enemy still stands there");
		man.invoke(null, ai);
		TestObjects.set(enemy, "unitSpecificCurrentAttacks", null);
		steps(20);
		assertFalse(worker.isHidden(), "not called again by the one that does nothing");
		assertEquals(0, burrow.getCargoData().getCargoCount());
	}

	/** Called to a computer player's burrow, it is still on its way when the others are let out again. */
	@Test
	void aWorkerThatComesAfterTheAlarmIsNotLeftInTheBurrow() throws Exception {
		final CUnit burrow = burrow(1000, 1000);
		burrow.add(this.game, new CAbilityStandDown(this.nextHandleId++, ID, ID));
		final CUnit near = footman(1200, 1000);
		final CUnit late = footman(1000, 2600);
		late.setSpeed(60);
		final CUnit enemy = footman(1600, 1000);
		enemy.add(this.game, new CAbilityAttack(this.nextHandleId++));
		TestObjects.set(enemy, "unitSpecificCurrentAttacks", List.of(TestObjects.allocate(CUnitAttackNormal.class)));
		TestObjects.set(enemy, "playerIndex", 1);
		final CPlayer other = new CPlayer(null, new float[2], new War3MapConfigPlayer(1, 2), null);
		other.setController(CMapControl.USER);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.game.getPlayer(0), other)));
		TestObjects.set(this.game, "units", this.inOrder);
		TestObjects.set(this.game.getGameData(), "maxPlayers", 16);
		final Class<?> controller = Class.forName("com.etheller.warsmash.parsers.jass.ai.AIController");
		final Object ai = TestObjects.allocate(controller);
		TestObjects.set(ai, "simulation", this.game);
		TestObjects.set(ai, "player", new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 16), null));
		final Method man = Class.forName("com.etheller.warsmash.parsers.jass.ai.AIDefense")
				.getDeclaredMethod("manBurrows", controller);
		man.setAccessible(true);

		man.invoke(null, ai);
		TestObjects.set(enemy, "unitSpecificCurrentAttacks", null);
		steps(100);
		assertTrue(near.isHidden());
		assertEquals(OrderIds.smart, orderOf(late), "called too");
		for (int second = 0; second < 60; second++) {
			steps(20);
			man.invoke(null, ai);
		}
		assertFalse(near.isHidden());
		assertFalse(late.isHidden(), "it is quiet for a minute");
		assertEquals(0, burrow.getCargoData().getCargoCount());
	}

	@Test
	void whoCannotBoardYetTriesAgainEveryHalfSecond() {
		final CUnit burrow = burrow(1000, 1000);
		final List<Integer> waits = new ArrayList<>();
		for (int early = 0; early < 10; early++) {
			final CUnit worker = footman(1000, 1500);
			worker.order(this.game, OrderIds.smart, burrow);
			steps(5);
			// It fills up while the worker is on its way.
			TestObjects.set(burrow.getCargoData(), "cargoCapacity", 0);
			steps(100);
			final float y = worker.getY();
			steps(10 + early);
			assertEquals(y, worker.getY(), "it stands and waits");
			TestObjects.set(burrow.getCargoData(), "cargoCapacity", 1);
			int wait = 0;
			while (!worker.isLoaded() && (wait < 100)) {
				steps(1);
				wait++;
			}
			waits.add(wait);
			burrow.getCargoData().removeUnit(worker);
			this.inOrder.remove(worker);
			this.game.getWorldCollision().removeUnit(worker);
		}
		assertTrue(Collections.min(waits) >= 1);
		assertEquals(10, Collections.max(waits), waits.toString());
	}

	@Test
	void whoDiesAboardFreesItsPlace() {
		final CUnit zeppelin = zeppelin(1000, 1000);
		final CUnit dead = footman(1060, 1000);
		final CUnit other = footman(1060, 1060);
		load(zeppelin, dead, other);
		dead.kill(this.game);
		assertFalse(dead.isLoaded());
		assertFalse(dead.isPaused());
		assertTrue(other.isLoaded());
		assertEquals(1, zeppelin.getCargoData().getCargoCount());
	}

	@Test
	void unloadingWithoutGroundNearEnoughIsRefused() {
		for (int y = 0; y < CELLS; y++) {
			for (int x = 40; x < CELLS; x++) {
				this.pathing[(y * CELLS) + x] = (short) PathingFlags.UNWALKABLE;
			}
		}
		final CUnit zeppelin = zeppelin(2500, 1000);
		final CUnit footman = footman(600, 1000);
		load(zeppelin, footman);
		assertFalse(zeppelin.order(this.game, OrderIds.unload, footman));
		assertFalse(zeppelin.order(this.game, OrderIds.unloadall, at(2500, 1000)));
		assertTrue(footman.isLoaded());
		zeppelin.setPoint(1340, 1000, this.game.getWorldCollision(), this.game.getRegionManager());
		zeppelin.order(this.game, OrderIds.unload, footman);
		steps(2);
		assertFalse(footman.isLoaded());
		assertTrue(footman.getX() < 1280);
	}

	/** Eight units over a yard with room for two: every one of them stands on ground it can stand on. */
	@Test
	void whoFindsNoRoomInTheYardLandsOutsideIt() {
		for (int y = 27; y <= 35; y++) {
			for (int x = 27; x <= 35; x++) {
				if ((Math.max(Math.abs(x - 31), Math.abs(y - 31)) >= 2)) {
					this.pathing[(y * CELLS) + x] = (short) PathingFlags.UNWALKABLE;
				}
			}
		}
		final CUnit zeppelin = zeppelin(1008, 1008);
		final CUnit[] passengers = new CUnit[8];
		for (int i = 0; i < 8; i++) {
			passengers[i] = footman(2000 + (i * 50), 2000);
		}
		load(zeppelin, passengers);
		zeppelin.order(this.game, OrderIds.unloadall, at(1008, 1008));
		steps(100);
		for (final CUnit unit : passengers) {
			assertFalse(unit.isLoaded());
			assertTrue(this.game.getPathingGrid().isPathable(unit.getX(), unit.getY(), MovementType.FOOT, 16f),
					unit.getX() + "," + unit.getY());
			for (final CUnit other : passengers) {
				assertTrue((unit == other) || ((unit.getX() != other.getX()) || (unit.getY() != other.getY())));
			}
		}
	}

	private static final class Rules implements SavedObjectGraph.Rules {
		@Override
		public String externalName(final Object object) {
			return object == CUnitAnimationListener.NONE ? "none" : null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return CUnitAnimationListener.NONE;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	/** Deep water left of the coast, land right of it. */
	private void coast(final int cell) {
		for (int i = 0; i < this.pathing.length; i++) {
			this.pathing[i] = (i % CELLS) < cell ? PathingGrid.PathingFlags.UNWALKABLE
					: PathingGrid.PathingFlags.UNSWIMABLE;
		}
	}

	private CUnit ship(final float x, final float y) {
		final CUnit ship = unit(x, y, MovementType.FLOAT);
		ship.add(this.game, new CAbilityCargoHold(this.nextHandleId++, ID, ID, 8, 0.5f, 150f, 250f,
				EnumSet.of(CTargetType.GROUND)));
		ship.add(this.game, new CAbilityLoad(this.nextHandleId++, ID, ID, 250f, new HashSet<>()));
		return ship;
	}

	/** Steps until everyone is aboard, -1 when somebody never is. */
	private int stepsUntilAboard(final int limit, final CUnit... passengers) {
		for (int i = 0; i <= limit; i++) {
			boolean all = true;
			for (final CUnit passenger : passengers) {
				all &= passenger.isLoaded();
			}
			if (all) {
				return i;
			}
			steps(1);
		}
		return -1;
	}

	@Test
	void aPassengerFarInlandAndTheShipMeetAtTheCoast() {
		coast(30);
		final CUnit ship = ship(300, 1000);
		final CUnit footman = footman(3600, 1000);
		footman.order(this.game, OrderIds.smart, ship);
		assertTrue(stepsUntilAboard(800, footman) >= 0, "footman " + footman.getX() + " ship " + ship.getX());
	}

	@Test
	void theShipFetchesTheNearestPassengerFirst() {
		coast(60);
		final CUnit ship = ship(300, 2000);
		final CUnit far = footman(2000, 400);
		final CUnit near = footman(2000, 2000);
		final CUnit last = footman(2000, 3600);
		for (final CUnit passenger : new CUnit[] { far, near, last }) {
			passenger.order(this.game, OrderIds.smart, ship);
		}
		assertEquals(last, ship.getCurrentOrder().getTarget(this.game));
		steps(10);
		assertEquals(near, ship.getCurrentOrder().getTarget(this.game));
		assertTrue(stepsUntilAboard(400, near) >= 0);
		assertEquals(2000, ship.getY(), 160);
		assertTrue(stepsUntilAboard(400, far, near, last) >= 0);
	}

	/** The shore is just within range of the ship, and some of the group stop a little short of it. */
	@Test
	void aGroupGetsAboardWhateverTheDistanceOfTheShipFromTheShore() {
		coast(60);
		for (int away = 110; away <= 280; away += 5) {
			final CUnit ship = ship(1920 - away, 2000);
			final CUnit[] group = new CUnit[6];
			for (int i = 0; i < group.length; i++) {
				group[i] = footman(2200 + ((i % 3) * 64), 2100 + ((i / 3) * 64));
			}
			for (final CUnit unit : group) {
				unit.order(this.game, OrderIds.smart, ship);
			}
			assertTrue(stepsUntilAboard(600, group) >= 0, "from " + away);
			for (final CUnit unit : group) {
				this.inOrder.remove(unit);
			}
			this.inOrder.remove(ship);
			this.game.getWorldCollision().removeUnit(ship);
		}
	}

	/** Counts how often a cell is looked at. */
	private static final class CountingGrid extends PathingGrid {
		private int looks;

		private CountingGrid(final War3MapWpm wpm) throws IOException {
			super(wpm, new float[] { 0, 0 });
		}

		@Override
		public boolean isCellPathable(final int x, final int y, final MovementType pathingType,
				final float collisionSize) {
			this.looks++;
			return super.isCellPathable(x, y, pathingType, collisionSize);
		}
	}

	private CountingGrid countLooks() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(this.pathing);
		final CountingGrid grid = new CountingGrid(wpm);
		TestObjects.set(this.game, "pathingGrid", grid);
		return grid;
	}

	/** The water and the land are looked over once for all of them. */
	@Test
	void aGroupOrderedAboardAFarShipCostsLittleMoreThanOneUnit() throws IOException {
		coast(60);
		final CountingGrid grid = countLooks();
		final CUnit ship = ship(300, 2000);
		final List<CUnit> group = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			group.add(footman(2300 + (64 * i), 3000));
		}
		grid.looks = 0;
		group.get(0).order(this.game, OrderIds.smart, ship);
		final int one = grid.looks;
		for (final CUnit passenger : group.subList(1, 6)) {
			passenger.order(this.game, OrderIds.smart, ship);
		}
		assertTrue(grid.looks < (2 * one), one + " looks for one unit, " + grid.looks + " for six");
	}

	/** On grounds of all kinds, that also change, the place found is the one a search from the unit's cell finds first. */
	@Test
	void theNearestPlaceIsTheOneASearchFromTheUnitFindsFirst() throws IOException {
		final Random random = new Random(7);
		int elsewhere = 0;
		int changed = 0;
		for (int round = 0; round < 12; round++) {
			for (int i = 0; i < this.pathing.length; i++) {
				this.pathing[i] = PathingFlags.UNSWIMABLE;
			}
			for (int block = 0; block < (round * 25); block++) {
				final int x = random.nextInt(CELLS - 12);
				final int y = random.nextInt(CELLS - 12);
				final int width = 1 + random.nextInt(12);
				final int height = 1 + random.nextInt(12);
				for (int cell = 0; cell < (width * height); cell++) {
					this.pathing[((y + (cell / width)) * CELLS) + x + (cell % width)] = PathingFlags.UNWALKABLE;
				}
			}
			final PathingGrid grid = countLooks();
			final CUnit[] walkers = { footman(0, 0), footman(0, 0), unit(0, 0, MovementType.FLOAT) };
			TestObjects.set(walkers[1].getUnitType(), "collisionSize", 32f);
			for (int ask = 0; ask < 60; ask++) {
				final CUnit walker = walkers[random.nextInt(3)];
				TestObjects.set(walker, "x", random.nextInt(CELLS * 4) * 8f);
				TestObjects.set(walker, "y", random.nextInt(CELLS * 4) * 8f);
				// Corners and centres of cells, which several places are as near to.
				final float goalX = random.nextInt(CELLS * 2) * 16f;
				final float goalY = random.nextInt(CELLS * 2) * 16f;
				if (random.nextInt(10) == 0) {
					final int x = random.nextInt(CELLS);
					final int y = random.nextInt(CELLS);
					grid.setCellPathing(x, y, random.nextBoolean() ? PathingFlags.UNWALKABLE : PathingFlags.UNSWIMABLE);
					changed++;
				}
				final float[] expected = nearestOneByOne(grid, walker, goalX, goalY);
				final float[] found = CargoReach.nearestReachable(this.game, walker, goalX, goalY);
				assertEquals(expected[0] + " " + expected[1], found[0] + " " + found[1], round + " " + ask);
				elsewhere += (found[0] != goalX) || (found[1] != goalY) ? 1 : 0;
			}
		}
		assertTrue((elsewhere > 200) && (elsewhere < 600), "elsewhere " + elsewhere);
		assertTrue(changed > 30);
	}

	private static float[] nearestOneByOne(final PathingGrid grid, final CUnit unit, final float goalX,
			final float goalY) {
		final int[] stepX = { 1, -1, 0, 0, 1, 1, -1, -1 };
		final int[] stepY = { 0, 0, 1, -1, 1, -1, 1, -1 };
		final int start = (grid.getCellY(unit.getY()) * CELLS) + grid.getCellX(unit.getX());
		final int goal = (grid.getCellY(goalY) * CELLS) + grid.getCellX(goalX);
		final Set<Integer> seen = new HashSet<>(Set.of(start));
		final List<Integer> cells = new ArrayList<>(List.of(start));
		float[] best = { unit.getX(), unit.getY() };
		double bestDistance = squared(best[0] - goalX, best[1] - goalY);
		for (int head = 0; head < cells.size(); head++) {
			final int x = cells.get(head) % CELLS;
			final int y = cells.get(head) / CELLS;
			if (cells.get(head) == goal) {
				return new float[] { goalX, goalY };
			}
			final double distance = squared(grid.getWorldX(x) - goalX, grid.getWorldY(y) - goalY);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = head == 0 ? best : new float[] { grid.getWorldX(x), grid.getWorldY(y) };
			}
			for (int i = 0; i < 8; i++) {
				final int nextX = x + stepX[i];
				final int nextY = y + stepY[i];
				if ((nextX >= 0) && (nextY >= 0) && (nextX < CELLS) && (nextY < CELLS)
						&& grid.isCellPathable(nextX, nextY, unit.getMovementType(), unit.getUnitType().getCollisionSize())
						&& seen.add((nextY * CELLS) + nextX)) {
					cells.add((nextY * CELLS) + nextX);
				}
			}
		}
		return best;
	}

	private static double squared(final double x, final double y) {
		return (x * x) + (y * y);
	}

	/** Rock behind the coast keeps the two apart, so neither can walk to where the ship takes the other aboard. */
	@Test
	void theShipGoesOnToThePassengerThatCannotWalkToIt() {
		coast(60);
		for (int cell = 60; cell < CELLS; cell++) {
			this.pathing[(64 * CELLS) + cell] = PathingGrid.PathingFlags.UNWALKABLE
					| PathingGrid.PathingFlags.UNSWIMABLE;
		}
		final CUnit ship = ship(300, 1000);
		final CUnit north = footman(2000, 3600);
		final CUnit south = footman(2000, 600);
		north.order(this.game, OrderIds.smart, ship);
		south.order(this.game, OrderIds.smart, ship);
		assertTrue(stepsUntilAboard(1200, north, south) >= 0, "north " + north.isLoaded() + " south " + south.isLoaded());
	}

	@Test
	void aShipStoppedOnItsWayIsNotCalledBackByTheOthers() {
		coast(60);
		final CUnit ship = ship(300, 2000);
		final CUnit near = footman(2000, 2000);
		final CUnit far = footman(2000, 3600);
		near.order(this.game, OrderIds.smart, ship);
		far.order(this.game, OrderIds.smart, ship);
		steps(30);
		ship.order(this.game, OrderIds.stop, null);
		steps(1);
		final float x = ship.getX();
		steps(60);
		assertEquals(x, ship.getX());
		assertEquals(0, orderOf(ship));
	}

	@Test
	void aShipSentAwayStaysWhereItWasSent() {
		coast(60);
		final CUnit ship = ship(1500, 2000);
		final CUnit near = footman(2000, 2000);
		final CUnit far = footman(3900, 2000);
		near.order(this.game, OrderIds.smart, ship);
		far.order(this.game, OrderIds.smart, ship);
		assertTrue(stepsUntilAboard(200, near) >= 0);
		ship.order(this.game, OrderIds.move, at(200, 2000));
		steps(300);
		assertFalse(far.isLoaded());
		assertEquals(200, ship.getX(), 64);
	}

	/** Measured on 1.29 with six passengers, by the shore already and after a way. */
	@Test
	void aShipToldToUnloadAllPutsThemAllAshoreInOneStep() {
		coast(60);
		for (final float x : new float[] { 1700, 400 }) {
			final CUnit ship = ship(x, 1000);
			ship.add(this.game, new CAbilityDrop(this.nextHandleId++, ID, ID, 250f));
			final CUnit[] passengers = new CUnit[6];
			for (int i = 0; i < passengers.length; i++) {
				passengers[i] = footman(2500, 3000);
			}
			load(ship, passengers);
			assertTrue(ship.order(this.game, OrderIds.unloadall, at(3000, 1000)));
			int steps = 0;
			while (passengers[0].isLoaded() && (steps < 400)) {
				steps(1);
				steps++;
			}
			assertEquals(x == 1700, steps == 0, "steps until the first is ashore: " + steps);
			for (final CUnit passenger : passengers) {
				assertFalse(passenger.isLoaded());
			}
			assertTrue(ship.getCargoData().isEmpty());
			ship.setPoint(100, 3900, this.game.getWorldCollision(), this.game.getRegionManager());
		}
	}

	@Test
	void aShipUnderWayLooksEveryHalfSecondWhetherItCanUnload() {
		coast(60);
		final Set<Integer> late = new HashSet<>();
		for (int nearer = 0; nearer < 135; nearer += 27) {
			final CUnit ship = ship(400 + nearer, 1000);
			ship.add(this.game, new CAbilityDrop(this.nextHandleId++, ID, ID, 250f));
			final CUnit footman = footman(2500, 3000);
			load(ship, footman);
			assertTrue(ship.order(this.game, OrderIds.unloadall, at(3000, 1000)));
			final int ordered = this.game.getGameTurnTick();
			float inReachX = 0;
			while (footman.isLoaded() && (this.game.getGameTurnTick() < (ordered + 400))) {
				steps(1);
				if ((inReachX == 0) && ((ship.getX() + 250) >= 1920)) {
					inReachX = ship.getX();
				}
			}
			assertFalse(footman.isLoaded());
			assertEquals(0, (this.game.getGameTurnTick() - ordered) % 10, "steps after the order");
			assertTrue((ship.getX() - inReachX) < 136, "ship " + ship.getX() + " in reach at " + inReachX);
			late.add(Math.round(ship.getX() - inReachX));
			ship.setPoint(100, 3900, this.game.getWorldCollision(), this.game.getRegionManager());
		}
		assertTrue(late.size() > 2, "always in reach at the same step: " + late);
	}

	/** Water is '~', rock '#', all else land; a character is a square of four by four cells, the first row the lowest. */
	private void draw(final String... rows) {
		for (int y = 0; y < CELLS; y++) {
			for (int x = 0; x < CELLS; x++) {
				final char ground = rows[y / 4].charAt(x / 4);
				this.pathing[(y * CELLS) + x] = ground == '~' ? PathingFlags.UNWALKABLE
						: ground == '#' ? (short) (PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE)
								: PathingFlags.UNSWIMABLE;
			}
		}
	}

	private static String[] rows(final IntFunction<String> row) {
		return IntStream.range(0, CELLS / 4).mapToObj(row).toArray(String[]::new);
	}

	private float[] shore(final CUnit passenger, final CUnit ship) {
		return CargoReach.nearestShore(this.game, passenger, ship, 150f);
	}

	private boolean standsThere(final float[] point, final CUnit unit) {
		return this.game.getPathingGrid().isPathable(point[0], point[1], MovementType.FOOT,
				unit.getUnitType().getCollisionSize());
	}

	@Test
	void onAStraightShoreItHeadsStraightForTheWater() {
		draw(rows(row -> "~".repeat(12) + ".".repeat(20)));
		final CUnit ship = ship(300, 2000);
		final CUnit footman = footman(3400, 2000);
		final float[] shore = shore(footman, ship);
		assertEquals(12 * 128, shore[0], 64);
		assertEquals(2000, shore[1], 64);
		assertTrue(standsThere(shore, footman));
		footman.order(this.game, OrderIds.smart, ship);
		assertTrue(stepsUntilAboard(500, footman) >= 0);
	}

	/** The ship lies farther along the coast: the way straight to it meets the water beside the footman. */
	@Test
	void withTheWaterCloseByItBoardsWhereTheShoreIsNearestTheShip() {
		coast(50);
		final CUnit ship = ship(1430, 2200);
		final CUnit footman = footman(1800, 1800);
		assertTrue(shore(footman, ship)[1] > 2100);
		footman.order(this.game, OrderIds.smart, ship);
		steps(12);
		assertTrue(footman.getY() > 1810, "it still stands at " + footman.getY());
		assertTrue(stepsUntilAboard(100, footman) >= 0);
	}

	/** Sailing to the water where the way of the footman meets it the ship would need 0.15 s longer. */
	@Test
	void theShipFromAfarSailsToTheWaterBesideIt() {
		coast(50);
		final CUnit ship = ship(780, 2400);
		final CUnit footman = footman(1800, 1800);
		TestObjects.set(ship.getCargoData(), "castRange", 200f);
		footman.order(this.game, OrderIds.smart, ship);
		steps(20);
		assertEquals(1800, footman.getX());
		final int steps = 20 + stepsUntilAboard(100, footman);
		assertTrue((steps >= 74) && (steps <= 76), "aboard after " + steps);
	}

	/** The arm of the sea lies on the way, the open sea behind it is nearer the ship. */
	@Test
	void atABayItBoardsWhereItsWayFirstMeetsTheWater() {
		draw(rows(row -> (row >= 14) && (row < 18) ? "~".repeat(24) + ".".repeat(8) : "~".repeat(8) + ".".repeat(24)));
		final CUnit ship = ship(300, 2000);
		final CUnit footman = footman(3900, 2000);
		final float[] shore = shore(footman, ship);
		assertEquals(24 * 128, shore[0], 64);
		assertEquals(2000, shore[1], 64);
		footman.order(this.game, OrderIds.smart, ship);
		assertTrue(stepsUntilAboard(500, footman) >= 0);
		assertTrue(footman.getX() > 2900, "it boarded at " + footman.getX());
	}

	/** Water more than 56 cells away, which the search round the passenger never saw. */
	@Test
	void theShoreMayBeFartherThanAWindowRoundThePassenger() {
		coast(20);
		final float[] shore = shore(footman(3900, 2000), ship(300, 2000));
		assertEquals(20 * 32, shore[0], 64);
	}

	@Test
	void fromAnIslandWithoutAWayItGivesUpAfterFiveTries() {
		draw(rows(row -> (row >= 12) && (row < 20) ? "~".repeat(12) + "########...########" + "~"
				: "~".repeat(12) + "#".repeat(19) + "~"));
		final CUnit ship = ship(300, 2000);
		final CUnit footman = footman(2720, 2000);
		assertEquals(footman.getX(), shore(footman, ship)[0]);
		footman.order(this.game, OrderIds.smart, ship);
		int stood = 0;
		int steps = 0;
		while ((orderOf(ship) != 0) && (steps < 1000)) {
			final float ships = ship.getX();
			final float footmans = footman.getX();
			steps(1);
			steps++;
			stood = (ship.getX() == ships) && (footman.getX() == footmans) ? stood + 1 : 0;
		}
		assertTrue(steps < 1000, "still at it");
		steps(2);
		assertEquals(0, orderOf(ship));
		assertEquals(0, orderOf(footman));
		assertFalse(footman.isLoaded());
		assertTrue((stood >= 50) && (stood <= 62), "both stood for " + stood);
	}

	@Test
	void whoseShipSailsOffStopsAndIsFetchedWhenCalledAgain() {
		coast(40);
		final CUnit ship = ship(300, 600);
		final CUnit footman = footman(3600, 600);
		footman.order(this.game, OrderIds.smart, ship);
		steps(40);
		ship.order(this.game, OrderIds.move, at(300, 3400));
		steps(2);
		assertEquals(0, orderOf(footman));
		final float x = footman.getX();
		steps(260);
		assertEquals(x, footman.getX());
		assertEquals(3400, ship.getY(), 64);
		footman.order(this.game, OrderIds.smart, ship);
		assertTrue(stepsUntilAboard(600, footman) >= 0);
		assertTrue(footman.getY() > 1000, "farther along the coast at " + footman.getY());
	}

	@Test
	void aLargePassengerFindsTheShoreItFitsOnAndTheSmallOneGoesThroughTheGap() {
		draw(rows(row -> "~".repeat(8) + ".".repeat(8) + "#" + ".".repeat(15)));
		// A gap two cells wide right on the way, one of eight cells farther off.
		for (int x = 64; x < 68; x++) {
			for (int y = 62; y < 64; y++) {
				this.pathing[(y * CELLS) + x] = PathingFlags.UNSWIMABLE;
			}
			for (int y = 88; y < 96; y++) {
				this.pathing[(y * CELLS) + x] = PathingFlags.UNSWIMABLE;
			}
		}
		final CUnit ship = ship(300, 2016);
		final CUnit small = footman(3000, 2016);
		final CUnit large = footman(3000, 2300);
		TestObjects.set(large.getUnitType(), "collisionSize", 48f);
		for (final CUnit passenger : new CUnit[] { small, large }) {
			final float[] shore = shore(passenger, ship);
			assertTrue(shore[0] < 1500, "past the rock " + shore[0]);
			assertTrue(standsThere(shore, passenger));
		}
		small.order(this.game, OrderIds.smart, ship);
		large.order(this.game, OrderIds.smart, ship);
		assertTrue(stepsUntilAboard(1500, small, large) >= 0, small.isLoaded() + " " + large.isLoaded());
	}

	/** Every unit is written, read again and takes the place of the one it was written from. */
	@SuppressWarnings("unchecked")
	private void saveAndLoad() throws IOException {
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(new ArrayList<>(this.inOrder));
		}
		final List<CUnit> loaded;
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			loaded = (List<CUnit>) new SavedObjectGraph.Reader(new Rules(), writer.finishTable(), bodies).readRoot();
		}
		final Map<Integer, CAbility> abilities = new HashMap<>();
		TestObjects.set(this.game, "handleIdToAbility", abilities);
		this.inOrder.forEach(this.game.getWorldCollision()::removeUnit);
		this.inOrder.clear();
		for (final CUnit unit : loaded) {
			unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
			this.inOrder.add(unit);
			this.units.put(unit.getHandleId(), unit);
			for (final CAbility ability : unit.getAbilities()) {
				abilities.put(ability.getHandleId(), ability);
			}
			this.game.getWorldCollision().addUnit(unit);
		}
	}

	private String trace(final int scene, final int savedAt) throws IOException {
		final CUnit zeppelin = zeppelin(600, 1000);
		final CUnit footman = footman(1800, 1000);
		final CUnit rifleman = footman(700, 1000);
		if (scene == 0) {
			footman.order(this.game, OrderIds.smart, zeppelin);
		}
		else if (scene == 1) {
			zeppelin.order(this.game, OrderIds.load, footman);
		}
		else if (scene == 2) {
			load(zeppelin, footman, rifleman);
			zeppelin.order(this.game, OrderIds.unloadall, at(1200, 1000));
		}
		else if (scene == 3) {
			burrow(1500, 1500).order(this.game, OrderIds.battlestations, null);
		}
		else {
			coast(60);
			zeppelin.setPoint(3000, 3000, this.game.getWorldCollision(), this.game.getRegionManager());
			footman.setPoint(2000, 400, this.game.getWorldCollision(), this.game.getRegionManager());
			rifleman.setPoint(2000, 1000, this.game.getWorldCollision(), this.game.getRegionManager());
			final CUnit ship = ship(1000, 1500);
			rifleman.order(this.game, OrderIds.smart, ship);
			footman.order(this.game, OrderIds.smart, ship);
		}
		final StringBuilder trace = new StringBuilder();
		for (int i = 0; i < 200; i++) {
			if (i == savedAt) {
				saveAndLoad();
			}
			steps(1);
			for (final CUnit unit : this.inOrder) {
				trace.append(unit.getX()).append(',').append(unit.getY()).append(unit.isLoaded() ? " aboard " : " ");
			}
			trace.append('\n');
		}
		return trace.toString();
	}

	@Test
	void boardingAndUnloadingGoOnAfterALoadAsWithoutIt() throws IOException {
		for (int scene = 0; scene < 5; scene++) {
			final String played = new CargoScenarioTest().trace(scene, -1);
			assertTrue(played.contains(" aboard"), "scene " + scene);
			for (final int savedAt : new int[] { 1, 20, 43, 47, 120 }) {
				assertEquals(played, new CargoScenarioTest().trace(scene, savedAt), "scene " + scene + " at " + savedAt);
			}
		}
	}

	@Test
	void aMeatWagonDropsItsCorpsesOneByOneInTheOrderTheyWentInUntilItIsSentAway() {
		final CUnit wagon = unit(1000, 1000, MovementType.FOOT);
		final CAbilityCargoHoldCorpses hold = new CAbilityCargoHoldCorpses(this.nextHandleId++, ID, ID, 8, 0.5f, 100f,
				EnumSet.of(CTargetType.GROUND));
		wagon.add(this.game, hold);
		wagon.add(this.game, new CAbilityDropCorpses(this.nextHandleId++, ID));
		final List<CUnit> corpses = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			final CUnit corpse = footman(1100 + (i * 64), 1000);
			corpse.kill(this.game);
			hold.addCorpse(this.game, wagon, corpse);
			corpses.add(corpse);
		}
		assertTrue(wagon.order(this.game, OrderIds.unloadallcorpses, null));
		final List<CUnit> out = new ArrayList<>();
		for (int i = 0; (i < 60) && (out.size() < 2); i++) {
			steps(1);
			for (final CUnit corpse : corpses) {
				if (!corpse.isLoaded() && !out.contains(corpse)) {
					out.add(corpse);
					assertEquals(3 - out.size(), hold.getCargoCount());
					assertTrue(corpse.distance(wagon) < 200, "beside the wagon");
				}
			}
		}
		assertEquals(corpses.subList(0, 2), out);
		wagon.order(this.game, OrderIds.move, at(2000, 1000));
		steps(60);
		assertEquals(1, hold.getCargoCount());
	}

	@Test
	void aPassengerTakesNoOrders() {
		final CUnit zeppelin = zeppelin(1000, 1000);
		final CUnit footman = footman(1060, 1000);
		load(zeppelin, footman);
		assertFalse(footman.order(this.game, OrderIds.move, at(3000, 1000)));
		steps(20);
		assertEquals(OrderIds.stop, orderOf(footman));
		assertEquals(zeppelin, footman.getLoadedIn());
	}
}
