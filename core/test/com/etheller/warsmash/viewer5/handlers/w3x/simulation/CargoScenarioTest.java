package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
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
		else {
			burrow(1500, 1500).order(this.game, OrderIds.battlestations, null);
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
		for (int scene = 0; scene < 4; scene++) {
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
