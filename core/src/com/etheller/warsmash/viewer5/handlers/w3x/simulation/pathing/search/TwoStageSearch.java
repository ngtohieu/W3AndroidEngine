package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.WayGateEdges;

/**
 * Both stages together: the long way over the terrain, then local searches along it, each to the point some way ahead.
 * A walking unit makes the next local search on its way (see {@link LongWay}); {@link #findWay} makes all of them at
 * once, for a caller that wants the whole way. One is enough for all units, which search one after the other.
 */
public final class TwoStageSearch {
	private static final int TYPES = MovementType.values().length;

	private final PathingGrid grid;
	private final TerrainSquares[] squares = new TerrainSquares[TYPES * 2];
	private final LongSearch longSearch = new LongSearch();
	private final LocalSearch localSearch = new LocalSearch();
	private final SearchPath longWay = new SearchPath();
	private final SearchPath localWay = new SearchPath();
	private final SearchPath way = new SearchPath();
	private final LongWay wholeWay = new LongWay();
	private boolean reached;
	private int localNodes;
	private int mostLocalNodes;

	public TwoStageSearch(final PathingGrid grid) {
		this.grid = grid;
	}

	public TerrainSquares getSquares(final MovementType movementType, final boolean wide) {
		final int index = (movementType.ordinal() * 2) + (wide ? 1 : 0);
		if (this.squares[index] == null) {
			this.squares[index] = new TerrainSquares(this.grid, movementType, wide);
		}
		this.squares[index].refresh();
		return this.squares[index];
	}

	/**
	 * The first stage. The points between start and goal lie in the squares the nodes were entered through; one that
	 * ends short ends in the middle of its last node. A way of one point only is that of a unit that stays.
	 */
	public void findLongWay(final MovementType movementType, final float collisionRadius, final float startX,
			final float startY, final float goalX, final float goalY, final int nodeLimit, final WayGateEdges gates) {
		final boolean wide = PathFootprint.isWide(collisionRadius);
		final TerrainSquares terrain = getSquares(movementType, wide);
		this.longSearch.search(terrain, terrain.getSquareX(this.grid.getCellX(startX)),
				terrain.getSquareY(this.grid.getCellY(startY)),
				terrain.getSquareX(this.grid.getCellX(goalX)),
				terrain.getSquareY(this.grid.getCellY(goalY)), nodeLimit, gates);
		this.longWay.clear();
		this.longWay.add(startX, startY);
		final int length = this.longSearch.getWayLength();
		final int offset = wide ? PathSearchConstants.WIDE_WAY_POINT_CELL : PathSearchConstants.WAY_POINT_CELL;
		for (int i = 1; i < length; i++) {
			if (this.longSearch.isThroughGate(i)) {
				addGatePoint(terrain, gates, i, offset);
			}
			else if (i < (length - 1)) {
				addSquarePoint(this.longSearch.getPlaceX(i), this.longSearch.getPlaceY(i), offset);
			}
		}
		if (this.longSearch.isReached()) {
			this.longWay.add(goalX, goalY);
		}
		else if (length > 1) {
			final int node = this.longSearch.getWayNode(length - 1);
			final int half = terrain.getNodeSize(node) / 2;
			addSquarePoint((node % terrain.getWidth()) + half, (node / terrain.getWidth()) + half,
					half > 0 ? offset - 1 : offset);
		}
	}

	/** The point of a square before the gate, inside the area of the gate, that lies nearest to the point before. */
	private void addGatePoint(final TerrainSquares terrain, final WayGateEdges gates, final int index,
			final int offset) {
		final int gate = this.longSearch.getGate(index);
		final int node = this.longSearch.getWayNode(index - 1);
		final int size = terrain.getNodeSize(node);
		final float fromX = this.longWay.getX(this.longWay.size() - 1);
		final float fromY = this.longWay.getY(this.longWay.size() - 1);
		float bestX = 0;
		float bestY = 0;
		double nearest = Double.MAX_VALUE;
		// a gate smaller than a square may hold none of their points; any of its cells will do then
		for (int step = PathSearchConstants.SQUARE_CELLS; (step > 0) && (nearest == Double.MAX_VALUE); step--) {
			final int first = step == 1 ? 0 : offset;
			final int cellX = (node % terrain.getWidth()) * PathSearchConstants.SQUARE_CELLS;
			final int cellY = (node / terrain.getWidth()) * PathSearchConstants.SQUARE_CELLS;
			for (int up = first; up < ((size * PathSearchConstants.SQUARE_CELLS) + first); up += step) {
				for (int across = first; across < ((size * PathSearchConstants.SQUARE_CELLS) + first); across += step) {
					final float x = this.grid.getWorldX(cellX + across);
					final float y = this.grid.getWorldY(cellY + up);
					final double dx = x - fromX;
					final double dy = y - fromY;
					final double distance = (dx * dx) + (dy * dy);
					if ((distance < nearest) && gates.isInArea(gate, x, y)) {
						nearest = distance;
						bestX = x;
						bestY = y;
					}
				}
			}
		}
		if (nearest == Double.MAX_VALUE) {
			bestX = fromX;
			bestY = fromY;
		}
		this.longWay.add(gates.point(gate, bestX, bestY));
	}

	private void addSquarePoint(final int squareX, final int squareY, final int offset) {
		this.longWay.add(this.grid.getWorldX((squareX * PathSearchConstants.SQUARE_CELLS) + offset),
				this.grid.getWorldY((squareY * PathSearchConstants.SQUARE_CELLS) + offset));
	}

	/** One local search from a point to another, its way kept as cell centres with exact ends. */
	public void findLocalWay(final LocalField field, final float startX, final float startY, final float goalX,
			final float goalY) {
		this.localSearch.search(field, this.grid.getWidth(), this.grid.getHeight(),
				insideCell(this.grid.getCellX(startX), this.grid.getWidth()),
				insideCell(this.grid.getCellY(startY), this.grid.getHeight()), this.grid.getCellX(goalX),
				this.grid.getCellY(goalY), PathSearchConstants.LOCAL_LIMIT);
		this.localWay.clear();
		this.localWay.add(startX, startY);
		final int length = this.localSearch.getWayLength();
		final int centres = this.localSearch.isReached() ? length - 1 : length;
		for (int i = 1; i < centres; i++) {
			this.localWay.add(this.grid.getWorldX(this.localSearch.getWayX(i)),
					this.grid.getWorldY(this.localSearch.getWayY(i)));
		}
		if (this.localSearch.isReached()) {
			this.localWay.add(goalX, goalY);
		}
	}

	private static int insideCell(final int cell, final int count) {
		return Math.max(0, Math.min(cell, count - 1));
	}

	/** The long way and all the local ones along it, straightened. */
	public void findWay(final UnitField field, final MovementType movementType, final float collisionRadius,
			final float startX, final float startY, final float goalX, final float goalY, final int nodeLimit) {
		this.way.clear();
		this.way.add(startX, startY);
		this.reached = false;
		this.localNodes = 0;
		this.mostLocalNodes = 0;
		findLongWay(movementType, collisionRadius, startX, startY, goalX, goalY, nodeLimit, null);
		final LongWay ahead = this.wholeWay;
		ahead.getPoints().copyAfterStart(this.longWay);
		ahead.begin(this.longSearch.isReached(), startX, startY);
		while (ahead.hasMore()) {
			ahead.goAhead(this.grid, field);
			final int before = this.way.size() - 1;
			addPiece(field, this.way.getX(before), this.way.getY(before), ahead.getAheadX(), ahead.getAheadY());
			if (this.localSearch.isAtTarget()) {
				this.reached = true;
				return;
			}
			if (!this.localSearch.isReached() && (this.localWay.size() == 1)) {
				return;
			}
		}
		this.reached = this.longSearch.isReached() && this.localSearch.isReached();
	}

	/** One local search and its way, straightened; {@link #getWay} is that way alone then, its start left out. */
	void findPiece(final UnitField field, final float x, final float y, final float toX, final float toY) {
		this.way.clear();
		this.localNodes = 0;
		addPiece(field, x, y, toX, toY);
	}

	private void addPiece(final UnitField field, final float fromX, final float fromY, final float toX,
			final float toY) {
		findLocalWay(field, fromX, fromY, toX, toY);
		this.localNodes += this.localSearch.getNodesTaken();
		this.mostLocalNodes = Math.max(this.mostLocalNodes, this.localSearch.getNodesTaken());
		float x = fromX;
		float y = fromY;
		for (int next = 1; next < this.localWay.size(); next++) {
			next = WayStraightener.farthestInLine(this.grid, field, x, y, this.localWay, next);
			x = this.localWay.getX(next);
			y = this.localWay.getY(next);
			this.way.add(x, y);
		}
	}

	public LongSearch getLongSearch() {
		return this.longSearch;
	}

	public LocalSearch getLocalSearch() {
		return this.localSearch;
	}

	public SearchPath getLongWay() {
		return this.longWay;
	}

	public SearchPath getLocalWay() {
		return this.localWay;
	}

	/** What {@link #findWay} found, the start first; only the start when the unit stays. */
	public SearchPath getWay() {
		return this.way;
	}

	/** Whether the way goes to the goal itself or up to the unit it was for. */
	public boolean isReached() {
		return this.reached;
	}

	public int getLocalNodes() {
		return this.localNodes;
	}

	public int getMostLocalNodes() {
		return this.mostLocalNodes;
	}
}
