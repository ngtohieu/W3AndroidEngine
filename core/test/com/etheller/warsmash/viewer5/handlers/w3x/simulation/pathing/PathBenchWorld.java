package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/**
 * A map of 256 by 256 cells with woods, buildings, cliffs, gates and water, all made up, and units that are ordered
 * over it, to measure the path searches by themselves. The units walk along what the searches find in the simplest way
 * there is (the behaviours of the game are not used), so the searches of a crowd depend on each other as in a game.
 */
final class PathBenchWorld {
	static final String[] SCENES = { "single", "groups", "pass", "pocket", "walled", "ringed", "water", "mine",
			"follow", "burst", "shore", "island", "waygates" };
	private static final int CELLS = 256;
	private static final float CELL = 32f;
	private static final float STEP = 13.5f;
	private static final int PLAYERS = 2;
	private static final short CLIFF = PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE;
	private static final float[] SIZES = { 16f, 31f, 16f, 32f, 16f, 47f };
	static final Field WALK_TICK = field(CUnit.class, "lastWalkTick");
	private static final Field UNIT_X = field(CWidget.class, "x");
	private static final Field UNIT_Y = field(CWidget.class, "y");
	static final Field LOOKED_AT = field(CPathfindingProcessor.class, "totalIterations");
	private static final Field TICK = field(CSimulation.class, "gameTurnTick");
	private static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory
			.getThreadMXBean();

	/** What one search cost. */
	static final class Cost {
		int cells;
		long nanos;
		long bytes;
	}

	private final class Walker {
		final int number;
		final int player;
		final CUnit unit;
		final float size;
		CPathPoint goal;
		CUnit goalUnit;
		Order searching;
		List<CPathPoint> way;
		int nextOnWay;
		int waited;
		boolean ordered;
		/** The two places a worker goes between. */
		Walker mine;
		Walker hall;

		Walker(final int number, final int player, final CUnit unit) {
			this.number = number;
			this.player = player;
			this.unit = unit;
			this.size = unit.getUnitType().getCollisionSize();
		}

		void order(final float x, final float y, final CUnit target) {
			this.goal = new CPathPoint(x, y);
			this.goalUnit = target;
			this.ordered = true;
			search(true);
		}

		void search(final boolean first) {
			final CPathfindingProcessor processor = PathBenchWorld.this.processors[this.player];
			if (this.searching != null) {
				processor.removeFromPathfindingQueue(this.searching);
			}
			this.searching = new Order(this, first);
			this.waited = 0;
			processor.findNaiveSlowPath(this.unit, this.goalUnit, this.unit.getX(), this.unit.getY(), this.goal,
					this.unit.getUnitType().getMovementType(), this.size, true, this.searching);
		}

		void walk() {
			if (this.way == null) {
				return;
			}
			if (this.nextOnWay >= this.way.size()) {
				this.way = null;
				if (this.mine != null) {
					final Walker next = this.goalUnit == this.mine.unit ? this.hall : this.mine;
					order(next.unit.getX(), next.unit.getY(), next.unit);
				}
				return;
			}
			final CPathPoint next = this.way.get(this.nextOnWay);
			final float fromX = this.unit.getX();
			final float fromY = this.unit.getY();
			final float dx = next.x - fromX;
			final float dy = next.y - fromY;
			final float left = (float) Math.sqrt((dx * dx) + (dy * dy));
			final float x = left <= STEP ? next.x : fromX + ((dx * STEP) / left);
			final float y = left <= STEP ? next.y : fromY + ((dy * STEP) / left);
			if (!PathBenchWorld.this.grid.isPathable(x, y, MovementType.FOOT, this.size)
					|| PathBenchWorld.this.collision.intersectsFootprintOtherThan(PathBenchWorld.this.grid, x, y,
							PathingGrid.getFootprintCells(this.size), this.unit, MovementType.FOOT)) {
				this.waited++;
				if ((this.waited >= 5) && (this.searching == null)) {
					if (near(this.goal.x, this.goal.y, 200)) {
						this.way = null;
					}
					else {
						search(false);
					}
				}
				return;
			}
			put(this.unit, x, y);
			setInt(WALK_TICK, this.unit, PathBenchWorld.this.tick);
			if (left <= STEP) {
				this.nextOnWay++;
				if (next instanceof CWayGatePoint) {
					put(this.unit, ((CWayGatePoint) next).toX, ((CWayGatePoint) next).toY);
				}
			}
		}

		boolean near(final float x, final float y, final float range) {
			return Math.hypot(this.unit.getX() - x, this.unit.getY() - y) <= range;
		}
	}

	private final class Order extends CBehaviorMove {
		private final Walker walker;
		private final boolean first;

		Order(final Walker walker, final boolean first) {
			super(null);
			this.walker = walker;
			this.first = first;
		}

		@Override
		public boolean isOrderedPointMove() {
			return this.walker.goalUnit == null;
		}

		@Override
		public boolean isFirstSearch() {
			return this.first;
		}

		@Override
		public boolean isMoveOrder() {
			return this.walker.goalUnit == null;
		}

		@Override
		public void pathFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
				final boolean reachesGoal, final CSimulation simulation) {
			answered(this.walker, waypoints, reachesGoal);
		}
	}

	final PathingGrid grid;
	private final CWorldCollision collision;
	private final CSimulation simulation = TestObjects.allocate(CSimulation.class);
	private final CPathfindingProcessor[] processors = new CPathfindingProcessor[PLAYERS];
	private final List<Walker> walkers = new ArrayList<>();
	private final List<RemovablePathingMapInstance> gates = new ArrayList<>();
	private final CUnitType[] types = new CUnitType[SIZES.length];
	private final Random random = new Random(20261222L);
	private final String scene;
	private Walker target;
	private int tick;
	private int working;
	private long markNanos;
	private long markBytes;
	private final long[] carriedNanos = new long[PLAYERS];
	private final long[] carriedBytes = new long[PLAYERS];
	final List<Cost> costs = new ArrayList<>();
	/** Every answer, the step it came in and the points looked at for it. */
	long fingerprint = 1;
	int lastAnswerTick;

	PathBenchWorld(final String scene) throws IOException {
		this.scene = scene;
		TestObjects.set(this.simulation, "players", new ArrayList<Object>(Collections.nCopies(16, null)));
		TestObjects.set(this.simulation, "units", new ArrayList<Object>());
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(ground());
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.collision = new CWorldCollision(new Rectangle(0, 0, CELLS * CELL, CELLS * CELL), 64f);
		for (int i = 0; i < SIZES.length; i++) {
			this.types[i] = TestObjects.allocate(CUnitType.class);
			TestObjects.set(this.types[i], "collisionSize", SIZES[i]);
			TestObjects.set(this.types[i], "movementType", MovementType.FOOT);
		}
		woodsAndBuildings();
		if (scene.equals("waygates")) {
			final CWayGates wayGates = new CWayGates();
			WayGateSearchTest.add(wayGates, 1000, 4000, 7000, 4100, 200);
			WayGateSearchTest.add(wayGates, 7200, 4100, 1200, 4000, 200);
			TestObjects.set(this.simulation, "wayGates", wayGates);
		}
		final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
		for (int i = 0; i < PLAYERS; i++) {
			this.processors[i] = new CPathfindingProcessor(this.grid, this.collision, graph);
		}
		for (final float size : new float[] { 16f, 32f, 47f }) {
			graph.prewarm(this.grid, this.collision, MovementType.FOOT, size);
		}
		placeUnits();
	}

	static Field field(final Class<?> type, final String name) {
		try {
			final Field field = type.getDeclaredField(name);
			field.setAccessible(true);
			return field;
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	static void setInt(final Field field, final Object object, final int value) {
		try {
			field.setInt(object, value);
		}
		catch (final IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void block(final short[] pathing, final int x, final int y, final int width, final int height,
			final short value) {
		block(pathing, x, y, width, height, value, CELLS);
	}

	/** Gives a rectangle of cells of a map so many cells wide a pathing. */
	static void block(final short[] pathing, final int x, final int y, final int width, final int height,
			final short value, final int cells) {
		for (int cellY = y; cellY < (y + height); cellY++) {
			Arrays.fill(pathing, (cellY * cells) + x, (cellY * cells) + x + width, value);
		}
	}

	/** Three cliffs across the map with ramps at other places in each, a closed hollow and a lake. */
	private static short[] ground() {
		final short[] pathing = new short[CELLS * CELLS];
		block(pathing, 70, 0, 4, CELLS, CLIFF);
		block(pathing, 70, 20, 4, 8, (short) 0);
		block(pathing, 70, 150, 4, 6, (short) 0);
		block(pathing, 126, 0, 4, CELLS, CLIFF);
		block(pathing, 126, 126, 4, 5, (short) 0);
		block(pathing, 126, 232, 4, 8, (short) 0);
		block(pathing, 180, 0, 4, CELLS, CLIFF);
		block(pathing, 180, 60, 4, 8, (short) 0);
		block(pathing, 180, 200, 4, 6, (short) 0);
		block(pathing, 200, 100, 34, 34, CLIFF);
		block(pathing, 203, 103, 28, 28, (short) 0);
		block(pathing, 186, 170, 70, 80, CLIFF);
		return pathing;
	}

	private void woodsAndBuildings() {
		final ArgbImage tree = square(4);
		final ArgbImage building = square(8);
		for (int wood = 0; wood < 46; wood++) {
			final int middleX = 4 + this.random.nextInt(CELLS - 8);
			final int middleY = 4 + this.random.nextInt(CELLS - 8);
			final int trees = 10 + this.random.nextInt(30);
			for (int i = 0; i < trees; i++) {
				final int x = middleX + (this.random.nextInt(9) - 4) * 4;
				final int y = middleY + (this.random.nextInt(9) - 4) * 4;
				if (isFree(x, y, 4)) {
					this.grid.blitRemovablePathingOverlayTexture((x + 2) * CELL, (y + 2) * CELL, 0, tree);
				}
			}
		}
		for (int i = 0; i < 24; i++) {
			final int x = ((i & 1) == 0 ? 12 : 212) + (((i >> 1) % 4) * 10);
			final int y = ((i & 1) == 0 ? 40 : 20) + ((i >> 3) * 12);
			if (isFree(x, y, 8)) {
				this.grid.blitRemovablePathingOverlayTexture((x + 4) * CELL, (y + 4) * CELL, 0, building);
			}
		}
		this.gates.add(this.grid.blitRemovablePathingOverlayTexture(72 * CELL, 153 * CELL, 0, building));
		this.gates.add(this.grid.blitRemovablePathingOverlayTexture(182 * CELL, 64 * CELL, 0, building));
	}

	static ArgbImage square(final int size) {
		final int[] footprint = new int[size * size];
		Arrays.fill(footprint, 0xFFFF00FF);
		return new ArgbImage(size, size, footprint);
	}

	private boolean isFree(final int x, final int y, final int size) {
		for (int cellY = y; cellY < (y + size); cellY++) {
			for (int cellX = x; cellX < (x + size); cellX++) {
				if (!this.grid.isCellPathable(cellX, cellY, MovementType.FOOT)) {
					return false;
				}
			}
		}
		// the ramps, the pass and the places of the crowds stay open
		return ((x < 60) || (x > 80)) && ((x < 100) || (x > 156)) && ((x < 172) || (x > 190));
	}

	/** A unit with what the searches and the collision ask of one, and nothing else. */
	static CUnit unit(final CUnitType type, final int player, final float x, final float y) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", state("CUnitPlacementState"));
		TestObjects.set(unit, "death", state("CUnitDeathState"));
		TestObjects.set(unit, "movement", state("CUnitMovementState"));
		TestObjects.set(unit, "orders", state("CUnitOrderState"));
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "abilities", new ArrayList<Object>());
		TestObjects.set(unit, "playerIndex", player);
		TestObjects.set(unit, "lastWalkTick", Integer.MIN_VALUE / 2);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		return unit;
	}

	private Walker walker(final int player, final int size, final float x, final float y) {
		final CUnit unit = unit(this.types[size % SIZES.length], player, x, y);
		this.collision.addUnit(unit);
		final Walker walker = new Walker(this.walkers.size(), player, unit);
		this.walkers.add(walker);
		return walker;
	}

	static Object state(final String name) {
		try {
			final Constructor<?> constructor = Class
					.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation." + name).getDeclaredConstructor();
			constructor.setAccessible(true);
			return constructor.newInstance();
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private void put(final CUnit unit, final float x, final float y) {
		final float dx = x - unit.getX();
		final float dy = y - unit.getY();
		try {
			UNIT_X.setFloat(unit, x);
			UNIT_Y.setFloat(unit, y);
		}
		catch (final IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
		this.collision.translate(unit, dx, dy);
	}

	/** Units in rows from a cell on, each at the next place that is free. */
	private void crowd(final int player, final int count, final int cellX, final int cellY, final int perRow,
			final int apart) {
		int placed = 0;
		for (int i = 0; placed < count; i++) {
			final float x = (cellX + ((i % perRow) * apart)) * CELL;
			final float y = (cellY + ((i / perRow) * apart)) * CELL;
			if (this.grid.isPathable(x, y, MovementType.FOOT, 47f)) {
				walker(player, placed, x, y);
				placed++;
			}
		}
	}

	private void placeUnits() {
		switch (this.scene) {
		case "pass":
			crowd(0, 60, 84, 105, 10, 3);
			crowd(1, 60, 140, 105, 10, 3);
			break;
		case "pocket":
		case "walled":
		case "water":
		case "burst":
			crowd(0, 100, 136, 90, 12, 3);
			break;
		case "shore":
			crowd(0, 100, 188, 140, 20, 3);
			break;
		case "island":
			crowd(0, 100, 186, 98, 5, 3);
			break;
		case "ringed":
			crowd(0, 60, 136, 90, 12, 3);
			// a ring of standing units round open ground: nobody gets in
			for (int i = 0; i < 128; i++) {
				final int side = i / 32;
				final int along = (i % 32) * 2;
				walker(1, 0, ((side == 0) ? 136 : (side == 1) ? 170 : 136 + (along / 2)) * CELL,
						((side == 2) ? 160 : (side == 3) ? 194 : 160 + (along / 2)) * CELL);
			}
			break;
		case "mine":
			for (int base = 0; base < 2; base++) {
				final float x = (base == 0 ? 84 : 160) * CELL;
				final Walker mine = walker(base, 1, x, 60 * CELL);
				final Walker hall = walker(base, 1, x + 300, 74 * CELL);
				for (int i = 0; i < 25; i++) {
					final Walker worker = walker(base, 0, x + 60 + ((i % 5) * 64), (62 * CELL) + ((i / 5) * 64));
					worker.mine = mine;
					worker.hall = hall;
				}
			}
			break;
		case "follow":
			this.target = walker(1, 0, 140 * CELL, 140 * CELL);
			crowd(0, 50, 136, 90, 12, 3);
			break;
		default:
			crowd(0, 100, 6, 100, 10, 5);
			crowd(1, 100, 190, 6, 10, 5);
			break;
		}
	}

	private void giveOrders() {
		switch (this.scene) {
		case "single":
			// one unit every three steps, all over the map
			if (((this.tick % 3) == 0) && ((this.tick / 3) < this.walkers.size())) {
				final Walker walker = this.walkers.get(((this.tick / 3) * 37) % this.walkers.size());
				walker.order((walker.player == 0 ? 188 + (walker.number % 40) : 8 + (walker.number % 50)) * CELL,
						(10 + ((walker.number * 53) % 140)) * CELL, null);
			}
			break;
		case "waygates":
		case "groups":
			if (((this.tick % 40) == 0) && (this.tick < 720)) {
				final int group = this.tick / 40;
				for (int i = 0; i < 12; i++) {
					final Walker walker = this.walkers
							.get((((group & 1) * 100) + ((group / 2) * 12) + i) % this.walkers.size());
					walker.order(((walker.player == 0 ? 190 : 10) + ((i % 4) * 3) + group) * CELL,
							(70 + (group * 4) + ((i / 4) * 3)) * CELL, null);
				}
			}
			break;
		case "pass":
			if (this.tick == 0) {
				for (final Walker walker : this.walkers) {
					walker.order(((walker.player == 0 ? 150 : 90) + (walker.number % 10)) * CELL,
							(118 + ((walker.number % 7) * 3)) * CELL, null);
				}
			}
			break;
		case "pocket":
			// everybody on one place in the closed hollow, again and again
			everybody(217, 117, 60);
			break;
		case "water":
			everybody(221, 210, 60);
			break;
		case "shore":
			// into the lake, everybody to a place of its own far from the shore
			if ((this.tick % 50) == 0) {
				for (final Walker walker : this.walkers) {
					walker.order((190 + (walker.number % 60)) * CELL, (194 + (walker.number / 20)) * CELL, null);
				}
			}
			break;
		case "island":
			// the crowd stands at the closed hollow already
			everybody(217, 117, 50);
			break;
		case "walled":
			// each a place of its own in the hollow
			if ((this.tick % 60) == 0) {
				for (final Walker walker : this.walkers) {
					walker.order((206 + (walker.number % 22)) * CELL, (106 + (walker.number / 5)) * CELL, null);
				}
			}
			break;
		case "ringed":
			if ((this.tick % 60) == 0) {
				for (final Walker walker : this.walkers) {
					if (walker.player == 0) {
						walker.order(153 * CELL, 177 * CELL, null);
					}
				}
			}
			break;
		case "mine":
			if (this.tick == 0) {
				for (final Walker walker : this.walkers) {
					if (walker.mine != null) {
						walker.order(walker.mine.unit.getX(), walker.mine.unit.getY(), walker.mine.unit);
					}
				}
			}
			break;
		case "follow":
			if ((this.tick % 200) == 0) {
				this.target.order((this.tick % 400) == 0 ? 90 * CELL : 170 * CELL, 200 * CELL, null);
			}
			for (final Walker walker : this.walkers) {
				if ((walker != this.target) && (((this.tick + walker.number) % 15) == 0)
						&& !walker.near(this.target.unit.getX(), this.target.unit.getY(), 150)) {
					walker.order(this.target.unit.getX(), this.target.unit.getY(), this.target.unit);
				}
			}
			break;
		case "burst":
			if ((this.tick % 300) == 0) {
				for (final Walker walker : this.walkers) {
					walker.order(((this.tick % 600) == 0 ? 20 + (walker.number % 12) : 136 + (walker.number % 12)) * CELL,
							((this.tick % 600) == 0 ? 100 + (walker.number / 4) : 40 + (walker.number / 2)) * CELL, null);
				}
			}
			break;
		default:
			throw new IllegalArgumentException(this.scene);
		}
	}

	private void everybody(final int cellX, final int cellY, final int every) {
		if ((this.tick % every) == 0) {
			for (final Walker walker : this.walkers) {
				walker.order(cellX * CELL, cellY * CELL, null);
			}
		}
	}

	private void answered(final Walker walker, final List<CPathPoint> waypoints, final boolean reachesGoal) {
		final long nanos = System.nanoTime();
		final long bytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
		final Cost cost = new Cost();
		cost.nanos = (this.carriedNanos[this.working] + nanos) - this.markNanos;
		cost.bytes = (this.carriedBytes[this.working] + bytes) - this.markBytes;
		this.carriedNanos[this.working] = 0;
		this.carriedBytes[this.working] = 0;
		try {
			cost.cells = LOOKED_AT.getInt(this.processors[walker.player]);
		}
		catch (final IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
		this.costs.add(cost);
		walker.searching = null;
		walker.way = new ArrayList<>(waypoints);
		walker.nextOnWay = 0;
		walker.waited = 0;
		this.lastAnswerTick = this.tick;
		note(this.tick);
		note(walker.number);
		note(cost.cells);
		note(reachesGoal ? 1 : 0);
		for (final CPathPoint point : waypoints) {
			note(Float.floatToIntBits(point.x));
			note(Float.floatToIntBits(point.y));
		}
		this.markBytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
		this.markNanos = System.nanoTime();
	}

	private void note(final int value) {
		this.fingerprint = (this.fingerprint * 1_000_003L) ^ value;
	}

	/** One step; returns the time its searches took. */
	long step() {
		if ((this.tick % 250) == 249) {
			final RemovablePathingMapInstance gate = this.gates.get((this.tick / 250) % 2);
			if (((this.tick / 500) % 2) == 0) {
				gate.remove();
			}
			else {
				gate.add();
			}
		}
		giveOrders();
		setInt(TICK, this.simulation, this.tick);
		long total = 0;
		for (int i = 0; i < PLAYERS; i++) {
			this.working = i;
			final int answeredBefore = this.costs.size();
			this.markBytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
			this.markNanos = System.nanoTime();
			final long start = this.markNanos;
			this.processors[i].update(this.simulation);
			final long end = System.nanoTime();
			this.carriedNanos[i] += end - this.markNanos;
			this.carriedBytes[i] += THREADS.getThreadAllocatedBytes(Thread.currentThread().getId()) - this.markBytes;
			total += end - start;
			if ((this.costs.size() > answeredBefore) && (this.processors[i].queueLength() == 0)) {
				this.carriedNanos[i] = 0;
				this.carriedBytes[i] = 0;
			}
		}
		for (final Walker walker : this.walkers) {
			walker.walk();
		}
		this.tick++;
		return total;
	}
}
