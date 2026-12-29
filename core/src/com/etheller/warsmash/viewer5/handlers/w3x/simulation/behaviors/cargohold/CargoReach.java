package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold;

import java.util.Arrays;

import com.badlogic.gdx.utils.IntIntMap;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * Where a transport and a unit boarding it can meet: the point a unit can walk (or sail) to that is nearest to a
 * goal, searched over the pathing cells around the unit. A ship and a footman on its shore never stand on the same
 * ground, so each heads for its own nearest point and the loading range bridges the shore.
 */
public final class CargoReach {
	// Searching for a point to unload from tests every cell, so that search stays near the transport.
	private static final int DROP_SEARCH_RADIUS_CELLS = 96;
	private static final int MEETING_SEARCH_RADIUS_CELLS = 56;
	/** The cells looked at on the way of a unit to the ship it boards. */
	private static final int MOST_SHORE_CELLS = 2048;
	private static final float NEAR_WATER_DISTANCE = 256f;
	private static final float CELL_SIZE = 32f;
	/** So far past the wait distance a unit looks whether the shore leads on. */
	private static final int PAST_WAIT_DISTANCE_CELLS = 4;
	private static final int STRAIGHT = 10;
	private static final int DIAGONAL = 14;
	static final int[] NEIGHBOR_X = { 1, -1, 0, 0, 1, 1, -1, -1 };
	static final int[] NEIGHBOR_Y = { 0, 0, 1, -1, 1, -1, 1, -1 };

	private static boolean[] visited = new boolean[0];
	private static int[] queue = new int[0];

	private CargoReach() {
	}

	/** A test on the centre of a pathing cell. */
	public interface PointTest {
		boolean test(float x, float y);
	}

	/**
	 * The point nearest to (goalX, goalY) that the unit can reach from where it stands; the goal itself when the
	 * unit can stand there. A flying unit reaches everything.
	 */
	public static float[] nearestReachable(final CSimulation game, final CUnit unit, final float goalX,
			final float goalY) {
		return nearestReachable(game, unit, goalX, goalY, Integer.MAX_VALUE);
	}

	/** As above, looking only within radiusCells pathing cells of the unit. */
	public static float[] nearestReachable(final CSimulation game, final CUnit unit, final float goalX,
			final float goalY, final int radiusCells) {
		final MovementType movementType = unit.getMovementType();
		if ((movementType == null) || (movementType == MovementType.FLY) || (movementType == MovementType.DISABLED)) {
			return new float[] { goalX, goalY };
		}
		if (radiusCells == Integer.MAX_VALUE) {
			return nearestOfAll(game, unit, goalX, goalY);
		}
		final float[] result = search(game, unit, goalX, goalY, null, radiusCells, false);
		return result != null ? result : new float[] { unit.getX(), unit.getY() };
	}

	private static float[] nearestOfAll(final CSimulation game, final CUnit unit, final float goalX,
			final float goalY) {
		final PathingGrid grid = game.getPathingGrid();
		final int start = cellAt(grid, unit);
		if (start < 0) {
			return new float[] { unit.getX(), unit.getY() };
		}
		final CargoGround ground = game.getCargoGround(unit.getMovementType());
		ground.look(grid, unit);
		final int width = grid.getWidth();
		final int goalCellX = grid.getCellX(goalX);
		final int goalCellY = grid.getCellY(goalY);
		if ((goalCellX >= 0) && (goalCellY >= 0) && (goalCellX < width) && (goalCellY < grid.getHeight())
				&& ground.contains((goalCellY * width) + goalCellX)) {
			return new float[] { goalX, goalY };
		}
		final int nearest = ground.nearest(grid, unit, goalX, goalY);
		return (nearest < 0) || (nearest == start) ? new float[] { unit.getX(), unit.getY() }
				: new float[] { grid.getWorldX(nearest % width), grid.getWorldY(nearest / width) };
	}

	/**
	 * Where a unit boarding a transport that cannot stand on its ground heads: the last land on its way to the
	 * transport before the first water. Measured on 1.29: a footman 8000 from a ship heads for water 1750 away rather
	 * than water nearer the ship 3000 away. With that water close by it is the shore nearest the transport. The unit's
	 * own position when there is none, or when the transport can sail to it there.
	 */
	public static float[] nearestShore(final CSimulation game, final CUnit unit, final CUnit transport,
			final float range) {
		final MovementType movementType = unit.getMovementType();
		final MovementType transportMovementType = transport.getMovementType();
		if ((movementType == null) || (movementType == MovementType.FLY) || (movementType == MovementType.DISABLED)
				|| (transportMovementType == null) || (transportMovementType == MovementType.FLY)
				|| (transportMovementType == MovementType.DISABLED)) {
			return nearestReachable(game, unit, transport.getX(), transport.getY(), MEETING_SEARCH_RADIUS_CELLS);
		}
		final PathingGrid grid = game.getPathingGrid();
		final float[] own = { unit.getX(), unit.getY() };
		final int unitCell = cellAt(grid, unit);
		if ((unitCell < 0) || (cellAt(grid, transport) < 0)) {
			return own;
		}
		if (canSailWithin(grid, transport, unitCell, 0) && waterOf(game, transport).contains(unitCell)) {
			// Standing where the transport can sail (shallows), the unit waits for it there.
			return own;
		}
		final float[] shore = shoreOnTheWay(grid, unit, transport);
		final boolean close = (shore != null) && (unit.distance(shore[0], shore[1]) <= CBehaviorBoard.WAIT_DISTANCE);
		final float[] near = close ? shoreNearestTransport(game, unit, transport, range)
				: waterBesideIt(game, unit, transport, range, unitCell);
		return near != null ? near : shore != null ? shore : own;
	}

	private static float[] waterBesideIt(final CSimulation game, final CUnit unit, final CUnit transport,
			final float range, final int unitCell) {
		final PathingGrid grid = game.getPathingGrid();
		if (!canSailWithin(grid, transport, unitCell,
				(int) Math.ceil(range / CELL_SIZE) + (int) (NEAR_WATER_DISTANCE / CELL_SIZE) + 1)) {
			return null;
		}
		return besideIt(game, unit, new WaterInRange(grid, transport, range, waterOf(game, transport)),
				MEETING_SEARCH_RADIUS_CELLS);
	}

	/**
	 * Measured on 1.29: a unit that would have to walk off, but has water the transport can sail to within range of a
	 * place within 256 of itself, waits for the transport to sail to it.
	 */
	private static float[] besideIt(final CSimulation game, final CUnit unit, final WaterInRange water,
			final int radiusCells) {
		final float[] near = search(game, unit, unit.getX(), unit.getY(), water, radiusCells, false);
		return (near != null) && (StrictMath.hypot(near[0] - unit.getX(), near[1] - unit.getY()) <= NEAR_WATER_DISTANCE)
				? near
				: null;
	}

	/**
	 * With water close by the unit goes along the shore to the place nearest the transport, or takes the water beside
	 * it where the shore leads on farther than it would walk; null when there is neither.
	 */
	private static float[] shoreNearestTransport(final CSimulation game, final CUnit unit, final CUnit transport,
			final float range) {
		final PathingGrid grid = game.getPathingGrid();
		final int radiusCells = PAST_WAIT_DISTANCE_CELLS
				+ (int) ((CBehaviorBoard.WAIT_DISTANCE + unit.getUnitType().getCollisionSize()) / CELL_SIZE);
		// The water in range is nearly always the transport's own, which one short search shows; only where it does
		// not all the water the transport can sail to is looked through.
		final WaterInRange any = new WaterInRange(grid, transport, range, null);
		final float[] nearest = search(game, unit, transport.getX(), transport.getY(), any, radiusCells, false);
		if ((nearest == null) || isWayOverWater(grid, transport, any.found)) {
			if ((nearest == null) || (unit.distance(nearest[0], nearest[1]) <= CBehaviorBoard.WAIT_DISTANCE)) {
				return nearest;
			}
			final float[] beside = besideIt(game, unit, any, radiusCells);
			if ((beside == null) || isWayOverWater(grid, transport, any.found)) {
				return beside;
			}
		}
		final WaterInRange own = new WaterInRange(grid, transport, range, waterOf(game, transport));
		final float[] ownNearest = search(game, unit, transport.getX(), transport.getY(), own, radiusCells, false);
		return (ownNearest == null) || (unit.distance(ownNearest[0], ownNearest[1]) <= CBehaviorBoard.WAIT_DISTANCE)
				? ownNearest
				: besideIt(game, unit, own, radiusCells);
	}

	/** Whether a place has water the transport can sail to within range. */
	private static final class WaterInRange implements PointTest {
		private final PathingGrid grid;
		private final CUnit transport;
		private final float range;
		private final int rangeCells;
		/** The only water that counts, or null for any the transport has room on. */
		private final CargoGround water;
		private final IntIntMap room = new IntIntMap();
		/** The water of the last place that had some. */
		private int found = -1;

		private WaterInRange(final PathingGrid grid, final CUnit transport, final float range,
				final CargoGround water) {
			this.grid = grid;
			this.transport = transport;
			this.range = range;
			this.rangeCells = (int) Math.ceil(range / CELL_SIZE);
			this.water = water;
		}

		private boolean isWater(final int cellX, final int cellY) {
			final int cell = (cellY * this.grid.getWidth()) + cellX;
			if (this.water != null) {
				return this.water.contains(cell);
			}
			int known = this.room.get(cell, -1);
			if (known < 0) {
				known = this.grid.isCellPathable(cellX, cellY, this.transport.getMovementType(),
						this.transport.getUnitType().getCollisionSize()) ? 1 : 0;
				this.room.put(cell, known);
			}
			return known == 1;
		}

		@Override
		public boolean test(final float x, final float y) {
			final int cellX = this.grid.getCellX(x);
			final int cellY = this.grid.getCellY(y);
			for (int dy = -this.rangeCells; dy <= this.rangeCells; dy++) {
				for (int dx = -this.rangeCells; dx <= this.rangeCells; dx++) {
					final int nx = cellX + dx;
					final int ny = cellY + dy;
					if ((nx < 0) || (ny < 0) || (nx >= this.grid.getWidth()) || (ny >= this.grid.getHeight())) {
						continue;
					}
					if (isWater(nx, ny) && com.etheller.warsmash.util.RangeCheck.withinRange(this.grid.getWorldX(nx) - x,
							this.grid.getWorldY(ny) - y, this.range)) {
						this.found = (ny * this.grid.getWidth()) + nx;
						return true;
					}
				}
			}
			return false;
		}
	}

	/** Whether a short search leads from the cell to the transport where the transport can sail. */
	private static boolean isWayOverWater(final PathingGrid grid, final CUnit transport, final int from) {
		final float collisionSize = transport.getUnitType().getCollisionSize();
		final int width = grid.getWidth();
		final int height = grid.getHeight();
		final int goal = cellAt(grid, transport);
		final ShoreSearch open = new ShoreSearch(goal % width, goal / width, width);
		open.add(from, -1, 0, true);
		for (int looked = 0; looked < MOST_SHORE_CELLS; looked++) {
			final int node = open.poll();
			if (node < 0) {
				return false;
			}
			final int cell = open.cells[node];
			if (cell == goal) {
				return true;
			}
			for (int i = 0; i < NEIGHBOR_X.length; i++) {
				final int nextX = (cell % width) + NEIGHBOR_X[i];
				final int nextY = (cell / width) + NEIGHBOR_Y[i];
				if ((nextX < 0) || (nextY < 0) || (nextX >= width) || (nextY >= height)) {
					continue;
				}
				final int next = (nextY * width) + nextX;
				if ((open.nodes.get(next, -1) < 0) && ((next == goal)
						|| grid.isCellPathable(nextX, nextY, transport.getMovementType(), collisionSize))) {
					open.add(next, node, open.costs[node] + (i < 4 ? STRAIGHT : DIAGONAL), true);
				}
			}
		}
		return false;
	}

	/** The cell the unit stands on, -1 off the map. */
	private static int cellAt(final PathingGrid grid, final CUnit unit) {
		final int cellX = grid.getCellX(unit.getX());
		final int cellY = grid.getCellY(unit.getY());
		return (cellX >= 0) && (cellY >= 0) && (cellX < grid.getWidth()) && (cellY < grid.getHeight())
				? (cellY * grid.getWidth()) + cellX
				: -1;
	}

	/** Whether the ground lets the transport stand on any cell of the square round the cell. */
	private static boolean canSailWithin(final PathingGrid grid, final CUnit transport, final int cell,
			final int cells) {
		final int width = grid.getWidth();
		final int cellX = cell % width;
		final int cellY = cell / width;
		final float collisionSize = transport.getUnitType().getCollisionSize();
		for (int y = Math.max(cellY - cells, 0); y <= Math.min(cellY + cells, grid.getHeight() - 1); y++) {
			for (int x = Math.max(cellX - cells, 0); x <= Math.min(cellX + cells, width - 1); x++) {
				if (grid.isCellPathable(x, y, transport.getMovementType(), collisionSize)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Searches one way from the unit to the transport over land and water. When the search ends before it gets there
	 * and has met no water, the unit goes as near as it got; null when no way leads anywhere.
	 */
	private static float[] shoreOnTheWay(final PathingGrid grid, final CUnit unit, final CUnit transport) {
		final MovementType walk = unit.getMovementType();
		final MovementType sail = transport.getMovementType();
		final float collisionSize = unit.getUnitType().getCollisionSize();
		final int width = grid.getWidth();
		final int height = grid.getHeight();
		final int start = cellAt(grid, unit);
		final int goal = cellAt(grid, transport);
		final ShoreSearch open = new ShoreSearch(goal % width, goal / width, width);
		open.add(start, -1, 0, false);
		int end = -1;
		int looked = 0;
		while ((end < 0) && (looked < MOST_SHORE_CELLS)) {
			final int node = open.poll();
			if (node < 0) {
				break;
			}
			looked++;
			final int cell = open.cells[node];
			if (cell == goal) {
				end = node;
				break;
			}
			final int cellX = cell % width;
			final int cellY = cell / width;
			for (int i = 0; i < NEIGHBOR_X.length; i++) {
				final int nextX = cellX + NEIGHBOR_X[i];
				final int nextY = cellY + NEIGHBOR_Y[i];
				if ((nextX < 0) || (nextY < 0) || (nextX >= width) || (nextY >= height)) {
					continue;
				}
				final int next = (nextY * width) + nextX;
				final int cost = open.costs[node] + (i < 4 ? STRAIGHT : DIAGONAL);
				final int known = open.nodes.get(next, -1);
				if (known >= 0) {
					if (cost < open.costs[known]) {
						open.improve(known, node, cost);
					}
					continue;
				}
				final boolean land = grid.isCellPathable(nextX, nextY, walk, collisionSize);
				if (land || (next == goal) || isWaterFor(grid, nextX, nextY, walk, sail, collisionSize)) {
					open.add(next, node, cost, !land);
				}
			}
		}
		final boolean cutShort = (end < 0) && (looked == MOST_SHORE_CELLS);
		int shore = end >= 0 ? end : open.nearest;
		boolean metWater = false;
		for (int node = shore; node > 0; node = open.parents[node]) {
			if (open.water[node]) {
				metWater = true;
				shore = open.parents[node];
			}
		}
		if (!metWater && ((shore == 0) || ((end < 0) && !cutShort))) {
			return null;
		}
		return new float[] { grid.getWorldX(open.cells[shore] % width), grid.getWorldY(open.cells[shore] / width) };
	}

	/** Water, or the edge of it, where the water beside it leaves the unit no room to stand. */
	private static boolean isWaterFor(final PathingGrid grid, final int cellX, final int cellY, final MovementType walk,
			final MovementType sail, final float collisionSize) {
		if (grid.isCellPathable(cellX, cellY, sail)) {
			return true;
		}
		if (!grid.isCellPathable(cellX, cellY, walk)) {
			return false;
		}
		final int cells = PathingGrid.getFootprintCells(collisionSize);
		final int firstX = grid.getFootprintCellX(grid.getWorldX(cellX), cells);
		final int firstY = grid.getFootprintCellY(grid.getWorldY(cellY), cells);
		for (int y = Math.max(firstY, 0); y < Math.min(firstY + cells, grid.getHeight()); y++) {
			for (int x = Math.max(firstX, 0); x < Math.min(firstX + cells, grid.getWidth()); x++) {
				if (grid.isCellPathable(x, y, sail) && !grid.isCellPathable(x, y, walk)) {
					return true;
				}
			}
		}
		return false;
	}

	/** The cells of one search, best first; of two as good the one nearer the goal, then the one found first. */
	private static final class ShoreSearch {
		private final int goalX;
		private final int goalY;
		private final int width;
		private final IntIntMap nodes = new IntIntMap();
		private int[] cells = new int[256];
		private int[] parents = new int[256];
		private int[] costs = new int[256];
		private int[] left = new int[256];
		private boolean[] done = new boolean[256];
		private boolean[] water = new boolean[256];
		private int count;
		private long[] heap = new long[256];
		private int heapSize;
		/** The node looked at that is nearest the goal. */
		private int nearest;

		private ShoreSearch(final int goalX, final int goalY, final int width) {
			this.goalX = goalX;
			this.goalY = goalY;
			this.width = width;
		}

		private void add(final int cell, final int parent, final int cost, final boolean isWater) {
			final int node = this.count++;
			if (node == this.cells.length) {
				final int size = node * 2;
				this.cells = Arrays.copyOf(this.cells, size);
				this.parents = Arrays.copyOf(this.parents, size);
				this.costs = Arrays.copyOf(this.costs, size);
				this.left = Arrays.copyOf(this.left, size);
				this.done = Arrays.copyOf(this.done, size);
				this.water = Arrays.copyOf(this.water, size);
			}
			final int dx = Math.abs((cell % this.width) - this.goalX);
			final int dy = Math.abs((cell / this.width) - this.goalY);
			this.nodes.put(cell, node);
			this.cells[node] = cell;
			this.left[node] = (STRAIGHT * Math.max(dx, dy)) + ((DIAGONAL - STRAIGHT) * Math.min(dx, dy));
			this.water[node] = isWater;
			improve(node, parent, cost);
		}

		private void improve(final int node, final int parent, final int cost) {
			this.parents[node] = parent;
			this.costs[node] = cost;
			if (this.heapSize == this.heap.length) {
				this.heap = Arrays.copyOf(this.heap, this.heapSize * 2);
			}
			final long key = ((long) (cost + this.left[node]) << 38) | ((long) this.left[node] << 16) | node;
			int at = this.heapSize++;
			while ((at > 0) && (this.heap[(at - 1) / 2] > key)) {
				this.heap[at] = this.heap[(at - 1) / 2];
				at = (at - 1) / 2;
			}
			this.heap[at] = key;
		}

		/** The next node, -1 when there is none. */
		private int poll() {
			while (this.heapSize > 0) {
				final int node = (int) (this.heap[0] & 0xFFFF);
				final long last = this.heap[--this.heapSize];
				int at = 0;
				while (((2 * at) + 1) < this.heapSize) {
					int child = (2 * at) + 1;
					if (((child + 1) < this.heapSize) && (this.heap[child + 1] < this.heap[child])) {
						child++;
					}
					if (this.heap[child] >= last) {
						break;
					}
					this.heap[at] = this.heap[child];
					at = child;
				}
				this.heap[at] = last;
				if (!this.done[node]) {
					this.done[node] = true;
					if (this.left[node] < this.left[this.nearest]) {
						this.nearest = node;
					}
					return node;
				}
			}
			return -1;
		}
	}

	/** The water the transport can sail to. */
	private static CargoGround waterOf(final CSimulation game, final CUnit transport) {
		final CargoGround water = game.getCargoGround(transport.getMovementType());
		water.look(game.getPathingGrid(), transport);
		return water;
	}

	/**
	 * The reachable point where the test holds that lies best on the way from the unit to (goalX, goalY): the
	 * least distance from the unit plus distance on to the goal. Null when there is none within the search area.
	 */
	public static float[] reachableOnTheWay(final CSimulation game, final CUnit unit, final float goalX,
			final float goalY, final PointTest test) {
		final MovementType movementType = unit.getMovementType();
		if ((movementType == null) || (movementType == MovementType.DISABLED)) {
			return null;
		}
		return search(game, unit, goalX, goalY, test, DROP_SEARCH_RADIUS_CELLS, true);
	}

	private static float[] search(final CSimulation game, final CUnit unit, final float goalX, final float goalY,
			final PointTest test, final int radiusCells, final boolean onTheWay) {
		final MovementType movementType = unit.getMovementType();
		final PathingGrid grid = game.getPathingGrid();
		final float collisionSize = unit.getUnitType().getCollisionSize();
		final int startX = grid.getCellX(unit.getX());
		final int startY = grid.getCellY(unit.getY());
		final int goalCellX = grid.getCellX(goalX);
		final int goalCellY = grid.getCellY(goalY);
		final boolean flying = movementType == MovementType.FLY;
		final int width = grid.getWidth();
		final int height = grid.getHeight();
		if ((startX < 0) || (startY < 0) || (startX >= width) || (startY >= height)) {
			return null;
		}
		if (visited.length != (width * height)) {
			visited = new boolean[width * height];
			queue = new int[width * height];
		}
		else {
			Arrays.fill(visited, false);
		}
		int head = 0;
		int tail = 0;
		visited[(startY * width) + startX] = true;
		queue[tail++] = (startY * width) + startX;
		int bestX = startX;
		int bestY = startY;
		double bestDistance = CargoGround.distanceSquared(unit.getX(), unit.getY(), goalX, goalY);
		double bestScore = Double.MAX_VALUE;
		boolean found = false;
		while (head < tail) {
			final int packed = queue[head++];
			final int cellX = packed % width;
			final int cellY = packed / width;
			if (test != null) {
				final float worldX = grid.getWorldX(cellX);
				final float worldY = grid.getWorldY(cellY);
				final double score = (onTheWay ? StrictMath.hypot(worldX - unit.getX(), worldY - unit.getY()) : 0)
						+ StrictMath.hypot(goalX - worldX, goalY - worldY);
				if ((score < bestScore) && test.test(worldX, worldY)) {
					bestScore = score;
					bestX = cellX;
					bestY = cellY;
					found = true;
				}
			}
			else {
				if ((cellX == goalCellX) && (cellY == goalCellY)) {
					return new float[] { goalX, goalY };
				}
				final double distance = CargoGround.distanceSquared(grid.getWorldX(cellX), grid.getWorldY(cellY), goalX, goalY);
				if (distance < bestDistance) {
					bestDistance = distance;
					bestX = cellX;
					bestY = cellY;
				}
			}
			for (int i = 0; i < NEIGHBOR_X.length; i++) {
				final int nextX = cellX + NEIGHBOR_X[i];
				final int nextY = cellY + NEIGHBOR_Y[i];
				if ((nextX < 0) || (nextY < 0) || (nextX >= width) || (nextY >= height)
						|| (Math.abs(nextX - startX) > radiusCells) || (Math.abs(nextY - startY) > radiusCells)) {
					continue;
				}
				final int next = (nextY * width) + nextX;
				if (visited[next]) {
					continue;
				}
				visited[next] = true;
				if (flying || grid.isCellPathable(nextX, nextY, movementType, collisionSize)) {
					queue[tail++] = next;
				}
			}
		}
		if (test != null) {
			return found ? new float[] { grid.getWorldX(bestX), grid.getWorldY(bestY) } : null;
		}
		if ((bestX == startX) && (bestY == startY)) {
			return null;
		}
		return new float[] { grid.getWorldX(bestX), grid.getWorldY(bestY) };
	}
}
