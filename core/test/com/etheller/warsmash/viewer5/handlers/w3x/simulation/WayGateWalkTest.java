package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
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
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionTriggerEnter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** Ways that lead through Way Gates, walked by real units. */
class WayGateWalkTest {
	private static final int CELLS_X = 96;
	private static final int CELLS_Y = 320;
	private static final float CELL = 32;
	private static final int PLAYERS = 16;
	private static final int COMPUTER = 1;
	/** Where the first gate stands, and how far from it the second. */
	private static final float X = 1000;
	private static final float Y = 1000;
	private static final float FAR = 8000;
	private static final War3ID FOOTMAN = War3ID.fromString("hfoo");

	private CSimulation game;
	private PathingGrid grid;
	private final List<CUnit> walkers = new ArrayList<>();
	private final Map<Integer, CUnit> byHandleId = new HashMap<>();
	private int nextHandleId = 1;

	private void setUp(final boolean river) throws IOException {
		this.walkers.clear();
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS_X;
		wpm.getSize()[1] = CELLS_Y;
		final short[] pathing = new short[CELLS_X * CELLS_Y];
		if (river) {
			for (int x = 0; x < CELLS_X; x++) {
				pathing[(150 * CELLS_X) + x] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
				pathing[(151 * CELLS_X) + x] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
			}
		}
		wpm.setPathing(pathing);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		final Rectangle world = new Rectangle(0, 0, CELLS_X * CELL, CELLS_Y * CELL);
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "handleIdToUnit", this.byHandleId);
		TestObjects.set(this.game, "handleIdToDestructable", new HashMap<>());
		TestObjects.set(this.game, "handleIdToItem", new HashMap<>());
		TestObjects.set(this.game, "terrainData", new CTerrainData(CTerrainDataTest.map((CELLS_X / 4) + 1,
				(CELLS_Y / 4) + 1, (column, row) -> 2, (column, row) -> 0, (column, row) -> 0), 'L'));
		TestObjects.set(this.game, "spellEffectListeners", new ArrayList<>());
		TestObjects.set(this.game, "wayGates", new CWayGates());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "units", new ArrayList<CUnit>());
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<Runnable>());
		TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(world, 64f));
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "daytime", true);
		TestObjects.set(this.game, "regionManager", new CRegionManager(world, this.grid));
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		final CUnitData unitData = TestObjects.allocate(CUnitData.class);
		TestObjects.set(unitData, "unitData", new DataTable(null));
		TestObjects.set(this.game, "unitData", unitData);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(player, "disabledAbilities", new HashSet<>());
			TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(this.grid));
			TestObjects.set(player, "mapControl", (i == COMPUTER) ? CMapControl.COMPUTER : CMapControl.USER);
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = i == j ? EnumSet.of(CAllianceType.PASSIVE) : EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[players.size()]);
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private CUnit unit(final int owner, final float x, final float y, final PathingGrid.MovementType movementType,
			final float collisionSize) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "turnRate", 0.6f);
		TestObjects.set(type, "propWindow", 60f);
		TestObjects.set(type, "lifeRegenType", CRegenType.NONE);
		TestObjects.set(type, "movementType", movementType);
		TestObjects.set(type, "collisionSize", collisionSize);
		final CUnit unit = new CUnit(this.nextHandleId++, owner, x, y, 400f, FOOTMAN, 0f, 0f, 400, 0f, 0, 270, 522, 0,
				type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.orders.currentBehavior = unit.getStopBehavior();
		this.game.getUnits().add(unit);
		this.byHandleId.put(unit.getHandleId(), unit);
		return unit;
	}

	private CUnit walker(final int owner, final float x, final float y, final float collisionSize) {
		final CUnit unit = unit(owner, X + x, Y + y, PathingGrid.MovementType.FOOT, collisionSize);
		unit.add(this.game, new CAbilityMove(this.nextHandleId++));
		this.game.getWorldCollision().addUnit(unit);
		this.walkers.add(unit);
		return unit;
	}

	private CUnit gate(final float x, final float y, final float width, final float height) {
		final CUnit gate = unit(PLAYERS - 1, X + x, Y + y, PathingGrid.MovementType.DISABLED, 0);
		final CAbilityWayGate ability = new CAbilityWayGate(this.nextHandleId++, War3ID.fromString("Awrp"));
		TestObjects.set(ability, "teleportAreaWidth", width);
		TestObjects.set(ability, "teleportAreaHeight", height);
		TestObjects.set(ability, "range", Math.min(width, height) / 2);
		gate.add(this.game, ability);
		return gate;
	}

	private static CAbilityWayGate ability(final CUnit gate) {
		return gate.getFirstAbilityOfType(CAbilityWayGate.class);
	}

	/** A gate at the first place that leads to the second. */
	private CUnit openGate(final float x, final float y, final float toX, final float toY) {
		final CUnit gate = gate(x, y, 400, 400);
		ability(gate).setDestination(new AbilityPointTarget(X + toX, Y + toY));
		ability(gate).setGateEnabled(true);
		return gate;
	}

	private void order(final CUnit unit, final int orderId, final float x, final float y) {
		assertTrue(unit.order(this.game, orderId, new AbilityPointTarget(X + x, Y + y)));
	}

	/** Runs until all have stopped; returns the steps it took. */
	private int walk(final int most) {
		for (int tick = 0; tick < most; tick++) {
			boolean stand = true;
			for (final CUnit walker : this.walkers) {
				stand &= walker.getCurrentBehavior() == walker.getStopBehavior();
			}
			if (stand) {
				return tick;
			}
			step();
		}
		return most;
	}

	private void step() {
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
		for (final CUnit walker : this.walkers) {
			CUnitUpdate.update(walker, this.game);
		}
		for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
			if (processor != null) {
				processor.update(this.game);
			}
		}
		final TwoStagePathing twoStage = (TwoStagePathing) TestObjects.get(this.game, "twoStagePathing");
		if (twoStage != null) {
			twoStage.update(this.game);
		}
	}

	private void switchOnTwoStagePathing() {
		TestObjects.set(this.game, "twoStagePathing",
				new TwoStagePathing(this.grid, this.game.getWorldCollision(), PLAYERS));
	}

	@Test
	void theTwoStageSearchLeadsThroughGates() throws IOException {
		for (final float collision : new float[] { 16, 32 }) {
			setUp(true);
			switchOnTwoStagePathing();
			openGate(0, 0, 0, FAR);
			final CUnit footman = walker(0, 1500, 3000, collision);
			order(footman, OrderIds.move, 1500, 5000);
			walk(3000);
			assertAt(footman, 1500, 5000);
			assertTrue(footman.getMoveBehavior().getLongWay().getGoal() != null);
		}
		setUp(true);
		switchOnTwoStagePathing();
		openGate(0, 0, 1500, 2000);
		openGate(1500, 2500, 0, FAR);
		final CUnit footman = walker(0, 0, 500, 16);
		order(footman, OrderIds.move, 0, FAR + 500);
		assertTrue(walk(3000) < 200);
		assertAt(footman, 0, FAR + 500);
	}

	private static void assertAt(final CUnit unit, final float x, final float y) {
		assertAt(unit, x, y, 20);
	}

	private static void assertAt(final CUnit unit, final float x, final float y, final float slack) {
		assertTrue(Math.hypot(unit.getX() - X - x, unit.getY() - Y - y) <= slack,
				"stands at " + (unit.getX() - X) + "," + (unit.getY() - Y));
	}

	/** Orders a unit that stands so from the gate past the point it leads to, 2192 south of it; whether it jumped. */
	private boolean takesGateToTheSouth(final float x, final float y, final float collision, final int owner)
			throws IOException {
		setUp(false);
		openGate(0, 4000, -16, 4000 - 2192);
		final CUnit footman = walker(owner, x, 4000 + y, collision);
		order(footman, OrderIds.move, 152, 4000 - 2568);
		boolean jumped = false;
		float lastY = footman.getY();
		for (int i = 0; (i < 600) && (footman.getCurrentBehavior() != footman.getStopBehavior()); i++) {
			step();
			jumped |= (lastY - footman.getY()) > 500;
			lastY = footman.getY();
		}
		assertAt(footman, 152, 4000 - 2568);
		return jumped;
	}

	/** Measured on 1.29: only a search that comes to the gate before its goal leads through it. */
	@Test
	void aPointOrderLeadsThroughAGateTheSearchComesTo() throws IOException {
		for (final float collision : new float[] { 16, 31, 32, 48 }) {
			for (final int owner : new int[] { 0, COMPUTER }) {
				assertFalse(takesGateToTheSouth(552, 32, collision, owner), "from the east " + collision);
				assertFalse(takesGateToTheSouth(-48, -568, collision, owner), "from the south " + collision);
				assertTrue(takesGateToTheSouth(-48, 632, collision, owner), "from the north " + collision);
				if (collision != 32) {
					// the units of this size search over cell centers, where the goal is taken out before the gate
					assertTrue(takesGateToTheSouth(-648, 32, collision, owner), "from the west " + collision);
				}
				assertTrue(takesGateToTheSouth(0, 0, collision, owner), "from the gate " + collision);
				assertTrue(takesGateToTheSouth(-150, 100, collision, owner), "from beside the gate " + collision);
			}
		}
	}

	/** Maps often send a unit on from a region at the far side of a gate; that runs in the middle of the jump. */
	@Test
	void anOrderFromARegionBehindTheGateIsFollowed() throws IOException {
		for (final int orderId : new int[] { OrderIds.move, OrderIds.stop }) {
			setUp(false);
			openGate(0, 0, 0, FAR);
			final CUnit footman = walker(0, 0, 0, 16);
			final CRegion region = new CRegion();
			region.addRect(new Rectangle((X - 200), (Y + FAR) - 200, 400, 400), this.game.getRegionManager());
			region.getEnterTriggers().add(new CRegionTriggerEnter(null, null, null) {
				@Override
				public void fire(final CUnit unit, final CRegion entered) {
					if (orderId == OrderIds.move) {
						order(unit, orderId, 400, FAR);
					}
					else {
						assertTrue(unit.order(WayGateWalkTest.this.game, orderId, null));
					}
				}
			});
			order(footman, OrderIds.move, 0, FAR + 600);
			assertTrue(walk(300) < 300, "stops");
			if (orderId == OrderIds.move) {
				assertAt(footman, 400, FAR);
			}
			else {
				assertAt(footman, 0, FAR, 40);
			}
		}
	}

	/** A region the unit comes into on its way or with the step that would have ended its move. */
	@Test
	void anOrderFromARegionOnTheWayIsFollowed() throws IOException {
		for (final int orderId : new int[] { OrderIds.move, OrderIds.stop }) {
			for (int edge = 300; edge <= 600; edge += edge < 560 ? 130 : 2) {
				setUp(false);
				final CUnit footman = walker(0, 0, 0, 16);
				final CRegion region = new CRegion();
				region.addRect(new Rectangle(X - 200, Y + edge, 400, 400), this.game.getRegionManager());
				final int[] fired = new int[1];
				region.getEnterTriggers().add(new CRegionTriggerEnter(null, null, null) {
					@Override
					public void fire(final CUnit unit, final CRegion entered) {
						if (fired[0]++ > 0) {
							return;
						}
						if (orderId == OrderIds.move) {
							order(unit, orderId, 400, 300);
						}
						else {
							assertTrue(unit.order(WayGateWalkTest.this.game, orderId, null));
						}
					}
				});
				order(footman, OrderIds.move, 0, 600);
				assertTrue(walk(300) < 300, "stops, edge " + edge);
				if (fired[0] == 0) {
					assertTrue(edge > 580, "comes into the region at " + edge);
				}
				else if (orderId == OrderIds.move) {
					assertAt(footman, 400, 300);
				}
				else {
					assertAt(footman, 0, edge, 48);
				}
			}
		}
	}

	@Test
	void aUnitComesOutACellEastOfTheDestination() throws IOException {
		setUp(false);
		final CUnit gate = openGate(0, 0, 0, FAR);
		final CUnit footman = walker(0, 0, 0, 16);
		assertTrue(ability(gate).teleport(this.game, gate, footman));
		assertAt(footman, 32, FAR, 0.01f);
		final CUnit second = walker(0, 0, 0, 16);
		assertTrue(ability(gate).teleport(this.game, gate, second));
		assertAt(second, 32, FAR, 64);
		assertTrue(second.distance(footman) > 0);
	}

	/** Only headway on foot sets the count back: a blocked unit could else go to and fro through a pair without end. */
	@Test
	void aGateDoesNotSetBackTheCountOfSearches() throws IOException {
		setUp(false);
		openGate(0, 0, 0, FAR);
		final CUnit footman = walker(0, 0, 0, 16);
		order(footman, OrderIds.move, 0, FAR + 300);
		for (int i = 0; (i < 20) && (footman.getY() < (Y + (FAR / 2))); i++) {
			TestObjects.set(footman.getMoveBehavior(), "searchCycles", 3);
			step();
		}
		assertTrue(footman.getY() >= (Y + (FAR / 2)), "does not go through");
		assertEquals(3, TestObjects.get(footman.getMoveBehavior(), "searchCycles"));
	}

	/** The searches of a crowd round a point that standing units have closed, with a gate far from it and without. */
	private long pointsLookedAtByACrowd(final boolean gate) throws IOException, ReflectiveOperationException {
		setUp(false);
		if (gate) {
			openGate(0, 4000, 1000, 6000);
		}
		for (int i = 0; i < 16; i++) {
			final CUnit standing = unit(0, X + (float) (Math.cos((i * Math.PI) / 8) * 130),
					Y + 1500 + (float) (Math.sin((i * Math.PI) / 8) * 130), PathingGrid.MovementType.FOOT, 31);
			this.game.getWorldCollision().addUnit(standing);
		}
		for (int i = 0; i < 24; i++) {
			order(walker(0, ((i % 6) * 70) - 175, (i / 6) * 70, 31), OrderIds.move, 0, 1500);
		}
		final Field points = PerfStats.class.getDeclaredField("pathIterations");
		points.setAccessible(true);
		final long before = points.getLong(null);
		walk(900);
		return points.getLong(null) - before;
	}

	@Test
	void aCrowdAtItsGoalSearchesNoMoreForAGateElsewhere() throws IOException, ReflectiveOperationException {
		assertEquals(pointsLookedAtByACrowd(false), pointsLookedAtByACrowd(true));
	}

	@Test
	void anOrderTheOtherWayDoesNot() throws IOException {
		setUp(false);
		openGate(0, 0, 0, FAR);
		final CUnit footman = walker(0, 600, 0, 16);
		order(footman, OrderIds.move, 900, 0);
		walk(2000);
		assertAt(footman, 900, 0);
	}

	@Test
	void aWayAcrossTheAreaDoesNot() throws IOException {
		setUp(false);
		openGate(0, 0, 0, FAR);
		final CUnit footman = walker(0, 600, 50, 32);
		order(footman, OrderIds.move, -600, 50);
		assertTrue(walk(2000) < 150);
		assertAt(footman, -600, 50);
		order(footman, OrderIds.move, -190, 0);
		walk(2000);
		assertAt(footman, -190, 0);
	}

	@Test
	void aUnitWithoutAnOrderStaysInTheArea() throws IOException {
		setUp(false);
		openGate(0, 0, 0, FAR);
		final CUnit footman = walker(0, 0, 0, 16);
		for (int i = 0; i < 100; i++) {
			step();
		}
		assertAt(footman, 0, 0);
		assertEquals(footman.getStopBehavior(), footman.getCurrentBehavior());
	}

	@Test
	void aGateThatIsOffOrLeadsNowhereIsNoWay() throws IOException {
		for (int state = 0; state < 4; state++) {
			setUp(false);
			final CUnit gate = openGate(0, 0, 0, FAR);
			if (state == 0) {
				ability(gate).setGateEnabled(false);
			}
			else if (state == 1) {
				ability(gate).setDestination(null);
			}
			else if (state == 2) {
				gate.remove(this.game, ability(gate));
			}
			else {
				TestObjects.set(gate, "life", 0f);
			}
			final CUnit footman = walker(0, 600, 0, 16);
			order(footman, OrderIds.move, 0, FAR + 300);
			final int ticks = walk(2000);
			assertAt(footman, 0, FAR + 300);
			assertTrue(ticks > 600, "on foot, but took " + ticks);
		}
	}

	@Test
	void theFarSideOfARiverIsReachedOnlyThroughTheGate() throws IOException {
		for (final float collision : new float[] { 16, 32, 48 }) {
			setUp(true);
			openGate(0, 0, 0, FAR);
			final CUnit footman = walker(0, 1500, 3000, collision);
			order(footman, OrderIds.move, 1500, 5000);
			walk(3000);
			assertAt(footman, 1500, 5000);
		}
	}

	@Test
	void withTheGateOffTheUnitStopsAtTheRiver() throws IOException {
		setUp(true);
		ability(openGate(0, 0, 0, FAR)).setGateEnabled(false);
		final CUnit footman = walker(0, 1500, 3000, 16);
		order(footman, OrderIds.move, 1500, 5000);
		walk(3000);
		assertTrue(footman.getY() < (150 * CELL), "at " + footman.getY());
		assertTrue(footman.getY() > (145 * CELL), "at " + footman.getY());
	}

	@Test
	void twoGatesInARowAreTaken() throws IOException {
		setUp(true);
		openGate(0, 0, 1500, 2000);
		openGate(1500, 2500, 0, FAR);
		final CUnit footman = walker(0, 0, 500, 16);
		order(footman, OrderIds.move, 0, FAR + 500);
		assertTrue(walk(3000) < 200);
		assertAt(footman, 0, FAR + 500);
	}

	@Test
	void aGroupGoesThrough() throws IOException {
		setUp(false);
		openGate(0, 0, 0, FAR - 1000);
		final List<CUnit> group = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			group.add(walker(0, ((i % 4) * 80) - 120, ((i / 4) * 80) - 700, 31));
		}
		for (final CUnit unit : group) {
			assertEquals(unit.getStopBehavior(), unit.getCurrentBehavior());
		}
		CGroupMove.order(this.game, group, OrderIds.move, X, Y + FAR + 500,
				(unit, x, y) -> unit.order(this.game, OrderIds.move, new AbilityPointTarget(x, y)));
		final int ticks = walk(3000);
		assertTrue(ticks < 400, "took " + ticks);
		for (final CUnit unit : group) {
			assertAt(unit, 0, FAR + 500, 450);
		}
	}

	@Test
	void aPatrolGoesToAndFroThroughBothGates() throws IOException {
		setUp(true);
		openGate(0, 0, 0, FAR - 500);
		openGate(0, FAR, 0, 500);
		final CUnit footman = walker(0, 600, 600, 16);
		order(footman, OrderIds.patrol, 600, FAR + 600);
		int turns = 0;
		boolean beyond = false;
		for (int tick = 0; tick < 2000; tick++) {
			step();
			final float toX = X + 600;
			final float toY = Y + (beyond ? 600 : (FAR + 600));
			if (Math.hypot(footman.getX() - toX, footman.getY() - toY) < 40) {
				beyond = !beyond;
				turns++;
			}
		}
		assertTrue(turns >= 6, turns + " turns");
	}

	@Test
	void aUnitUnderWayWalksRoundOnceTheGateIsGone() throws IOException {
		for (int change = 0; change < 4; change++) {
			setUp(false);
			final CUnit gate = openGate(0, 0, 0, FAR);
			final CUnit footman = walker(0, 0, -900, 16);
			order(footman, OrderIds.move, 0, FAR + 300);
			for (int i = 0; i < 30; i++) {
				step();
			}
			assertTrue(footman.getY() < (Y - 200), "past the edge of the gate");
			if (change == 0) {
				ability(gate).setGateEnabled(false);
			}
			else if (change == 1) {
				gate.remove(this.game, ability(gate));
			}
			else if (change == 2) {
				TestObjects.set(gate, "life", 0f);
			}
			else {
				ability(gate).setDestination(new AbilityPointTarget(X + 1500, Y));
			}
			for (int i = 0; i < 100; i++) {
				step();
				assertTrue(footman.getY() < (Y + 2000), "taken by a gate that is gone");
			}
			walk(3000);
			assertAt(footman, 0, FAR + 300);
		}
	}

	@Test
	void aGateSwitchedOnLaterIsTakenByTheNextOrder() throws IOException {
		setUp(false);
		final CUnit gate = openGate(0, 0, 0, FAR);
		ability(gate).setGateEnabled(false);
		final CUnit footman = walker(0, 0, -900, 16);
		order(footman, OrderIds.move, 0, FAR + 300);
		for (int i = 0; i < 20; i++) {
			step();
		}
		ability(gate).setGateEnabled(true);
		order(footman, OrderIds.move, 10, FAR + 300);
		assertTrue(walk(3000) < 120);
		assertAt(footman, 10, FAR + 300);
	}

	@Test
	void aUnitThatFollowsAnotherGoesThroughToo() throws IOException {
		setUp(true);
		openGate(0, 0, 0, FAR);
		final CUnit leader = walker(0, 1500, FAR, 16);
		final CUnit footman = walker(0, 600, 0, 16);
		assertTrue(footman.order(this.game, OrderIds.move, leader));
		for (int i = 0; i < 300; i++) {
			step();
		}
		assertAt(footman, 1500, FAR, 300);
	}

	@Test
	void anOrderOnTheGateItselfEndsBehindIt() throws IOException {
		setUp(false);
		final CUnit gate = openGate(0, 0, 0, FAR);
		final CUnit footman = walker(0, 600, 0, 16);
		assertTrue(footman.order(this.game, OrderIds.move, gate));
		walk(2000);
		assertAt(footman, 0, FAR, 40);
	}

	@Test
	void theAreaIsARectangle() throws IOException {
		setUp(false);
		final CUnit gate = gate(0, 0, 600, 200);
		ability(gate).setDestination(new AbilityPointTarget(X, Y + FAR));
		ability(gate).setGateEnabled(true);
		for (final float[] point : new float[][] { { 290, 90, 1 }, { -299, -99, 1 }, { 301, 0, 0 }, { 0, 101, 0 } }) {
			final CUnit footman = walker(0, point[0], point[1], 16);
			footman.getBoardTransportBehavior().reset(this.game, OrderIds.move, gate);
			assertEquals(point[2] == 1, footman.getBoardTransportBehavior().isWithinRange(this.game),
					Arrays.toString(point));
		}
	}

	@Test
	void theGateMarksWholeCells() throws IOException {
		setUp(false);
		final CWayGates gates = this.game.getWayGates();
		final CUnit first = gate(0, 0, 400, 200);
		gates.update(this.grid);
		// 1000 +- 200 and 1000 +- 100
		assertMarks(1, 25, 28, 37, 34);
		final CUnit second = gate(320, 0, 400, 200);
		gates.update(this.grid);
		assertEquals(1, gates.getNumberAt(this.grid, 34, 30));
		assertEquals(2, gates.getNumberAt(this.grid, 35, 30), "the later one wins");
		assertEquals(2, gates.getNumberAt(this.grid, 47, 30));
		second.remove(this.game, ability(second));
		gates.update(this.grid);
		assertEquals(1, gates.getNumberAt(this.grid, 35, 30), "shared, and still in the area of the first");
		assertEquals(0, gates.getNumberAt(this.grid, 38, 30));
		assertEquals(1, gates.getNumberAt(this.grid, 34, 30));
		final CUnit third = gate(320, 0, 400, 200);
		gates.update(this.grid);
		TestObjects.set(third, "life", 0f);
		gates.update(this.grid);
		assertMarks(1, 25, 28, 37, 34);
		first.setPoint(X + 320, Y, this.game.getWorldCollision(), this.game.getRegionManager());
		gates.update(this.grid);
		assertMarks(1, 35, 28, 47, 34);
		TestObjects.set(first, "life", 0f);
		gates.update(this.grid);
		assertMarks(0, 0, 0, 0, 0);
	}

	private void assertMarks(final int number, final int minX, final int minY, final int maxX, final int maxY) {
		for (int y = 0; y < CELLS_Y; y++) {
			for (int x = 0; x < CELLS_X; x++) {
				final boolean inside = (x >= minX) && (x <= maxX) && (y >= minY) && (y <= maxY);
				assertEquals(inside ? number : 0, this.game.getWayGates().getNumberAt(this.grid, x, y), x + "," + y);
			}
		}
	}

	/** Calls the native of a script. */
	private static Object call(final String name, final CUnit unit, final JassValue... arguments)
			throws ReflectiveOperationException {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		for (final String type : new String[] { "unit", "destructable", "location", "unittype", "player", "resourcetype" }) {
			globals.registerHandleType(type);
		}
		final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
		final Object environment = TestObjects.allocate(environmentType);
		TestObjects.set(environment, "jassProgramVisitor", program);
		final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives")
				.getDeclaredConstructor(environmentType);
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(environment), "registerProperties", new Class<?>[0]);
		final List<JassValue> values = new ArrayList<>();
		values.add(new HandleJassValue(globals.getHandleType("handle"), unit));
		values.addAll(Arrays.asList(arguments));
		return program.getJassNativeManager().getUndeclaredNative(name).call(values, globals,
				TestObjects.allocate(TriggerExecutionScope.class));
	}

	@Test
	void aScriptSetsTheDestinationAndOpensTheGateEachByItself() throws Exception {
		setUp(false);
		final CUnit gate = gate(0, 0, 400, 400);
		assertEquals(RealJassValue.ZERO, call("WaygateGetDestinationX", gate), "none set yet");
		assertEquals(RealJassValue.ZERO, call("WaygateGetDestinationY", gate));
		call("WaygateSetDestination", gate, RealJassValue.of(X), RealJassValue.of(Y + FAR));
		assertEquals(BooleanJassValue.FALSE, call("WaygateIsActive", gate));
		assertEquals(X, ((RealJassValue) call("WaygateGetDestinationX", gate)).getValue());
		assertEquals(Y + FAR, ((RealJassValue) call("WaygateGetDestinationY", gate)).getValue());
		call("WaygateActivate", gate, BooleanJassValue.TRUE);
		assertEquals(BooleanJassValue.TRUE, call("WaygateIsActive", gate));
		final CUnit footman = walker(0, 0, -600, 16);
		order(footman, OrderIds.move, 0, FAR + 300);
		assertTrue(walk(2000) < 80);
		call("WaygateActivate", gate, BooleanJassValue.FALSE);
		assertEquals(Y + FAR, ((RealJassValue) call("WaygateGetDestinationY", gate)).getValue(), "kept");
	}

	@Test
	void theGatesOfAnOldSaveAreFound() throws IOException {
		setUp(false);
		final CUnit gate = openGate(0, 0, 0, FAR);
		ability(gate).setDisabled(true, CAbilityDisableType.TRIGGER);
		final CWayGates found = CWayGates.of(this.game);
		assertEquals(1, found.size());
		assertEquals(gate, found.getUnit(0));
		assertFalse(found.isEmpty());
	}

	@Test
	void aGateAddedBeforeTheFirstStepOfAnOldSaveIsKeptOnce() throws IOException {
		setUp(false);
		final CUnit old = openGate(0, 0, 0, FAR);
		TestObjects.set(this.game, "wayGates", null);
		assertEquals(1, this.game.getWayGates().size());
		TestObjects.set(this.game, "wayGates", null);
		final CUnit added = openGate(1000, 0, 0, FAR);
		assertEquals(2, this.game.getWayGates().size());
		TestObjects.set(this.game, "wayGates", null);
		added.remove(this.game, ability(added));
		assertEquals(1, this.game.getWayGates().size());
		assertEquals(old, this.game.getWayGates().getUnit(0));
	}

	/** The free point nearest to a building behind the river is behind it too. */
	@Test
	void aBuildingBehindARiverIsReachedThroughTheGate() throws IOException {
		for (final float collision : new float[] { 16, 31, 32, 48 }) {
			for (int far = 0; far < 6; far++) {
				setUp(true);
				openGate(0, 0, 0, FAR);
				final float x = 1500 + (far * 7);
				final float y = 5000 - (far * 100);
				final CUnit building = unit(0, X + x, Y + y, PathingGrid.MovementType.DISABLED, 72);
				TestObjects.set(building.getUnitType(), "building", true);
				block(building, 3);
				this.game.getWorldCollision().addUnit(building);
				final CUnit footman = walker(0, 1500, 3000, collision);
				if ((far & 1) == 0) {
					order(footman, OrderIds.move, x, y);
				}
				else {
					assertTrue(footman.order(this.game, OrderIds.move, building));
				}
				for (int i = 0; i < 700; i++) {
					step();
				}
				assertAt(footman, x, y, 300);
			}
		}
	}

	private void block(final CUnit building, final int cells) {
		for (int i = -cells; i < cells; i++) {
			for (int j = -cells; j < cells; j++) {
				this.grid.setTerrainFlag(building.getX() + (i * CELL) + 1, building.getY() + (j * CELL) + 1,
						PathingFlags.UNWALKABLE, true);
			}
		}
	}

	/** Sends two units through each other in the same step; which of the orders the unit has that turns aside. */
	private String firstToTurnAside(final float apart, final boolean leftFirst) throws IOException {
		setUp(false);
		final CUnit left = walker(0, 0, 0, 16);
		final CUnit right = walker(0, apart, 0, 16);
		if (leftFirst) {
			order(left, OrderIds.move, apart + 600, 0);
		}
		order(right, OrderIds.move, -600, 0);
		if (!leftFirst) {
			order(left, OrderIds.move, apart + 600, 0);
		}
		final float y = left.getY();
		for (int i = 0; i < 100; i++) {
			step();
			if (Math.abs(left.getY() - y) > 8) {
				return leftFirst ? "first" : "second";
			}
			if (Math.abs(right.getY() - y) > 8) {
				return leftFirst ? "second" : "first";
			}
		}
		return null;
	}

	@Test
	void ofTwoSentThroughEachOtherTheOneOrderedSecondTurnsAside() throws IOException {
		for (final float apart : new float[] { 800, 810, 1100 }) {
			assertEquals("second", firstToTurnAside(apart, true), "apart " + apart);
			assertEquals("second", firstToTurnAside(apart, false), "apart " + apart);
		}
	}

	@Test
	void aUnitSentIntoAClosedRingEndsOnItsEastOrNorth() throws IOException {
		for (final float collision : new float[] { 16, 32 }) {
			for (int side = 0; side < 4; side++) {
				setUp(false);
				final int goalX = (int) (X / CELL) + 40;
				final int goalY = (int) (Y / CELL) + 40;
				for (int x = -6; x < 6; x++) {
					for (int y = -6; y < 6; y++) {
						if ((x < -4) || (x > 3) || (y < -4) || (y > 3)) {
							this.grid.setCellPathing(goalX + x, goalY + y, PathingFlags.UNWALKABLE);
						}
					}
				}
				final float x = (goalX * CELL) - X;
				final float y = (goalY * CELL) - Y;
				final CUnit unit = walker(0, x + (side == 0 ? -600 : side == 1 ? 600 : 0),
						y + (side == 2 ? -600 : side == 3 ? 600 : 0), collision);
				order(unit, OrderIds.move, x, y);
				for (int i = 0; i < 200; i++) {
					step();
				}
				final float toEast = unit.getX() - X - x;
				final float toNorth = unit.getY() - Y - y;
				assertTrue((Math.max(toEast, toNorth) > 190) && (Math.min(toEast, toNorth) > -32),
						"size " + collision + " from side " + side + " ended " + toEast + ", " + toNorth);
			}
		}
	}
}
