package com.etheller.warsmash.viewer5.handlers.w3x.simulation.region;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.Quadtree;
import com.etheller.warsmash.util.QuadtreeIntersector;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

public class CRegionManager {
	private static final Rectangle tempRect = new Rectangle();
	private final Quadtree<CRegion> regionTree;
	private final PointChecker pointChecker = new PointChecker();
	private final Rectangle pointQuery = new Rectangle();
	/** Rows are made when a region first takes a cell in them: a big map has millions of cells and few regions. */
	private final List<CRegion>[][] cellRegions;
	/**
	 * The last change of a cell's list: the cells of a region mostly held the same list before and share the new one.
	 * The lists in the cells are never changed, a cell gets another one instead.
	 */
	@SavedTransient
	private transient List<CRegion> changedFrom;
	@SavedTransient
	private transient CRegion changedBy;
	@SavedTransient
	private transient boolean changeAdded;
	@SavedTransient
	private transient List<CRegion> changedTo;
	/** Empty between two steps. */
	@SavedTransient
	private transient List<UnitMove> runningMoves;
	private final PathingGrid pathingGrid;
	@SavedDefault("0")
	private int regionsMade;
	private transient int enterTriggerDepth;
	private transient CUnit silentEnterUnit;
	private final transient java.util.List<com.etheller.interpreter.ast.scope.trigger.Trigger> firingEnterTriggers = new ArrayList<>();

	public CRegionManager(final Rectangle entireMapBounds, final PathingGrid pathingGrid) {
		this.regionTree = new Quadtree<>(entireMapBounds, true);
		this.cellRegions = new List[pathingGrid.getHeight()][];
		this.pathingGrid = pathingGrid;
	}

	public CRegion createRegion() {
		final CRegion region = new CRegion();
		region.setMadeAs(++this.regionsMade);
		return region;
	}

	private List<CRegion> cellRegionsAt(final int y, final int x) {
		final List<CRegion>[] row = this.cellRegions[y];
		return (row == null) ? null : row[x];
	}

	/** A cell holds a region once, so that taking the cell out of the region takes it out of the cell. */
	private void addToCell(final CRegion region, final int y, final int x) {
		List<CRegion>[] row = this.cellRegions[y];
		if (row == null) {
			this.cellRegions[y] = row = new List[this.pathingGrid.getWidth()];
		}
		final List<CRegion> list = row[x];
		if ((list == null) || !list.contains(region)) {
			row[x] = changed(list, region, true);
		}
	}

	private void removeFromCell(final CRegion region, final int y, final int x) {
		final List<CRegion> list = cellRegionsAt(y, x);
		if ((list != null) && list.contains(region)) {
			this.cellRegions[y][x] = changed(list, region, false);
		}
	}

	private List<CRegion> changed(final List<CRegion> list, final CRegion region, final boolean added) {
		if ((this.changedBy != region) || (this.changedFrom != list) || (this.changeAdded != added)) {
			final List<CRegion> result;
			if (added) {
				result = new ArrayList<>((list == null ? 0 : list.size()) + 1);
				if (list != null) {
					result.addAll(list);
				}
				result.add(region);
			}
			else if (list.size() == 1) {
				result = null;
			}
			else {
				result = new ArrayList<>(list);
				result.remove(region);
			}
			this.changedBy = region;
			this.changedFrom = list;
			this.changeAdded = added;
			this.changedTo = result;
		}
		return this.changedTo;
	}

	public void addRectForRegion(final CRegion region, final Rectangle rect) {
		this.regionTree.add(region, rect);
	}

	public void removeRectForRegion(final CRegion region, final Rectangle rect) {
		this.regionTree.remove(region, rect);
	}

	/** The enter and leave events of one move of a unit that its triggers have not been told of yet. */
	public static final class UnitMove {
		private final CUnit unit;
		public final List<CRegion> entered;
		public final List<CRegion> left;

		private UnitMove(final CUnit unit, final List<CRegion> entered, final List<CRegion> left) {
			this.unit = unit;
			this.entered = entered;
			this.left = left;
		}
	}

	public boolean isRunningMoves() {
		return (this.runningMoves != null) && !this.runningMoves.isEmpty();
	}

	/** The last move of the unit whose triggers are running, or null. */
	public UnitMove getRunningMove(final CUnit unit) {
		for (int i = this.runningMoves.size() - 1; i >= 0; i--) {
			if (this.runningMoves.get(i).unit == unit) {
				return this.runningMoves.get(i);
			}
		}
		return null;
	}

	public UnitMove beginMove(final CUnit unit, final List<CRegion> entered, final List<CRegion> left) {
		final UnitMove move = new UnitMove(unit, (entered == null) ? new ArrayList<>(0) : entered,
				(left == null) ? new ArrayList<>(0) : left);
		if (this.runningMoves == null) {
			this.runningMoves = new ArrayList<>();
		}
		this.runningMoves.add(move);
		return move;
	}

	public void endMove(final UnitMove move) {
		this.runningMoves.remove(move);
	}

	/** Calls back on every region that has the cell the point is in; the call must not change the regions. */
	public void checkRegionsAt(final float x, final float y, final CRegionEnumFunction enumFunction) {
		this.pointChecker.reset(enumFunction, x, y);
		this.regionTree.intersect(this.pointQuery.set(x - 1f, y - 1f, 2f, 2f), this.pointChecker);
		if (this.pointChecker.includesComplex) {
			if (!isPointInMap(x, y)) {
				return;
			}
			final int cellY = this.pathingGrid.getCellY(y);
			final int cellX = this.pathingGrid.getCellX(x);
			final List<CRegion> cellRegionsAtPoint = cellRegionsAt(cellY, cellX);
			if (cellRegionsAtPoint != null) {
				for (int i = 0; i < cellRegionsAtPoint.size(); i++) {
					if (enumFunction.call(cellRegionsAtPoint.get(i))) {
						return;
					}
				}
			}
		}
	}

	private final class PointChecker implements QuadtreeIntersector<CRegion> {
		private CRegionEnumFunction delegate;
		private float x;
		private float y;
		private boolean includesComplex = false;

		PointChecker reset(final CRegionEnumFunction delegate, final float x, final float y) {
			this.delegate = delegate;
			this.x = x;
			this.y = y;
			this.includesComplex = false;
			return this;
		}

		@Override
		public boolean onIntersect(final CRegion intersectingObject) {
			if (intersectingObject.isComplexRegion()) {
				this.includesComplex = true;
				return false;
			}
			if (intersectingObject.isPointInSimpleCells(this.x, this.y, CRegionManager.this)) {
				return this.delegate.call(intersectingObject);
			}
			return false;
		}
	}

	/** The cells of the map a rect touches; none for a rect outside the map or inverted by a cell or more. */
	private static final class CellRange {
		private final int minX;
		private final int minY;
		private final int maxX;
		private final int maxY;

		private CellRange(final PathingGrid grid, final Rectangle rect) {
			this.minX = Math.max(0, grid.getCellX(rect.x));
			this.minY = Math.max(0, grid.getCellY(rect.y));
			// A rect may end exactly on the map edge, one cell past the last.
			this.maxX = Math.min(grid.getWidth() - 1, grid.getCellX(rect.x + rect.width));
			this.maxY = Math.min(grid.getHeight() - 1, grid.getCellY(rect.y + rect.height));
		}

		private boolean isEmpty() {
			return (this.maxX < this.minX) || (this.maxY < this.minY);
		}
	}

	/** The point is in a cell of the map; a point outside is in no region. */
	boolean isPointInMap(final float x, final float y) {
		return this.pathingGrid.contains(x, y);
	}

	/**
	 * A rect marks every cell it touches, so a region covers whole cells, as the cell-based complex regions do. Null for
	 * a rect that touches no cell of the map.
	 */
	public Rectangle snapToCells(final Rectangle rect) {
		final CellRange cells = new CellRange(this.pathingGrid, rect);
		if (cells.isEmpty()) {
			return null;
		}
		final float x = this.pathingGrid.getWorldX(cells.minX) - 16f;
		final float y = this.pathingGrid.getWorldY(cells.minY) - 16f;
		return new Rectangle(x, y, ((this.pathingGrid.getWorldX(cells.maxX) + 15f) - x),
				((this.pathingGrid.getWorldY(cells.maxY) + 15f) - y));
	}

	/** The point lies in a cell the bounds cover; a point outside the map is in no cell. */
	public boolean isPointInCellBounds(final Rectangle bounds, final float x, final float y) {
		final int cx = this.pathingGrid.getCellX(x);
		final int cy = this.pathingGrid.getCellY(y);
		return (cx >= this.pathingGrid.getCellX(bounds.x)) && (cx <= this.pathingGrid.getCellX(bounds.x + bounds.width))
				&& (cy >= this.pathingGrid.getCellY(bounds.y)) && (cy <= this.pathingGrid.getCellY(bounds.y + bounds.height));
	}

	public void addComplexRegionCells(final CRegion region, final Rectangle currentBounds) {
		final CellRange cells = new CellRange(this.pathingGrid, currentBounds);
		for (int x = cells.minX; x <= cells.maxX; x++) {
			for (int y = cells.minY; y <= cells.maxY; y++) {
				addToCell(region, y, x);
			}
		}
	}

	public void removeComplexRegionCells(final CRegion region, final Rectangle currentBounds) {
		final CellRange cells = new CellRange(this.pathingGrid, currentBounds);
		for (int x = cells.minX; x <= cells.maxX; x++) {
			for (int y = cells.minY; y <= cells.maxY; y++) {
				removeFromCell(region, y, x);
			}
		}
	}

	/**
	 * Shrinks the bounds to the cells the region still has, from each edge inward to the first one: mostly the edge
	 * itself, where a walk over all cells would take milliseconds for a region of the whole map.
	 */
	public void computeNewMinimumComplexRegionBounds(final CRegion region, final Rectangle complexRegionBounds) {
		final CellRange cells = new CellRange(this.pathingGrid, complexRegionBounds);
		int minY = cells.minY;
		while ((minY <= cells.maxY) && !hasCellInRow(region, minY, cells.minX, cells.maxX)) {
			minY++;
		}
		if ((minY > cells.maxY) || (cells.minX > cells.maxX)) {
			// No cell is left: the bounds of an empty region are a point, not inverted.
			complexRegionBounds.set(complexRegionBounds.x, complexRegionBounds.y, 0, 0);
			return;
		}
		int maxY = cells.maxY;
		while (!hasCellInRow(region, maxY, cells.minX, cells.maxX)) {
			maxY--;
		}
		int minX = cells.minX;
		while (!hasCellInColumn(region, minX, minY, maxY)) {
			minX++;
		}
		int maxX = cells.maxX;
		while (!hasCellInColumn(region, maxX, minY, maxY)) {
			maxX--;
		}
		final float newMinX = this.pathingGrid.getWorldX(minX) - 16f;
		final float newMinY = this.pathingGrid.getWorldY(minY) - 16f;
		complexRegionBounds.set(newMinX, newMinY, (this.pathingGrid.getWorldX(maxX) + 15f) - newMinX,
				(this.pathingGrid.getWorldY(maxY) + 15f) - newMinY);
	}

	private boolean hasCellInRow(final CRegion region, final int y, final int minX, final int maxX) {
		for (int x = minX; x <= maxX; x++) {
			if (hasCell(region, y, x)) {
				return true;
			}
		}
		return false;
	}

	private boolean hasCellInColumn(final CRegion region, final int x, final int minY, final int maxY) {
		for (int y = minY; y <= maxY; y++) {
			if (hasCell(region, y, x)) {
				return true;
			}
		}
		return false;
	}

	private boolean hasCell(final CRegion region, final int y, final int x) {
		final List<CRegion> list = cellRegionsAt(y, x);
		return (list != null) && list.contains(region);
	}

	public void addComplexRegionCell(final CRegion region, final float x, final float y,
			final Rectangle boundsToUpdate) {
		if (!isPointInMap(x, y)) {
			return;
		}
		final int cellX = this.pathingGrid.getCellX(x);
		final int cellY = this.pathingGrid.getCellY(y);
		addToCell(region, cellY, cellX);
		final float worldX = this.pathingGrid.getWorldX(cellX);
		final float worldY = this.pathingGrid.getWorldY(cellY);
		final float wMinX = worldX - 16f;
		final float wMinY = worldY - 16f;
		boundsToUpdate.merge(tempRect.set(wMinX, wMinY, 31f, 31f));
	}

	public void clearComplexRegionCell(final CRegion region, final float x, final float y,
			final Rectangle boundsToUpdate) {
		if (!isPointInMap(x, y)) {
			return;
		}
		final int cellX = this.pathingGrid.getCellX(x);
		final int cellY = this.pathingGrid.getCellY(y);
		removeFromCell(region, cellY, cellX);
		// A cell strictly inside the bounds leaves them as they are: other cells still reach every edge.
		final float worldX = this.pathingGrid.getWorldX(cellX);
		final float worldY = this.pathingGrid.getWorldY(cellY);
		if ((worldX - 16f > boundsToUpdate.x) && (worldX + 15f < boundsToUpdate.x + boundsToUpdate.width)
				&& (worldY - 16f > boundsToUpdate.y) && (worldY + 15f < boundsToUpdate.y + boundsToUpdate.height)) {
			return;
		}
		computeNewMinimumComplexRegionBounds(region, boundsToUpdate);
	}

	public boolean isPointInComplexRegion(final CRegion region, final float x, final float y) {
		if (!isPointInMap(x, y)) {
			return false;
		}
		final int cellX = this.pathingGrid.getCellX(x);
		final int cellY = this.pathingGrid.getCellY(y);
		final List<CRegion> list = cellRegionsAt(cellY, cellX);
		if (list != null) {
			return list.contains(region);
		}
		return false;
	}

	public void onUnitEnterRegion(final CUnit unit, final CRegion region) {
		onUnitEnterRegion(unit, region, null);
	}

	/** @param queued the triggers the event was queued for, or null for those the region has now */
	public void onUnitEnterRegion(final CUnit unit, final CRegion region, final List<CRegionTriggerEnter> queued) {
		if (region.isHandleReleased()) {
			return;
		}
		this.enterTriggerDepth++;
		try {
			// Measured on 1.29: events registered by a running trigger wait for the next unit, destroyed ones stop firing.
			final List<CRegionTriggerEnter> triggers = region.getEnterTriggers();
			if (!triggers.isEmpty()) {
				for (final CRegionTriggerEnter enterTrigger : new ArrayList<>(queued != null ? queued : triggers)) {
					if (triggers.contains(enterTrigger)) {
						// A unit made by a running enter trigger does not start that same trigger again; the others see it enter.
						if ((unit == this.silentEnterUnit) && this.firingEnterTriggers.contains(enterTrigger.getTrigger())) {
							continue;
						}
						this.firingEnterTriggers.add(enterTrigger.getTrigger());
						try {
							enterTrigger.fire(unit, region);
						}
						finally {
							this.firingEnterTriggers.remove(this.firingEnterTriggers.size() - 1);
						}
					}
				}
			}
		}
		finally {
			this.enterTriggerDepth--;
		}
	}

	private final transient List<CUnit> lateUnits = new ArrayList<>();

	/** A unit that has enter events waiting for the end of the script that made it. */
	public void queueLateUnit(final CUnit unit) {
		if (!this.lateUnits.contains(unit)) {
			this.lateUnits.add(unit);
		}
	}

	public List<CUnit> takeLateUnits() {
		if (this.lateUnits.isEmpty()) {
			return java.util.Collections.emptyList();
		}
		final List<CUnit> units = new ArrayList<>(this.lateUnits);
		this.lateUnits.clear();
		return units;
	}

	public boolean isRunningEnterTriggers() {
		return this.enterTriggerDepth > 0;
	}

	/**
	 * Measured on 1.29: a unit created while enter-region triggers run counts as inside its regions without firing
	 * them (Reforged Human06 replaces each unit entering a rect by a new one in the same rect).
	 */
	public void setSilentEnterUnit(final CUnit unit) {
		this.silentEnterUnit = unit;
	}

	public CUnit getSilentEnterUnit() {
		return this.silentEnterUnit;
	}

	public void onUnitLeaveRegion(final CUnit unit, final CRegion region) {
		if (region.isHandleReleased()) {
			return;
		}
		final List<CRegionTriggerLeave> triggers = region.getLeaveTriggers();
		if (!triggers.isEmpty()) {
			for (final CRegionTriggerLeave leaveTrigger : new ArrayList<>(triggers)) {
				if (triggers.contains(leaveTrigger)) {
					leaveTrigger.fire(unit, region);
				}
			}
		}
	}

}
