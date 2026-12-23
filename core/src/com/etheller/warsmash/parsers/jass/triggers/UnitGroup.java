package com.etheller.warsmash.parsers.jass.triggers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.ListIterator;
import java.util.Map;
import java.util.Spliterator;
import java.util.function.Consumer;

import com.etheller.interpreter.ast.util.CAllocatedHandle;
import com.etheller.interpreter.ast.util.GoneFromGame;
import com.etheller.interpreter.ast.util.HandleWait;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

/**
 * Measured on 1.29: a removed unit leaves every group it was in, so ForGroup,
 * CountUnitsInGroup, FirstOfGroup and IsUnitInGroup no longer see it. Removed members are dropped on read.
 */
public class UnitGroup extends ArrayList<CUnit> implements CAllocatedHandle, GoneFromGame {
	/**
	 * Counts the units removed from the game or given another type. Only a change signal: it lets a group skip
	 * a pass over its members that could not find anything new; what a pass finds depends on the members alone.
	 */
	private static long removalEpoch = 1;
	public static void unitRemoved() {
		removalEpoch++;
	}

	public static void unitTypeChanged() {
		removalEpoch++;
	}

	private int handleId;
	private boolean handleReleased;
	private boolean handleIdKept;
	private int referenceCount;
	private HandleWait handleWait;
	/** How many times each unit is in the list, for contains; read only by key, never iterated. */
	@SavedTransient
	private Map<CUnit, Integer> counts;
	/** The list's modCount the counts match; any change made around the overrides below makes them stale. */
	@SavedTransient
	private int countsModCount;
	/** The removal epoch of the last pass that dropped removed units; 0 when none is known to be current. */
	@SavedTransient
	private long prunedEpoch;
	/** Where a unit goes, worked out from the list again after a change made around the overrides below. */
	@SavedTransient
	private UnitGroupRuns runs;
	@SavedTransient
	private int runsModCount;

	public UnitGroup(int handleId) {
		this.handleId = handleId;
	}

	@Override
	public int getHandleId() {
		return handleId;
	}

	@Override
	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	@Override
	public boolean releaseHandle() {
		if (this.handleReleased) {
			return false;
		}
		this.handleReleased = true;
		return true;
	}

	@Override
	public boolean isHandleReleased() {
		return this.handleReleased;
	}

	@Override
	public boolean isGoneFromGame() {
		return this.handleReleased;
	}

	@Override
	public void keepHandleId() {
		this.handleIdKept = true;
	}

	@Override
	public boolean isHandleIdKept() {
		return this.handleIdKept;
	}

	@Override
	public int changeReferenceCount(final int delta) {
		this.referenceCount += delta;
		return this.referenceCount;
	}

	@Override
	public int getReferenceCount() {
		return this.referenceCount;
	}

	@Override
	public void setHandleWait(final HandleWait wait) {
		this.handleWait = wait;
	}

	@Override
	public HandleWait getHandleWait() {
		return this.handleWait;
	}

	/**
	 * The place of a unit in the group: before the first one of its type that has a higher slot. When there is none, a
	 * hero goes to the front and any other unit to the end, which can tear the units of a type apart. A unit that is
	 * in the group already stays where it is.
	 */
	@Override
	public boolean add(final CUnit unit) {
		// First, as a unit that is gone now has no place any more.
		dropRemovedUnits();
		if (!runsValid()) {
			if (this.runs == null) {
				this.runs = new UnitGroupRuns();
			}
			this.runs.read(this, super.size());
		}
		final int index = this.runs.isRegular() && (unit != null) ? this.runs.add(this, super.size(), unit)
				: placeByWalk(unit);
		if (index == UnitGroupRuns.HELD) {
			this.runsModCount = this.modCount;
			return true;
		}
		final boolean indexed = countsValid();
		super.add(index, unit);
		this.runsModCount = this.modCount;
		if (unit == null) {
			this.runsModCount = -1;
		}
		else if (unit.isRemovedFromGame()) {
			this.prunedEpoch = 0;
		}
		if (indexed) {
			increment(unit);
			this.countsModCount = this.modCount;
		}
		return true;
	}

	/** For a list whose units do not stand as {@link UnitGroupRuns} describes. */
	private int placeByWalk(final CUnit unit) {
		final int size = super.size();
		if (unit == null) {
			return size;
		}
		final CUnitType type = unit.getUnitType();
		final int slot = unit.getSlot();
		int index = -1;
		for (int i = 0; i < size; i++) {
			final CUnit other = super.get(i);
			if (other == unit) {
				return UnitGroupRuns.HELD;
			}
			if ((index == -1) && (other != null) && (other.getSlot() > slot) && (other.getUnitType() == type)) {
				index = i;
			}
		}
		if (index == -1) {
			index = (type != null) && type.isHero() ? 0 : size;
		}
		return index;
	}

	private boolean runsValid() {
		return (this.runs != null) && (this.runsModCount == this.modCount);
	}

	/** Appends a unit of a saved group, which has its members in their places already. */
	public void addSaved(final CUnit unit) {
		super.add(unit);
	}

	/** The unit at a place of the list as it is, for {@link UnitGroupRuns}. */
	CUnit getAsIs(final int index) {
		return super.get(index);
	}

	@Override
	public void add(final int index, final CUnit unit) {
		this.prunedEpoch = 0;
		super.add(index, unit);
	}

	@Override
	public boolean addAll(final int index, final Collection<? extends CUnit> units) {
		this.prunedEpoch = 0;
		return super.addAll(index, units);
	}

	private boolean countsValid() {
		return (this.counts != null) && (this.countsModCount == this.modCount);
	}

	private void increment(final CUnit unit) {
		this.counts.merge(unit, 1, Integer::sum);
	}

	private void decrement(final Object unit) {
		this.counts.computeIfPresent((CUnit) unit, (key, count) -> (count > 1) ? count - 1 : null);
	}

	private Map<CUnit, Integer> counts() {
		if (!countsValid()) {
			this.counts = new HashMap<>();
			for (int i = 0; i < super.size(); i++) {
				increment(super.get(i));
			}
			this.countsModCount = this.modCount;
		}
		return this.counts;
	}

	@Override
	public boolean remove(final Object o) {
		if (!counts().containsKey(o)) {
			return false;
		}
		removeAt(super.indexOf(o));
		decrement(o);
		this.countsModCount = this.modCount;
		return true;
	}

	@Override
	public CUnit remove(final int index) {
		final boolean indexed = countsValid();
		final CUnit removed = removeAt(index);
		if (indexed) {
			decrement(removed);
			this.countsModCount = this.modCount;
		}
		return removed;
	}

	private CUnit removeAt(final int index) {
		final boolean valid = runsValid();
		final CUnit removed = super.remove(index);
		if (valid) {
			this.runs.removed(this, index);
			this.runsModCount = this.modCount;
		}
		return removed;
	}

	@Override
	public boolean removeAll(final Collection<?> units) {
		if (units == this) {
			final boolean changed = !super.isEmpty();
			clear();
			return changed;
		}
		counts();
		final boolean changed = super.removeIf(units::contains);
		if (changed) {
			for (final Object unit : units) {
				this.counts.remove(unit);
			}
			this.countsModCount = this.modCount;
		}
		return changed;
	}

	@Override
	public void clear() {
		super.clear();
		this.counts = null;
	}

	@Override
	public CUnit set(final int index, final CUnit unit) {
		this.counts = null;
		this.runsModCount = -1;
		this.prunedEpoch = 0;
		return super.set(index, unit);
	}

	/**
	 * The order of the units of one player's computer and of a Mass Teleport: units made after the game started first,
	 * newest first (by handle id); then those made while the map was loading, by type, the type made last first, and in
	 * a type in the order they were made.
	 */
	public static boolean precedes(final CUnit unit, final CUnit other) {
		final boolean unitFromStart = unit.isMadeBeforeStart();
		final boolean otherFromStart = other.isMadeBeforeStart();
		if (unitFromStart != otherFromStart) {
			return otherFromStart;
		}
		if (!unitFromStart) {
			return other.getHandleId() < unit.getHandleId();
		}
		final int unitTypeLast = unit.getStartTypeLastIndex();
		final int otherTypeLast = other.getStartTypeLastIndex();
		if (unitTypeLast != otherTypeLast) {
			return unitTypeLast > otherTypeLast;
		}
		return unit.getStartCreationIndex() < other.getStartCreationIndex();
	}

	@Override
	public boolean addAll(final Collection<? extends CUnit> units) {
		for (final CUnit unit : units) {
			add(unit);
		}
		return !units.isEmpty();
	}

	private void dropRemovedUnits() {
		if (this.prunedEpoch == removalEpoch) {
			return;
		}
		this.prunedEpoch = removalEpoch;
		// for the units that have another type now
		this.runsModCount = -1;
		final boolean indexed = countsValid();
		final boolean changed = super.removeIf(unit -> {
			if ((unit != null) && unit.isRemovedFromGame()) {
				if (indexed) {
					decrement(unit);
				}
				return true;
			}
			return false;
		});
		if (changed && indexed) {
			this.countsModCount = this.modCount;
		}
	}

	@Override
	public int size() {
		dropRemovedUnits();
		return super.size();
	}

	@Override
	public boolean isEmpty() {
		dropRemovedUnits();
		return super.isEmpty();
	}

	@Override
	public CUnit get(final int index) {
		dropRemovedUnits();
		return super.get(index);
	}

	@Override
	public boolean contains(final Object o) {
		dropRemovedUnits();
		return counts().containsKey(o);
	}

	@Override
	public int indexOf(final Object o) {
		dropRemovedUnits();
		return counts().containsKey(o) ? super.indexOf(o) : -1;
	}

	@Override
	public Iterator<CUnit> iterator() {
		dropRemovedUnits();
		return super.iterator();
	}

	@Override
	public ListIterator<CUnit> listIterator() {
		dropRemovedUnits();
		return super.listIterator();
	}

	@Override
	public ListIterator<CUnit> listIterator(final int index) {
		dropRemovedUnits();
		return super.listIterator(index);
	}

	@Override
	public Spliterator<CUnit> spliterator() {
		dropRemovedUnits();
		return super.spliterator();
	}

	@Override
	public void forEach(final Consumer<? super CUnit> action) {
		dropRemovedUnits();
		super.forEach(action);
	}

	@Override
	public Object[] toArray() {
		// ForGroup walks a copy (new ArrayList<>(group)), which reads toArray.
		dropRemovedUnits();
		return super.toArray();
	}

	@Override
	public <T> T[] toArray(final T[] a) {
		dropRemovedUnits();
		return super.toArray(a);
	}

}
