package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.Arrays;

/**
 * The second stage of the path search: the next piece of the way on cells of 32 units, round the units that stand
 * there. A goal that is not reached is replaced by the nearest cell looked at.
 */
public final class LocalSearch {
	private static final int[] STEP_X = { -1, 0, 1, -1, 1, -1, 0, 1 };
	private static final int[] STEP_Y = { -1, -1, -1, 0, 0, 1, 1, 1 };
	private static final int NO_NODE = -1;
	private static final int CLOSED = Integer.MIN_VALUE;

	private final OpenList open = new OpenList();
	/** For each cell of the map the number of its node, counted from firstNumber; lower numbers are of older searches. */
	private int[] numbers = new int[0];
	private int firstNumber = 1;
	private int[] cellXs = new int[0];
	private int[] cellYs;
	/** Cost of the way to the cell so far; CLOSED when the unit cannot stand there. */
	private int[] costs;
	private int[] parents;
	private int nodes;

	private LocalField field;
	private int width;
	private int height;
	private int goalX;
	private int goalY;

	private boolean reached;
	private boolean atTarget;
	private int nodesTaken;
	private int[] way = new int[64];
	private int wayLength;

	/** A whole number close to the length of a way without obstacles, a cell being 15 long. */
	public static int estimate(final int dx, final int dy) {
		final int cellsX = Math.abs(dx);
		final int cellsY = Math.abs(dy);
		final int longer = PathSearchConstants.LOCAL_STRAIGHT_COST * Math.max(cellsX, cellsY);
		final int shorter = PathSearchConstants.LOCAL_STRAIGHT_COST * Math.min(cellsX, cellsY);
		if ((longer / 4) < shorter) {
			final int part = shorter + (shorter / 2);
			return ((longer + (part / 4) + (part / 128)) + (longer / 64)) - (longer / 16);
		}
		return longer;
	}

	/** Searches between two cells of a map of the given size, the start inside it. */
	public void search(final LocalField localField, final int mapWidth, final int mapHeight, final int startX,
			final int startY, final int toX, final int toY, final int nodeLimit) {
		begin(localField, mapWidth, mapHeight, toX, toY, nodeLimit);
		final int start = number(startX, startY);
		this.costs[start] = 0;
		this.parents[start] = NO_NODE;
		this.open.put(start, estimate(startX - toX, startY - toY));
		int nearest = start;
		long nearestDistance = Long.MAX_VALUE;
		while (!this.open.isEmpty() && (this.nodesTaken < nodeLimit)) {
			final int node = this.open.take();
			this.nodesTaken++;
			final int x = this.cellXs[node];
			final int y = this.cellYs[node];
			this.reached = (x == toX) && (y == toY);
			this.atTarget = localField.isAtTarget(x, y);
			if (this.reached || this.atTarget) {
				collectWay(node);
				return;
			}
			final long dx = x - toX;
			final long dy = y - toY;
			final long distance = (dx * dx) + (dy * dy);
			if (distance < nearestDistance) {
				nearestDistance = distance;
				nearest = node;
			}
			enterNeighbours(node, x, y);
		}
		collectWay(nearest);
	}

	private void begin(final LocalField localField, final int mapWidth, final int mapHeight, final int toX,
			final int toY, final int nodeLimit) {
		this.field = localField;
		this.width = mapWidth;
		this.height = mapHeight;
		this.goalX = toX;
		this.goalY = toY;
		this.reached = false;
		this.atTarget = false;
		this.nodesTaken = 0;
		this.firstNumber += this.nodes;
		this.nodes = 0;
		final int most = (int) Math.min((nodeLimit * 8L) + 1, (long) mapWidth * mapHeight);
		if (this.numbers.length < (mapWidth * mapHeight)) {
			this.numbers = new int[mapWidth * mapHeight];
			this.firstNumber = 1;
		}
		else if ((this.firstNumber + most) < 0) {
			Arrays.fill(this.numbers, 0);
			this.firstNumber = 1;
		}
		if (this.cellXs.length < most) {
			this.cellXs = new int[most];
			this.cellYs = new int[most];
			this.costs = new int[most];
			this.parents = new int[most];
		}
		this.open.clear(most);
	}

	private void enterNeighbours(final int node, final int x, final int y) {
		for (int i = 0; i < STEP_X.length; i++) {
			final int nextX = x + STEP_X[i];
			final int nextY = y + STEP_Y[i];
			final boolean diagonal = (STEP_X[i] != 0) && (STEP_Y[i] != 0);
			// the footprint in the two cells beside a diagonal step covers all it sweeps over
			if (!isFree(nextX, nextY) || (diagonal && (!isFree(nextX, y) || !isFree(x, nextY)))) {
				continue;
			}
			final int next = number(nextX, nextY);
			final int cost = this.costs[node]
					+ (diagonal ? PathSearchConstants.LOCAL_DIAGONAL_COST : PathSearchConstants.LOCAL_STRAIGHT_COST);
			if (cost < this.costs[next]) {
				this.costs[next] = cost;
				this.parents[next] = node;
				this.open.put(next, cost + estimate(nextX - this.goalX, nextY - this.goalY));
			}
		}
	}

	private boolean isFree(final int x, final int y) {
		return (x >= 0) && (y >= 0) && (x < this.width) && (y < this.height) && (this.costs[number(x, y)] != CLOSED);
	}

	/** The node of a cell; a new one asks once whether the unit can stand there. */
	private int number(final int x, final int y) {
		final int cell = (y * this.width) + x;
		final int known = this.numbers[cell] - this.firstNumber;
		if (known >= 0) {
			return known;
		}
		final int node = this.nodes++;
		this.numbers[cell] = this.firstNumber + node;
		this.cellXs[node] = x;
		this.cellYs[node] = y;
		this.costs[node] = this.field.isFree(x, y) ? Integer.MAX_VALUE : CLOSED;
		this.open.forget(node);
		return node;
	}

	private void collectWay(final int end) {
		this.wayLength = 0;
		for (int node = end; node != NO_NODE; node = this.parents[node]) {
			if (this.wayLength == this.way.length) {
				this.way = Arrays.copyOf(this.way, this.wayLength * 2);
			}
			this.way[this.wayLength++] = node;
		}
	}

	/** Whether the cell of the goal was reached. */
	public boolean isReached() {
		return this.reached;
	}

	/** Whether the way ends beside the unit it goes to. */
	public boolean isAtTarget() {
		return this.atTarget;
	}

	public int getNodesTaken() {
		return this.nodesTaken;
	}

	/** The cells of the way, those of the start and the end included. */
	public int getWayLength() {
		return this.wayLength;
	}

	public int getWayX(final int index) {
		return this.cellXs[this.way[this.wayLength - 1 - index]];
	}

	public int getWayY(final int index) {
		return this.cellYs[this.way[this.wayLength - 1 - index]];
	}
}
