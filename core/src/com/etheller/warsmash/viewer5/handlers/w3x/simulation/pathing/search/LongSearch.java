package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.WayGateEdges;

/**
 * The first stage of the path search: the way over the terrain, without units, from square to square of
 * {@link TerrainSquares}. The place of a node is the smallest square through which it was first entered; costs and
 * the estimate are measured between places. A goal that is not reached is replaced by the node nearest to it among
 * those looked at; there is no second search.
 */
public final class LongSearch {
	private static final int NO_NODE = -1;

	private final OpenList open = new OpenList();
	private int[] stamps = new int[0];
	private int[] costs;
	private int[] parents;
	private int[] places;
	/** The way gate the way comes through to each node, NO_NODE for none. */
	private int[] throughGate;
	private int stamp;

	private TerrainSquares squares;
	private int width;
	private int goalX;
	private int goalY;
	private int current;
	private int currentX;
	private int currentY;

	private boolean reached;
	private boolean watchesScripts;
	private boolean metScripted;
	private int nodesTaken;
	private int[] way = new int[64];
	private int wayLength;

	/** Integer part of the length of a step of so many squares, a square being 24 long. */
	public static int measure(final int dx, final int dy) {
		final int scale = PathSearchConstants.SQUARE_COST;
		return (int) Math.sqrt((double) (scale * dx * scale * dx) + (scale * dy * scale * dy));
	}

	/**
	 * Searches between two squares, the start inside the map.
	 *
	 * @param gates the way gates to use, or null
	 */
	public void search(final TerrainSquares terrain, final int startX, final int startY, final int toX, final int toY,
			final int nodeLimit, final WayGateEdges gates) {
		begin(terrain, toX, toY);
		final int start = terrain.getNode(startX, startY);
		add(start, startX, startY, 0, NO_NODE, NO_NODE);
		if ((startX == toX) && (startY == toY)) {
			this.reached = true;
			collectWay(start);
			return;
		}
		final int goal = terrain.isOpen(toX, toY) ? terrain.getNode(toX, toY) : NO_NODE;
		int nearest = start;
		long nearestDistance = Long.MAX_VALUE;
		while (!this.open.isEmpty() && (this.nodesTaken < nodeLimit)) {
			final int node = this.open.take();
			this.nodesTaken++;
			if (node == goal) {
				this.reached = true;
				collectWay(node);
				return;
			}
			this.current = node;
			this.currentX = this.places[node] % this.width;
			this.currentY = this.places[node] / this.width;
			final long dx = this.currentX - toX;
			final long dy = this.currentY - toY;
			final long distance = (dx * dx) + (dy * dy);
			if (distance < nearestDistance) {
				nearestDistance = distance;
				nearest = node;
			}
			enterNeighbours(gates);
		}
		collectWay(nearest);
	}

	private void begin(final TerrainSquares terrain, final int toX, final int toY) {
		this.squares = terrain;
		this.width = terrain.getWidth();
		this.goalX = toX;
		this.goalY = toY;
		this.reached = false;
		this.nodesTaken = 0;
		this.watchesScripts = terrain.hasScripted();
		this.metScripted = false;
		final int count = this.width * terrain.getHeight();
		if (this.stamps.length < count) {
			this.stamps = new int[count];
			this.costs = new int[count];
			this.parents = new int[count];
			this.places = new int[count];
			this.throughGate = new int[count];
			this.stamp = 0;
		}
		if (++this.stamp == 0) {
			Arrays.fill(this.stamps, 0);
			this.stamp = 1;
		}
		this.open.clear(count);
	}

	private void enterNeighbours(final WayGateEdges gates) {
		final int size = this.squares.getNodeSize(this.current);
		final int x = this.current % this.width;
		final int y = this.current / this.width;
		final int endX = x + size;
		final int endY = y + size;
		for (int i = x; i < endX; i++) {
			enter(i, y - 1);
		}
		for (int i = y; i < endY; i++) {
			enter(endX, i);
		}
		for (int i = x; i < endX; i++) {
			enter(i, endY);
		}
		for (int i = y; i < endY; i++) {
			enter(x - 1, i);
		}
		enterCorner(endX, y - 1, endX - 1, y);
		enterCorner(endX, endY, endX - 1, endY - 1);
		enterCorner(x - 1, endY, x, endY - 1);
		enterCorner(x - 1, y - 1, x, y);
		if (gates != null) {
			for (int i = 0; i < gates.size(); i++) {
				if (this.squares.touchesGate(this.current, gates, i)) {
					final int toX = this.squares.getSquareX(gates.getToCellX(i));
					final int toY = this.squares.getSquareY(gates.getToCellY(i));
					if (this.squares.isOpen(toX, toY)) {
						enter(toX, toY, i);
					}
				}
			}
		}
	}

	/** A corner square is only entered when both squares beside the step are open. */
	private void enterCorner(final int x, final int y, final int innerX, final int innerY) {
		if (this.squares.isOpen(innerX, y) && this.squares.isOpen(x, innerY)) {
			enter(x, y);
		}
	}

	private void enter(final int x, final int y) {
		if (this.squares.isOpen(x, y)) {
			enter(x, y, NO_NODE);
		}
		else if (this.watchesScripts && !this.metScripted && this.squares.isScripted(x, y)) {
			this.metScripted = true;
		}
	}

	private void enter(final int x, final int y, final int gate) {
		final int node = this.squares.getNode(x, y);
		final int before = this.costs[this.current];
		if (this.stamps[node] != this.stamp) {
			add(node, x, y, before + ((gate != NO_NODE) ? PathSearchConstants.WAY_GATE_COST
					: measure(x - this.currentX, y - this.currentY)), this.current, gate);
			return;
		}
		final int placeX = this.places[node] % this.width;
		final int placeY = this.places[node] / this.width;
		final int cost = before + ((gate != NO_NODE) ? PathSearchConstants.WAY_GATE_COST
				: measure(placeX - this.currentX, placeY - this.currentY));
		if (cost < this.costs[node]) {
			this.costs[node] = cost;
			this.parents[node] = this.current;
			this.throughGate[node] = gate;
			this.open.put(node, cost + measure(placeX - this.goalX, placeY - this.goalY));
		}
	}

	private void add(final int node, final int x, final int y, final int cost, final int parent, final int gate) {
		this.stamps[node] = this.stamp;
		this.places[node] = (y * this.width) + x;
		this.costs[node] = cost;
		this.parents[node] = parent;
		this.throughGate[node] = gate;
		this.open.forget(node);
		this.open.put(node, cost + measure(x - this.goalX, y - this.goalY));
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

	/** Whether the node with the goal was reached; otherwise the way ends at the nearest node looked at. */
	public boolean isReached() {
		return this.reached;
	}

	public int getNodesTaken() {
		return this.nodesTaken;
	}

	/** The nodes of the way, that of the start and that of the end included. */
	public int getWayLength() {
		return this.wayLength;
	}

	public int getWayNode(final int index) {
		return this.way[this.wayLength - 1 - index];
	}

	public int getPlaceX(final int index) {
		return this.places[getWayNode(index)] % this.width;
	}

	public int getPlaceY(final int index) {
		return this.places[getWayNode(index)] / this.width;
	}

	/** Whether the way comes to the node through a way gate of the node before. */
	public boolean isThroughGate(final int index) {
		return this.throughGate[getWayNode(index)] != NO_NODE;
	}

	/** The gate of {@link #isThroughGate}. */
	public int getGate(final int index) {
		return this.throughGate[getWayNode(index)];
	}

	/** Whether the search came to closed ground beside cells that a script has changed. */
	public boolean hasMetScripted() {
		return this.metScripted;
	}

	/** Cost of the whole way. */
	public int getCost() {
		return this.costs[this.way[0]];
	}
}
