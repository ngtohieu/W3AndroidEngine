package com.etheller.warsmash.viewer5.handlers.w3x.simulation.region;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFormerly;

public class CRegion extends AllocatedHandle {
	private static final Comparator<CRegion> LATEST_FIRST = (a, b) -> Integer.compare(b.madeAs, a.madeAs);

	/** Counts the regions of the game as they are made; 0 for one of a save from before this was kept. */
	@SavedDefault("0")
	private int madeAs;
	private Rectangle currentBounds;
	private boolean complexRegion;
	private final List<CRegionTriggerEnter> enterTriggers = new ArrayList<>();
	private final List<CRegionTriggerLeave> leaveTriggers = new ArrayList<>();

	void setMadeAs(final int madeAs) {
		this.madeAs = madeAs;
	}

	/** Measured on 1.29: of the regions a unit enters or leaves by one move, the one made last has its event first. */
	public static void sortForEvents(final List<CRegion> regions) {
		if ((regions != null) && (regions.size() > 1)) {
			regions.sort(LATEST_FIRST);
		}
	}

	public void addRect(final Rectangle rect, final CRegionManager regionManager) {
		final Rectangle cells = regionManager.snapToCells(rect);
		if (cells == null) {
			return;
		}
		if (this.currentBounds == null) {
			this.currentBounds = cells;
			regionManager.addRectForRegion(this, this.currentBounds);
		}
		else {
			if (!this.complexRegion) {
				convertToComplexRegionAndAddRect(cells, regionManager);
			}
			else {
				complexRegionAddRect(cells, regionManager);
			}
		}
	}

	public void clearRect(final Rectangle rect, final CRegionManager regionManager) {
		if ((this.currentBounds == null) || (regionManager.snapToCells(rect) == null)) {
			return;
		}
		if (this.complexRegion) {
			regionManager.removeRectForRegion(this, this.currentBounds);
			regionManager.removeComplexRegionCells(this, rect);
			regionManager.computeNewMinimumComplexRegionBounds(this, this.currentBounds);
			regionManager.addRectForRegion(this, this.currentBounds);
		}
		else {
			this.complexRegion = true;
			regionManager.addComplexRegionCells(this, this.currentBounds);
			regionManager.removeComplexRegionCells(this, rect);
		}
	}

	public void remove(final CRegionManager regionManager) {
		if (this.currentBounds == null) {
			return;
		}
		if (this.complexRegion) {
			regionManager.removeComplexRegionCells(this, this.currentBounds);
		}
		regionManager.removeRectForRegion(this, this.currentBounds);
		this.currentBounds = null;
	}

	public void addCell(final float x, final float y, final CRegionManager regionManager) {
		if (!regionManager.isPointInMap(x, y)) {
			return;
		}
		if (this.currentBounds == null) {
			this.complexRegion = true;
			this.currentBounds = new Rectangle(x, y, 0, 0);
			regionManager.addComplexRegionCell(this, x, y, this.currentBounds);
			regionManager.addRectForRegion(this, this.currentBounds);
		}
		else {
			regionManager.removeRectForRegion(this, this.currentBounds);
			if (!this.complexRegion) {
				regionManager.addComplexRegionCells(this, this.currentBounds);
				this.complexRegion = true;
			}
			regionManager.addComplexRegionCell(this, x, y, this.currentBounds);
			regionManager.addRectForRegion(this, this.currentBounds);
		}
	}

	public void clearCell(final float x, final float y, final CRegionManager regionManager) {
		if (!regionManager.isPointInMap(x, y)) {
			return;
		}
		if (this.currentBounds == null) {
			return;
		}
		else {
			regionManager.removeRectForRegion(this, this.currentBounds);
			if (!this.complexRegion) {
				regionManager.addComplexRegionCells(this, this.currentBounds);
				this.complexRegion = true;
			}
			regionManager.clearComplexRegionCell(this, x, y, this.currentBounds);
			regionManager.addRectForRegion(this, this.currentBounds);
		}
	}

	private void complexRegionAddRect(final Rectangle cells, final CRegionManager regionManager) {
		regionManager.removeRectForRegion(this, this.currentBounds);
		regionManager.addComplexRegionCells(this, cells);
		this.currentBounds = this.currentBounds.merge(cells);
		regionManager.addRectForRegion(this, this.currentBounds);
	}

	private void convertToComplexRegionAndAddRect(final Rectangle cells, final CRegionManager regionManager) {
		regionManager.removeRectForRegion(this, this.currentBounds);
		this.complexRegion = true;
		regionManager.addComplexRegionCells(this, this.currentBounds);
		regionManager.addComplexRegionCells(this, cells);
		this.currentBounds = this.currentBounds.merge(cells);
		regionManager.addRectForRegion(this, this.currentBounds);
	}

	public boolean isComplexRegion() {
		return this.complexRegion;
	}

	public boolean contains(final float x, final float y, final CRegionManager regionManager) {
		if (this.currentBounds == null) {
			return false;
		}
		if (this.complexRegion) {
			return regionManager.isPointInComplexRegion(this, x, y);
		}
		return isPointInSimpleCells(x, y, regionManager);
	}

	boolean isPointInSimpleCells(final float x, final float y, final CRegionManager regionManager) {
		return (this.currentBounds != null) && regionManager.isPointInCellBounds(this.currentBounds, x, y);
	}

	public List<CRegionTriggerEnter> getEnterTriggers() {
		return this.enterTriggers;
	}

	public List<CRegionTriggerLeave> getLeaveTriggers() {
		return this.leaveTriggers;
	}

	public RemovableTriggerEvent add(final CRegionTriggerEnter triggerEnter) {
		this.enterTriggers.add(triggerEnter);
		return new EnterRegistration(this, triggerEnter);
	}

	public RemovableTriggerEvent add(final CRegionTriggerLeave leaveTrigger) {
		this.leaveTriggers.add(leaveTrigger);
		return new LeaveRegistration(this, leaveTrigger);
	}

	private static final class EnterRegistration extends RemovableTriggerEvent {
		@SavedFormerly("this$0")
		private final CRegion region;
		@SavedFormerly("val$triggerEnter")
		private final CRegionTriggerEnter triggerEnter;

		private EnterRegistration(final CRegion region, final CRegionTriggerEnter triggerEnter) {
			super(triggerEnter.getTrigger());
			this.region = region;
			this.triggerEnter = triggerEnter;
		}

		@Override
		public void remove() {
			this.region.enterTriggers.remove(this.triggerEnter);
		}
	}

	private static final class LeaveRegistration extends RemovableTriggerEvent {
		@SavedFormerly("this$0")
		private final CRegion region;
		@SavedFormerly("val$leaveTrigger")
		private final CRegionTriggerLeave leaveTrigger;

		private LeaveRegistration(final CRegion region, final CRegionTriggerLeave leaveTrigger) {
			super(leaveTrigger.getTrigger());
			this.region = region;
			this.leaveTrigger = leaveTrigger;
		}

		@Override
		public void remove() {
			this.region.leaveTriggers.remove(this.leaveTrigger);
		}
	}
}
