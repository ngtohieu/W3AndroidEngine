package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingEquivalenceTest.RecordingMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingEquivalenceTest.Result;

/** Searches that may lead through Way Gates, beside the same ones over the ground alone. */
public class WayGateSearchTest {
	/** Of the last search. */
	private int pointsLookedAt;

	private static final float CELL = 32f;

	private static final class Holder {
		CPathfindingProcessor.SharedGraph graph;
		CPathfindingProcessor processor;
		CWayGates gates;
		Result result;
	}

	private static final class Rules implements SavedObjectGraph.Rules {
		@Override
		public String externalName(final Object object) {
			return null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return (object instanceof PathingGrid) || (object instanceof CWorldCollision) || (object instanceof CUnit);
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return null;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private static void add(final CWayGates gates, final float x, final float y, final float toX, final float toY) {
		add(gates, x, y, toX, toY, 200f);
	}

	public static CAbilityWayGate add(final CWayGates gates, final float x, final float y, final float toX,
			final float toY, final float size) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		TestObjects.set(unit, "life", 100f);
		final CAbilityWayGate ability = new CAbilityWayGate(1, War3ID.fromString("Awrp"));
		TestObjects.set(ability, "teleportAreaWidth", size);
		TestObjects.set(ability, "teleportAreaHeight", size);
		ability.setDestination(new AbilityPointTarget(toX, toY));
		ability.setGateEnabled(true);
		gates.add(unit, ability);
		return ability;
	}

	private static double length(final float startX, final float startY, final PathingGrid grid, final List<CPathPoint> way,
			final MovementType movement, final float collisionSize, final int[] gatesTaken) {
		double total = 0;
		float x = startX;
		float y = startY;
		for (final CPathPoint point : way) {
			total += Math.hypot(point.x - x, point.y - y);
			x = point.x;
			y = point.y;
			if (point instanceof CWayGatePoint) {
				final CWayGatePoint gate = (CWayGatePoint) point;
				assertTrue(Math.abs(gate.gate.getX() - x) <= 100, "outside the area");
				assertTrue(Math.abs(gate.gate.getY() - y) <= 100, "outside the area");
				assertTrue(grid.isPathable(gate.toX, gate.toY, movement), "leads into a wall");
				x = gate.toX;
				y = gate.toY;
				gatesTaken[0]++;
			}
		}
		return total;
	}

	private static CSimulation simulation(final CWayGates gates) {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "wayGates", (gates == null) ? new CWayGates() : gates);
		return simulation;
	}

	private Result search(final PathingGrid grid, final CWorldCollision collision, final CWayGates gates,
			final float startX, final float startY, final float goalX, final float goalY, final MovementType movement,
			final float collisionSize) {
		// a way over the ground is held against the shortest one there is
		return search(grid, collision, gates, startX, startY, goalX, goalY, movement, collisionSize, gates == null);
	}

	private Result search(final PathingGrid grid, final CWorldCollision collision, final CWayGates gates,
			final float startX, final float startY, final float goalX, final float goalY, final MovementType movement,
			final float collisionSize, final boolean overTheWholeMap) {
		final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision,
				new CPathfindingProcessor.SharedGraph());
		processor.regionCorridorsOff = overTheWholeMap;
		final CSimulation simulation = simulation(gates);
		final Result result = new Result();
		processor.findNaiveSlowPath(null, null, startX, startY, new CPathPoint(goalX, goalY), movement, collisionSize,
				true, new RecordingMove(result));
		for (int tick = 0; (tick < 4000) && (result.waypoints == null); tick++) {
			TestObjects.set(simulation, "gameTurnTick", tick);
			processor.update(simulation);
		}
		assertNotNull(result.waypoints, "search did not finish");
		this.pointsLookedAt = (Integer) TestObjects.get(processor, "totalIterations");
		return result;
	}

	@Test
	void aWayWithGatesIsNeverLongerThanTheOneOverTheGround() throws IOException {
		final Random random = new Random(20261222L);
		final int[] gatesTaken = { 0 };
		int gained = 0;
		int onFoot = 0;
		int wedgedIn = 0;
		for (int map = 0; map < 400; map++) {
			final int width = 40 + random.nextInt(60);
			final int height = 40 + random.nextInt(60);
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(width, height,
					CPathfindingEquivalenceTest.terrain(random, width, height));
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, width * CELL, height * CELL), 64f);
			final CWayGates gates = new CWayGates();
			final int count = 1 + random.nextInt(4);
			for (int i = 0; i < count; i++) {
				add(gates, random.nextFloat() * width * CELL, random.nextFloat() * height * CELL,
						random.nextFloat() * width * CELL, random.nextFloat() * height * CELL);
			}
			for (int job = 0; job < 4; job++) {
				final float startX = random.nextFloat() * width * CELL;
				final float startY = random.nextFloat() * height * CELL;
				final float goalX = random.nextFloat() * width * CELL;
				final float goalY = random.nextFloat() * height * CELL;
				final float collisionSize = CPathfindingEquivalenceTest.COLLISIONS[random.nextInt(5)];
				final MovementType movement = random.nextInt(4) == 0 ? MovementType.FLY : MovementType.FOOT;
				final Result ground = search(grid, collision, null, startX, startY, goalX, goalY, movement,
						collisionSize);
				final Result through = search(grid, collision, gates, startX, startY, goalX, goalY, movement,
						collisionSize);
				final int before = gatesTaken[0];
				final double length = length(startX, startY, grid, through.waypoints, movement, collisionSize,
						gatesTaken);
				if (ground.reachesGoal && !through.reachesGoal) {
					// a gate is no reason to look further than a search over the ground may
					if (this.pointsLookedAt <= Math.min(width * height, 4096)) {
						wedgedIn++;
					}
					continue;
				}
				if (movement == MovementType.FLY) {
					assertEquals(before, gatesTaken[0], "a flyer");
				}
				if (ground.reachesGoal) {
					final double groundLength = length(startX, startY, grid, ground.waypoints, movement, collisionSize,
							gatesTaken);
					// the search counts turns too, and both ways are straightened after they were found
					assertTrue(length <= ((groundLength * 1.3) + CELL), "map " + map + " job " + job + ": " + length
							+ " against " + groundLength);
				}
				else if (through.reachesGoal) {
					gained++;
				}
				if (before == gatesTaken[0]) {
					onFoot++;
				}
			}
		}
		// one unit starts inside a wall, where every way begins by crossing it
		assertTrue(wedgedIn <= 1, "goals lost " + wedgedIn);
		assertTrue(gatesTaken[0] > 30, "gates taken " + gatesTaken[0]);
		assertTrue(gained > 20, "goals only reached through gates " + gained);
		assertTrue(onFoot > 100, "ways on foot " + onFoot);
	}

	/** Two gates in one place before a wall over the whole map: the way leads through the one that ends behind it. */
	@Test
	void ofGatesInOnePlaceTheOneThatLeadsToTheGoalIsTaken() throws IOException {
		final int size = 60;
		final short[] pathing = new short[size * size];
		for (int y = 0; y < size; y++) {
			pathing[(y * size) + 30] = PathingFlags.UNWALKABLE;
			pathing[(y * size) + 31] = PathingFlags.UNWALKABLE;
		}
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, pathing);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		for (final boolean closed : new boolean[] { true, false }) {
			for (final boolean first : new boolean[] { true, false }) {
				final CWayGates gates = new CWayGates();
				if (first) {
					add(gates, 500, 900, 1500, 900);
				}
				add(gates, 500, 900, 300, 300, 200f).setGateEnabled(!closed);
				if (!first) {
					add(gates, 500, 900, 1500, 900);
				}
				final Result way = search(grid, collision, gates, 200, 900, 1700, 900, MovementType.FOOT, 16, false);
				assertTrue(way.reachesGoal, "closed " + closed + ", first " + first);
			}
		}
	}

	private static long pointsOfAllSearches() throws ReflectiveOperationException {
		final Field points = PerfStats.class.getDeclaredField("pathIterations");
		points.setAccessible(true);
		return points.getLong(null);
	}

	@Test
	void gatesDoNotMakeAnOrderCostASecondSearch() throws IOException, ReflectiveOperationException {
		final Random random = new Random(20261223L);
		int orders = 0;
		for (int map = 0; map < 60; map++) {
			final int size = 100;
			final short[] pathing = new short[size * size];
			for (int block = 0; block < 40; block++) {
				final int x = random.nextInt(size - 4);
				final int y = random.nextInt(size - 4);
				for (int i = 0; i < 16; i++) {
					pathing[((y + (i / 4)) * size) + x + (i % 4)] = PathingFlags.UNWALKABLE;
				}
			}
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, pathing);
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
			final CWayGates gates = new CWayGates();
			for (int i = 0; i < 12; i++) {
				add(gates, random.nextFloat() * size * CELL, random.nextFloat() * size * CELL,
						random.nextFloat() * size * CELL, random.nextFloat() * size * CELL);
			}
			for (int job = 0; job < 4; job++) {
				final float startX = random.nextFloat() * size * CELL;
				final float startY = random.nextFloat() * size * CELL;
				final float goalX = random.nextFloat() * size * CELL;
				final float goalY = random.nextFloat() * size * CELL;
				final long before = pointsOfAllSearches();
				final Result ground = search(grid, collision, null, startX, startY, goalX, goalY, MovementType.FOOT, 16);
				final long between = pointsOfAllSearches();
				search(grid, collision, gates, startX, startY, goalX, goalY, MovementType.FOOT, 16, true);
				if (ground.reachesGoal) {
					final long overTheGround = between - before;
					final long withGates = pointsOfAllSearches() - between;
					assertTrue(withGates <= ((overTheGround * 1.1) + 500), "map " + map + " job " + job + ": " + withGates
							+ " points against " + overTheGround);
					orders++;
				}
			}
		}
		assertTrue(orders > 100, "orders " + orders);
	}

	/** Orders on a map with many gates, beside the same ones without and beside searches over the whole map. */
	@Test
	void gatesNearTheWayDoNotMakeTheWholeMapBeSearched() throws IOException, ReflectiveOperationException {
		final Random random = new Random(20261226L);
		final int size = 200;
		long overTheGround = 0;
		long withGates = 0;
		int orders = 0;
		int taken = 0;
		int takenByWholeSearches = 0;
		double length = 0;
		double shortest = 0;
		for (int map = 0; map < 40; map++) {
			final short[] pathing = new short[size * size];
			for (int block = 0; block < 160; block++) {
				final int x = random.nextInt(size - 12);
				final int y = random.nextInt(size - 12);
				final int width = 2 + random.nextInt(10);
				final int height = 2 + random.nextInt(10);
				for (int i = 0; i < (width * height); i++) {
					pathing[((y + (i / width)) * size) + x + (i % width)] = PathingFlags.UNWALKABLE;
				}
			}
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, pathing);
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
			final CWayGates gates = new CWayGates();
			for (int i = 0; i < 6; i++) {
				final float[] from = openPoint(random, grid);
				final float[] to = openPoint(random, grid);
				add(gates, from[0], from[1], to[0], to[1]);
			}
			for (int job = 0; job < 6; job++) {
				final float[] start = openPoint(random, grid);
				final float[] goal = openPoint(random, grid);
				final long before = pointsOfAllSearches();
				final Result ground = search(grid, collision, null, start[0], start[1], goal[0], goal[1],
						MovementType.FOOT, 16, false);
				final long between = pointsOfAllSearches();
				final Result through = search(grid, collision, gates, start[0], start[1], goal[0], goal[1],
						MovementType.FOOT, 16, false);
				final long after = pointsOfAllSearches();
				if (!ground.reachesGoal) {
					continue;
				}
				assertTrue(through.reachesGoal, "map " + map + " job " + job);
				final Result whole = search(grid, collision, gates, start[0], start[1], goal[0], goal[1],
						MovementType.FOOT, 16, true);
				orders++;
				overTheGround += between - before;
				withGates += after - between;
				final int[] jumps = { 0 };
				length += length(start[0], start[1], grid, through.waypoints, MovementType.FOOT, 16, jumps);
				taken += Math.min(jumps[0], 1);
				jumps[0] = 0;
				shortest += length(start[0], start[1], grid, whole.waypoints, MovementType.FOOT, 16, jumps);
				takenByWholeSearches += Math.min(jumps[0], 1);
			}
		}
		final String found = orders + " orders, " + withGates + " points against " + overTheGround + ", through gates "
				+ taken + " against " + takenByWholeSearches + ", length " + length + " against " + shortest;
		assertTrue(orders > 200, found);
		assertTrue(withGates <= (overTheGround * 1.03), found);
		assertTrue(takenByWholeSearches > 20, found);
		assertTrue(Math.abs(taken - takenByWholeSearches) <= (takenByWholeSearches / 10), found);
		assertTrue(length <= (shortest * 1.03), found);
	}

	private static float[] openPoint(final Random random, final PathingGrid grid) {
		while (true) {
			final float x = random.nextFloat() * grid.getWidth() * CELL;
			final float y = random.nextFloat() * grid.getHeight() * CELL;
			if (grid.isPathable(x, y, MovementType.FOOT, 60f)) {
				return new float[] { x, y };
			}
		}
	}

	@Test
	void aSearchThroughGatesSavedBetweenTicksGoesOn() throws IOException {
		final int size = 200;
		final short[] pathing = new short[size * size];
		for (int y = 0; y < (size - 6); y++) {
			pathing[(y * size) + 60] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
			pathing[((size - 1 - y) * size) + 130] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
		}
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, pathing);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		final Holder live = new Holder();
		live.graph = new CPathfindingProcessor.SharedGraph();
		live.processor = new CPathfindingProcessor(grid, collision, live.graph);
		live.gates = new CWayGates();
		live.result = new Result();
		add(live.gates, 1500, 3200, 5000, 3200);
		live.processor.findNaiveSlowPath(null, null, 40, 40, new CPathPoint(6200, 80), MovementType.FOOT, 16f, true,
				new RecordingMove(live.result));
		final CSimulation simulation = simulation(live.gates);
		int tick = 0;
		while ((TestObjects.get(live.processor.getMoveQueue().get(0), "wayGates") == null) && (tick < 100)) {
			TestObjects.set(simulation, "gameTurnTick", tick++);
			live.processor.update(simulation);
		}
		assertNull(live.result.waypoints, "search finished before the save");

		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(live);
		}
		final byte[] table = writer.finishTable();
		SavedObjectGraph.checkClassesMatch(table);
		final Holder loaded;
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			loaded = (Holder) new SavedObjectGraph.Reader(new Rules(), table, bodies).readRoot();
		}
		TestObjects.set(loaded.processor, "pathingGrid", grid);
		TestObjects.set(loaded.processor, "worldCollision", collision);
		int finished = -1;
		for (; tick < 1000; tick++) {
			TestObjects.set(simulation, "gameTurnTick", tick);
			live.processor.update(simulation);
			loaded.processor.update(simulation);
			assertEquals(live.result.waypoints == null, loaded.result.waypoints == null, "tick " + tick);
			if ((finished < 0) && (live.result.waypoints != null)) {
				finished = tick;
			}
		}
		assertEquals(live.result.waypoints.toString(), loaded.result.waypoints.toString());
		final int[] gatesTaken = { 0 };
		length(40, 40, grid, live.result.waypoints, MovementType.FOOT, 16, gatesTaken);
		assertEquals(1, gatesTaken[0]);
	}

	/** The free point nearest to a building may lie between the points of the search, or in a pocket inside it. */
	@Test
	void aGoalOnABuildingBehindAWallIsReachedThroughTheGate() throws IOException {
		final Random random = new Random(20261225L);
		final int size = 90;
		for (int map = 0; map < 600; map++) {
			final short[] pathing = new short[size * size];
			for (int x = 0; x < size; x++) {
				pathing[(40 * size) + x] = PathingFlags.UNWALKABLE;
				pathing[(41 * size) + x] = PathingFlags.UNWALKABLE;
			}
			final int half = 2 + random.nextInt(8);
			final int cellX = 20 + random.nextInt(50);
			final int cellY = 60 + random.nextInt(10);
			for (int x = cellX - half; x < (cellX + half); x++) {
				for (int y = cellY - half; y < (cellY + half); y++) {
					pathing[(y * size) + x] = PathingFlags.UNWALKABLE;
				}
			}
			if (map % 3 == 0) {
				pathing[(cellY * size) + cellX] = 0;
				pathing[((cellY - 1) * size) + cellX] = 0;
				pathing[(cellY * size) + cellX - 1] = 0;
				pathing[((cellY - 1) * size) + cellX - 1] = 0;
			}
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, pathing);
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
			final CWayGates gates = new CWayGates();
			add(gates, 400, 400, 400, 1500);
			final float collisionSize = CPathfindingEquivalenceTest.COLLISIONS[random.nextInt(5)];
			final float goalX = (cellX + ((random.nextFloat() - 0.5f) * half)) * CELL;
			final float goalY = (cellY + ((random.nextFloat() - 0.5f) * half)) * CELL;
			final Result result = search(grid, collision, gates, 1500, 1000, goalX, goalY, MovementType.FOOT,
					collisionSize);
			final CPathPoint end = result.waypoints.get(result.waypoints.size() - 1);
			assertTrue(Math.max(Math.abs(end.x - goalX), Math.abs(end.y - goalY)) <= ((half * 1.5f * CELL) + 64),
					"map " + map + " size " + collisionSize + " goal " + goalX + "," + goalY + " ends at " + end.x + ","
							+ end.y);
		}
	}

	/** Without room for the parts of the map, an order past many gates finds the ground once, not from every gate. */
	@Test
	void manyGatesOnATightHeapFindTheGroundOnce() throws IOException {
		final int size = 640;
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
		for (int x = 0; x < size; x++) {
			grid.setTerrainFlag((x * CELL) + 16, (320 * CELL) + 16, PathingFlags.UNWALKABLE, true);
		}
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory
				.getThreadMXBean();
		final long[] made = new long[2];
		for (int round = 0; round < 4; round++) {
			for (int kind = 0; kind < 2; kind++) {
				final CWayGates gates = new CWayGates();
				for (int i = 0; i < ((kind == 0) ? 1 : 12); i++) {
					add(gates, 1000 + (i * 1500), 5000, 1500 + (i * 1500), (i == 0) ? 12000 : 4000);
				}
				final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
				graph.useHeap(new CPathfindingProcessor.SharedGraph.Heap() {
					@Override
					public long max() {
						return 1L << 20;
					}

					@Override
					public long used() {
						return 1L << 20;
					}
				});
				final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision, graph);
				final CSimulation simulation = simulation(gates);
				final Result result = new Result();
				processor.findNaiveSlowPath(null, null, 1000, 4000, new CPathPoint(1500, 12500), MovementType.FOOT, 16,
						true, new RecordingMove(result));
				final long before = threads.getThreadAllocatedBytes(Thread.currentThread().getId());
				for (int tick = 0; (tick < 4000) && (result.waypoints == null); tick++) {
					TestObjects.set(simulation, "gameTurnTick", tick);
					processor.update(simulation);
				}
				made[kind] = threads.getThreadAllocatedBytes(Thread.currentThread().getId()) - before;
				assertTrue(result.reachesGoal);
			}
		}
		final long bits = ((long) size * size) / 8;
		assertTrue((made[1] - made[0]) < (3 * bits), made[1] + " bytes with 12 gates against " + made[0]);
	}

	/** With the parts of the map kept, the way on foot is only measured where it counts: the ways are the same. */
	@Test
	void theWaysAreTheSameWithAndWithoutRoomForTheParts() throws IOException {
		final Random random = new Random(20261224L);
		int through = 0;
		for (int map = 0; map < 60; map++) {
			final int size = 40 + random.nextInt(40);
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
			for (int wall = 0; wall < 4; wall++) {
				final int at = 5 + random.nextInt(size - 10);
				final int open = random.nextInt(2) == 0 ? -10 : random.nextInt(size);
				for (int i = 0; i < size; i++) {
					if (Math.abs(i - open) > 2) {
						grid.setTerrainFlag((((wall & 1) == 0 ? at : i) * CELL) + 16,
								(((wall & 1) == 0 ? i : at) * CELL) + 16, PathingFlags.UNWALKABLE, true);
					}
				}
			}
			final CWayGates gates = new CWayGates();
			final int reach = ((int) (size * CELL)) - 400;
			final int count = 1 + random.nextInt(4);
			for (int i = 0; i < count; i++) {
				add(gates, 200 + random.nextInt(reach), 200 + random.nextInt(reach), 200 + random.nextInt(reach),
						200 + random.nextInt(reach));
			}
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
			for (int job = 0; job < 12; job++) {
				final float startX = random.nextFloat() * size * CELL;
				final float startY = random.nextFloat() * size * CELL;
				final CPathPoint goal = new CPathPoint(random.nextFloat() * size * CELL,
						random.nextFloat() * size * CELL);
				final float radius = new float[] { 8, 16, 32, 48 }[random.nextInt(4)];
				final Result[] results = { new Result(), new Result() };
				for (int kind = 0; kind < 2; kind++) {
					final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
					final long max = kind == 0 ? 1L << 40 : 1;
					graph.useHeap(new CPathfindingProcessor.SharedGraph.Heap() {
						@Override
						public long max() {
							return max;
						}

						@Override
						public long used() {
							return 0;
						}
					});
					final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision, graph);
					final CSimulation simulation = simulation(gates);
					processor.findNaiveSlowPath(null, null, startX, startY, goal, MovementType.FOOT, radius, true,
							new RecordingMove(results[kind]));
					for (int tick = 0; (tick < 4000) && (results[kind].waypoints == null); tick++) {
						TestObjects.set(simulation, "gameTurnTick", tick);
						processor.update(simulation);
					}
				}
				final String what = "map " + map + " job " + job;
				assertEquals(results[1].reachesGoal, results[0].reachesGoal, what);
				assertEquals(results[1].waypoints.size(), results[0].waypoints.size(), what);
				for (int i = 0; i < results[0].waypoints.size(); i++) {
					final CPathPoint point = results[0].waypoints.get(i);
					assertEquals(results[1].waypoints.get(i).x, point.x, what);
					assertEquals(results[1].waypoints.get(i).y, point.y, what);
					through += point instanceof CWayGatePoint ? 1 : 0;
				}
			}
		}
		assertTrue(through > 50, through + " gates walked through");
	}
}
