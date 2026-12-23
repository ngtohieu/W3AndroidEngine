package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.WayGateEdges;

/**
 * Both stages together: the long way over the terrain, then local searches along it, each to the point some way ahead.
 * A walking unit makes the next local search on its way; {@link #findWay} makes all of them at once, for a caller
 * that wants the whole way. One is enough for all units, which search one after the other.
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
	private boolean reached;
	private int localNodes;
	private int mostLocalNodes;

	/** Where the point ahead on the long way is: the point of the way it is on the way to, and its position. */
	private int aheadNext;
	private float aheadX;
	private float aheadY;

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
		for (int i = 1; i < (length - 1); i++) {
			addSquarePoint(this.longSearch.getPlaceX(i), this.longSearch.getPlaceY(i), offset);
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
		this.aheadNext = 1;
		this.aheadX = startX;
		this.aheadY = startY;
		float x = startX;
		float y = startY;
		while (this.aheadNext < this.longWay.size()) {
			goAhead(field);
			findLocalWay(field, x, y, this.aheadX, this.aheadY);
			this.localNodes += this.localSearch.getNodesTaken();
			this.mostLocalNodes = Math.max(this.mostLocalNodes, this.localSearch.getNodesTaken());
			for (int next = 1; next < this.localWay.size(); next++) {
				next = WayStraightener.farthestInLine(this.grid, field, x, y, this.localWay, next);
				x = this.localWay.getX(next);
				y = this.localWay.getY(next);
				this.way.add(x, y);
			}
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

	/** Moves the point ahead on along the long way, and to the next bend when the unit has no room where it ends up. */
	private void goAhead(final UnitField field) {
		float left = PathSearchConstants.WALK_AHEAD;
		while (this.aheadNext < this.longWay.size()) {
			final float dx = this.longWay.getX(this.aheadNext) - this.aheadX;
			final float dy = this.longWay.getY(this.aheadNext) - this.aheadY;
			final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
			if (length > left) {
				final float x = this.aheadX + (dx * (left / length));
				final float y = this.aheadY + (dy * (left / length));
				if (field.isTerrainFree(this.grid.getCellX(x), this.grid.getCellY(y))) {
					this.aheadX = x;
					this.aheadY = y;
					return;
				}
				left = 0;
			}
			this.aheadX = this.longWay.getX(this.aheadNext);
			this.aheadY = this.longWay.getY(this.aheadNext);
			this.aheadNext++;
			left -= length;
			if (left <= 0) {
				return;
			}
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
