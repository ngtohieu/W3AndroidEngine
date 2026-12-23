package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/**
 * Some thousand searches over random maps, with units and critters in the way, buildings that come and go and ground a script
 * changes, against numbers that stand for the answers of the search as it was before it was made faster: each point of
 * each path, the step the answer came in and how many points were looked at for it. Half of the way through the searches
 * are saved and loaded, and both games go on to the same answers. When the rules of the search change, {@link #main}
 * prints the new numbers.
 */
class PathSearchAnswersTest {
	private static final float CELL = 32f;
	private static final int ROUNDS = 10;
	private static final int SEARCHES = 12;
	private static final int CRITTERS = 15;
	private static final float[] SIZES = { 8f, 16f, 24f, 31f, 32f, 47f, 48f, 72f };
	private static final MovementType[] MOVEMENTS = { MovementType.FOOT, MovementType.FOOT, MovementType.FOOT,
			MovementType.HORSE, MovementType.HOVER, MovementType.AMPHIBIOUS, MovementType.FLOAT, MovementType.FLY };
	private static final CUnitType[] TYPES = new CUnitType[SIZES.length * MOVEMENTS.length];

	private enum Kind {
		/** Ground, units and buildings. */
		PLAIN(40, 0x26ecb038f4188a6bL),
		/** Also cells a script made walkable or not. */
		SCRIPTED(15, 0xa06f7b0b36bbffefL),
		/** Also Way Gates. */
		WAY_GATES(15, 0x94a8dc3ae57f77c3L),
		/** A map so big that the arrays of a search are made in pages. */
		BIG(1, 0x586a9f89ddd9bdeeL);

		private final int maps;
		private final long answers;

		Kind(final int maps, final long answers) {
			this.maps = maps;
			this.answers = answers;
		}
	}

	private static final class Answers {
		long sum = 1;
		int count;
		int endShort;
		int spread;

		void note(final int value) {
			this.sum = (this.sum * 1_000_003L) ^ value;
		}
	}

	private static final class Order extends CBehaviorMove {
		private final Holder holder;
		private final int number;
		private final int askedAt;
		private final boolean first;

		Order(final Holder holder, final int number, final int askedAt, final boolean first) {
			super(null);
			this.holder = holder;
			this.number = number;
			this.askedAt = askedAt;
			this.first = first;
		}

		@Override
		public boolean isOrderedPointMove() {
			return this.first;
		}

		@Override
		public boolean isFirstSearch() {
			return this.first;
		}

		@Override
		public void pathFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
				final boolean reachesGoal, final CSimulation simulation) {
			final Answers answers = this.holder.answers;
			answers.count++;
			answers.endShort += reachesGoal ? 0 : 1;
			answers.spread += simulation.getGameTurnTick() > this.askedAt ? 1 : 0;
			answers.note(simulation.getGameTurnTick());
			answers.note(this.number);
			answers.note(reachesGoal ? 1 : 0);
			try {
				answers.note(PathBenchWorld.LOOKED_AT.getInt(this.holder.processor));
			}
			catch (final IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
			for (final CPathPoint point : waypoints) {
				answers.note(Float.floatToIntBits(point.x));
				answers.note(Float.floatToIntBits(point.y));
			}
		}
	}

	/** What a save holds of the searches. */
	private static final class Holder {
		CPathfindingProcessor.SharedGraph graph;
		CPathfindingProcessor processor;
		Answers answers;
	}

	private static final class World implements SavedObjectGraph.Rules {
		private final int size;
		private final Random random;
		private final PathingGrid grid;
		private final CWorldCollision collision;
		private final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		private final List<CUnit> units = new ArrayList<>();
		private final List<RemovablePathingMapInstance> buildings = new ArrayList<>();
		private final Holder live = new Holder();
		private int tick;
		private int asked;
		private int savedHalfDone;
		private final boolean madeAhead;

		World(final Kind kind, final int number, final boolean madeAhead) throws IOException {
			this.madeAhead = madeAhead;
			this.random = new Random((kind.ordinal() * 1000L) + number);
			this.size = kind == Kind.BIG ? 1040 : 48 + this.random.nextInt(80);
			final War3MapWpm wpm = new War3MapWpm(null);
			wpm.getSize()[0] = this.size;
			wpm.getSize()[1] = this.size;
			final short[] pathing = new short[this.size * this.size];
			ground(pathing);
			wpm.setPathing(pathing);
			this.grid = new PathingGrid(wpm, new float[] { (number % 3) * -CELL * 20, (number % 2) * 16f });
			this.collision = new CWorldCollision(new Rectangle(worldX(0), worldY(0), this.size * CELL, this.size * CELL),
					64f);
			TestObjects.set(this.simulation, "units", new ArrayList<CUnit>());
			TestObjects.set(this.simulation, "players", new ArrayList<Object>(Collections.nCopies(16, null)));
			for (int i = 0; i < 12; i++) {
				addBuilding();
			}
			for (int i = 0; i < 40; i++) {
				final int type = this.random.nextInt(TYPES.length);
				if (TYPES[type] == null) {
					TYPES[type] = TestObjects.allocate(CUnitType.class);
					TestObjects.set(TYPES[type], "collisionSize", SIZES[type % SIZES.length]);
					TestObjects.set(TYPES[type], "movementType", MOVEMENTS[type / SIZES.length]);
				}
				// the critters among them search only a little way
				final boolean critter = this.random.nextInt(5) == 0;
				final CUnit unit = PathBenchWorld.unit(TYPES[type], critter ? CRITTERS : this.random.nextInt(2), anywhereX(),
						anywhereY());
				if (critter) {
					final Object aggro = PathBenchWorld.state("CUnitAggroState");
					TestObjects.set(aggro, "wanderer", true);
					TestObjects.set(unit, "aggro", aggro);
				}
				this.collision.addUnit(unit);
				this.units.add(unit);
			}
			if (kind == Kind.WAY_GATES) {
				final CWayGates wayGates = new CWayGates();
				for (int i = 0; i < 3; i++) {
					WayGateSearchTest.add(wayGates, anywhereX(), anywhereY(), anywhereX(), anywhereY(), 200);
				}
				TestObjects.set(this.simulation, "wayGates", wayGates);
			}
			if (kind == Kind.SCRIPTED) {
				for (int i = 0; i < 40; i++) {
					final float x = anywhereX();
					final float y = anywhereY();
					final boolean open = this.random.nextBoolean();
					this.grid.setScriptFlag(x, y, PathingGrid.SCRIPT_PEON_BLOCKED, PathingGrid.SCRIPT_PEON_OPEN, !open);
					this.grid.setCellPathing(this.grid.getCellX(x), this.grid.getCellY(y),
							open ? 0 : PathingFlags.UNWALKABLE);
				}
			}
			this.live.graph = new CPathfindingProcessor.SharedGraph();
			this.live.processor = new CPathfindingProcessor(this.grid, this.collision, this.live.graph);
			this.live.answers = new Answers();
			if (madeAhead) {
				makeAhead();
			}
		}

		/** What a loading map makes for its walkers, more sizes than it has room for. */
		private void makeAhead() {
			for (final CUnit unit : this.units) {
				this.live.graph.prewarm(this.grid, this.collision, unit.getUnitType().getMovementType(),
						unit.getUnitType().getCollisionSize());
			}
		}

		/** Walls with gaps, rooms without one, water and single blocked cells. */
		private void ground(final short[] pathing) {
			final int scale = Math.max(1, this.size / 128);
			for (int i = 0; i < 8; i++) {
				final short kind = this.random.nextInt(4) == 0 ? PathingFlags.UNSWIMABLE
						: (short) (PathingFlags.UNWALKABLE | (this.random.nextInt(3) == 0 ? PathingFlags.UNFLYABLE : 0));
				final int length = (10 + this.random.nextInt(this.size / scale / 2)) * scale;
				final boolean across = this.random.nextBoolean();
				fill(pathing, this.random.nextInt(this.size), this.random.nextInt(this.size), across ? length : 2,
						across ? 2 : length, kind);
			}
			for (int i = 0; i < 2; i++) {
				final int x = this.random.nextInt(this.size - 20);
				final int y = this.random.nextInt(this.size - 20);
				final int side = 8 + this.random.nextInt(12);
				fill(pathing, x, y, side, side, PathingFlags.UNWALKABLE);
				fill(pathing, x + 2, y + 2, side - 4, side - 4, (short) 0);
			}
			fill(pathing, this.random.nextInt(this.size), this.random.nextInt(this.size), 20 * scale, 14 * scale,
					PathingFlags.UNWALKABLE);
			for (int i = 0; i < (this.size * 2); i++) {
				pathing[this.random.nextInt(pathing.length)] = PathingFlags.UNWALKABLE;
			}
		}

		private void fill(final short[] pathing, final int x, final int y, final int width, final int height,
				final short value) {
			for (int cellY = y; cellY < Math.min(this.size, y + height); cellY++) {
				for (int cellX = x; cellX < Math.min(this.size, x + width); cellX++) {
					pathing[(cellY * this.size) + cellX] = value;
				}
			}
		}

		private float worldX(final int corner) {
			return this.grid.getWorldXFromCorner(corner);
		}

		private float worldY(final int corner) {
			return this.grid.getWorldYFromCorner(corner);
		}

		private float anywhereX() {
			return worldX(0) + (this.random.nextInt(this.size * 8) * (CELL / 8));
		}

		private float anywhereY() {
			return worldY(0) + (this.random.nextInt(this.size * 8) * (CELL / 8));
		}

		private void addBuilding() {
			final ArgbImage square = PathBenchWorld.square(4 << this.random.nextInt(2));
			this.buildings.add(this.grid.blitRemovablePathingOverlayTexture(worldX(this.random.nextInt(this.size)),
					worldY(this.random.nextInt(this.size)), 0, square));
		}

		private void ask() {
			final boolean ofAUnit = this.random.nextInt(4) != 0;
			final CUnit unit = ofAUnit ? this.units.get(this.random.nextInt(this.units.size())) : null;
			final CUnit target = this.random.nextInt(5) == 0 ? this.units.get(this.random.nextInt(this.units.size()))
					: null;
			final float startX = ofAUnit ? unit.getX() : anywhereX();
			final float startY = ofAUnit ? unit.getY() : anywhereY();
			final CPathPoint goal;
			if ((target != null) && (target != unit)) {
				goal = new CPathPoint(target.getX(), target.getY());
			}
			else if (this.random.nextInt(3) == 0) {
				goal = new CPathPoint(startX + ((this.random.nextInt(21) - 10) * 16f),
						startY + ((this.random.nextInt(21) - 10) * 16f));
			}
			else {
				goal = new CPathPoint(anywhereX(), anywhereY());
			}
			final MovementType movement = ofAUnit ? unit.getUnitType().getMovementType()
					: MOVEMENTS[this.random.nextInt(MOVEMENTS.length)];
			final float size = ofAUnit ? unit.getUnitType().getCollisionSize()
					: this.random.nextInt(8) == 0 ? 0f : SIZES[this.random.nextInt(SIZES.length)];
			this.live.processor.findNaiveSlowPath(unit, target != unit ? target : null, startX, startY, goal, movement, size,
					this.random.nextInt(6) != 0,
					new Order(this.live, this.asked++, this.tick, this.random.nextBoolean()));
		}

		/** Units walk, stand still or jump, a building comes or goes. */
		private void change() {
			for (int i = 0; i < 8; i++) {
				final CUnit unit = this.units.get(this.random.nextInt(this.units.size()));
				final float toX = this.random.nextBoolean() ? anywhereX() : unit.getX();
				final float toY = unit.getY();
				final float dx = toX - unit.getX();
				TestObjects.set(unit, "x", toX);
				this.collision.translate(unit, dx, toY - unit.getY());
				PathBenchWorld.setInt(PathBenchWorld.WALK_TICK, unit,
						this.random.nextBoolean() ? this.tick : this.tick - 1000);
			}
			if (this.random.nextInt(3) != 0) {
				this.buildings.remove(this.random.nextInt(this.buildings.size())).remove();
			}
			if ((this.buildings.size() < 4) || (this.random.nextInt(3) != 0)) {
				addBuilding();
			}
		}

		private void step(final Holder... holders) {
			TestObjects.set(this.simulation, "gameTurnTick", this.tick++);
			for (final Holder holder : holders) {
				holder.processor.update(this.simulation);
			}
		}

		void run() throws IOException {
			for (int round = 0; round < ROUNDS; round++) {
				for (int i = 0; i < SEARCHES; i++) {
					ask();
				}
				if ((round % 3) == 1) {
					// saved with a search half done (or before the first, when all are short), then both go on alone
					for (int i = this.random.nextInt(4); i >= 0; i--) {
						step(this.live);
					}
					this.savedHalfDone += (this.live.processor.queueLength() > 0)
							&& this.live.processor.getMoveQueue().get(0).isJobStarted() ? 1 : 0;
					final Holder loaded = load();
					while (this.live.processor.queueLength() > 0) {
						step(this.live, loaded);
					}
					assertEquals(0, loaded.processor.queueLength(), "searches left in the loaded game");
					assertEquals(this.live.answers.count, loaded.answers.count);
					assertEquals(this.live.answers.sum, loaded.answers.sum, "answers after a load");
					// the loaded game takes the next searches, on the arrays and parts that were loaded
					this.live.graph = loaded.graph;
					this.live.processor = loaded.processor;
					if (this.madeAhead) {
						makeAhead();
					}
				}
				else {
					for (int i = 0; i < 6; i++) {
						step(this.live);
						if (this.random.nextInt(4) == 0) {
							change();
						}
					}
				}
				change();
			}
			while (this.live.processor.queueLength() > 0) {
				step(this.live);
			}
		}

		private Holder load() throws IOException {
			final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
			final SavedObjectGraph.Writer writer;
			try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
				writer = new SavedObjectGraph.Writer(this, bodies);
				writer.writeRoot(this.live);
			}
			final byte[] table = writer.finishTable();
			SavedObjectGraph.checkClassesMatch(table);
			final Holder loaded;
			try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
				loaded = (Holder) new SavedObjectGraph.Reader(this, table, bodies).readRoot();
			}
			// as from a save made before the search had this field
			TestObjects.set(loaded.processor, "crossings", null);
			loaded.processor.initAddedFields(Set.of("crossings"));
			TestObjects.set(loaded.processor, "pathingGrid", this.grid);
			TestObjects.set(loaded.processor, "worldCollision", this.collision);
			return loaded;
		}

		@Override
		public String externalName(final Object object) {
			return this.units.contains(object) ? Integer.toString(this.units.indexOf(object)) : null;
		}

		@Override
		public Object resolveExternal(final String name) {
			return this.units.get(Integer.parseInt(name));
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			// the units of the gates too
			return (object instanceof PathingGrid) || (object instanceof CWorldCollision) || (object instanceof CUnit);
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private static long answers(final Kind kind, final boolean madeAhead, final int[] counts) throws IOException {
		long sum = 1;
		for (int i = 0; i < kind.maps; i++) {
			final World world = new World(kind, i, madeAhead);
			world.run();
			final Answers answers = world.live.answers;
			assertEquals(world.asked, answers.count, "searches without an answer");
			sum = (sum * 1_000_003L) ^ answers.sum;
			counts[0] += answers.count;
			counts[1] += answers.endShort;
			counts[2] += answers.spread;
			counts[3] += world.savedHalfDone;
		}
		return sum;
	}

	private static void check(final Kind kind) throws IOException {
		final int[] counts = new int[4];
		assertEquals(Long.toHexString(kind.answers), Long.toHexString(answers(kind, false, counts)), kind + " answers");
		assertTrue(counts[3] > 0, "no search was saved half done");
		assertEquals(Long.toHexString(kind.answers), Long.toHexString(answers(kind, true, counts)),
				kind + " answers with all made while the map loads");
	}

	@Test
	void searchesOverGroundUnitsAndBuildings() throws IOException {
		check(Kind.PLAIN);
	}

	@Test
	void searchesOverGroundAScriptChanged() throws IOException {
		check(Kind.SCRIPTED);
	}

	@Test
	void searchesWithWayGates() throws IOException {
		check(Kind.WAY_GATES);
	}

	@Test
	void searchesOverAMapInPages() throws IOException {
		check(Kind.BIG);
	}

	/** The way of a long walk round many walls is made without a point for each cell on it. */
	@Test
	void aLongWayIsMadeWithoutAPointForEachCell() throws IOException {
		final int size = 120;
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = size;
		wpm.getSize()[1] = size;
		final short[] pathing = new short[size * size];
		for (int wall = 0; wall < 10; wall++) {
			PathBenchWorld.block(pathing, (wall & 1) == 0 ? 0 : 4, 8 + (wall * 8), size - 4, 2, PathingFlags.UNWALKABLE, size);
		}
		wpm.setPathing(pathing);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "units", new ArrayList<CUnit>());
		final Holder holder = new Holder();
		holder.graph = new CPathfindingProcessor.SharedGraph();
		holder.processor = new CPathfindingProcessor(grid,
				new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f), holder.graph);
		holder.answers = new Answers();
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		long least = Long.MAX_VALUE;
		for (int i = 0; i < 5; i++) {
			holder.processor.findNaiveSlowPath(null, null, 100, 100, new CPathPoint(100, 2800),
					MovementType.FOOT, 16f, true, new Order(holder, i, 0, true));
			final long before = threads.getThreadAllocatedBytes(Thread.currentThread().getId());
			while (holder.processor.queueLength() > 0) {
				holder.processor.update(simulation);
			}
			least = Math.min(least, threads.getThreadAllocatedBytes(Thread.currentThread().getId()) - before);
		}
		assertEquals(5, holder.answers.count);
		assertEquals(0, holder.answers.endShort, "ways that do not reach the goal");
		assertTrue(least < 12_000, "a way over some 1200 cells took " + least + " bytes");
	}

	public static void main(final String[] args) throws IOException {
		for (final Kind kind : Kind.values()) {
			final int[] counts = new int[4];
			final long start = System.nanoTime();
			final long sum = answers(kind, false, counts);
			System.out.printf("%s 0x%xL: %d searches, %d end short of the goal, %d took more than a step, %d saved half done, %d ms%n",
					kind, sum, counts[0], counts[1], counts[2], counts[3], (System.nanoTime() - start) / 1000000);
		}
	}
}
