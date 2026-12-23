package com.etheller.warsmash.parsers.jass.triggers;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

/**
 * Finds the place of a unit in a {@link UnitGroup} without a walk over the group. The heroes stand in front. Behind them
 * the units are a row of runs, each some units of one type by rising slot; of two runs of a type the later one has the
 * higher slots, as a unit only goes to the end when its type has no higher one.
 */
final class UnitGroupRuns {
	/** The unit is in the group already. */
	static final int HELD = -1;
	private static final int FIRST_CAPACITY = 8;

	private int heroes;
	private int count;
	private CUnitType[] types = new CUnitType[FIRST_CAPACITY];
	/** By run: the slot of its last unit, and how many units it has. */
	private int[] lastSlots = new int[FIRST_CAPACITY];
	private int[] sizes = new int[FIRST_CAPACITY];
	private int kinds;
	/** The types with units in the runs, and a slot that none of a type's units is above. */
	private CUnitType[] kindTypes = new CUnitType[FIRST_CAPACITY];
	private int[] kindHighest = new int[FIRST_CAPACITY];
	private boolean regular;

	/** Whether the units stood as described above when the group was read; they do not after a change of a type. */
	boolean isRegular() {
		return this.regular;
	}

	void read(final UnitGroup group, final int size) {
		this.heroes = 0;
		this.count = 0;
		this.kinds = 0;
		this.regular = false;
		for (int i = 0; i < size; i++) {
			final CUnit unit = group.getAsIs(i);
			if (unit == null) {
				return;
			}
			final CUnitType type = unit.getUnitType();
			if (isHero(type)) {
				if (i != this.heroes) {
					return;
				}
				this.heroes++;
				continue;
			}
			final int slot = unit.getSlot();
			final int kind = kindOf(type);
			if (this.kindHighest[kind] > slot) {
				return;
			}
			this.kindHighest[kind] = slot;
			append(type, slot);
		}
		this.regular = true;
	}

	/** Counts a unit in and tells where in the list, which ends here, it goes, or that it is there. */
	int add(final UnitGroup group, final int end, final CUnit unit) {
		final CUnitType type = unit.getUnitType();
		final int slot = unit.getSlot();
		if (isHero(type)) {
			return addHero(group, unit, type, slot);
		}
		final int kind = kindOf(type);
		if (slot > this.kindHighest[kind]) {
			this.kindHighest[kind] = slot;
			append(type, slot);
			return end;
		}
		int start = this.heroes;
		for (int run = 0; run < this.count; run++) {
			final int size = this.sizes[run];
			if ((this.types[run] == type) && (this.lastSlots[run] >= slot)) {
				final int index = this.lastSlots[run] == slot ? start + size : firstAbove(group, slot, start, size);
				for (int i = index - 1; (i >= start) && (group.getAsIs(i).getSlot() == slot); i--) {
					if (group.getAsIs(i) == unit) {
						return HELD;
					}
				}
				if (this.lastSlots[run] != slot) {
					this.sizes[run]++;
					return index;
				}
			}
			start += size;
		}
		append(type, slot);
		return end;
	}

	private int kindOf(final CUnitType type) {
		int kind = 0;
		while ((kind < this.kinds) && (this.kindTypes[kind] != type)) {
			kind++;
		}
		if (kind == this.kinds) {
			if (kind == this.kindTypes.length) {
				this.kindTypes = Arrays.copyOf(this.kindTypes, kind * 2);
				this.kindHighest = Arrays.copyOf(this.kindHighest, kind * 2);
			}
			this.kindTypes[kind] = type;
			this.kindHighest[kind] = Integer.MIN_VALUE;
			this.kinds++;
		}
		return kind;
	}

	private int addHero(final UnitGroup group, final CUnit hero, final CUnitType type, final int slot) {
		int index = -1;
		for (int i = 0; i < this.heroes; i++) {
			final CUnit other = group.getAsIs(i);
			if (other == hero) {
				return HELD;
			}
			if ((index == -1) && (other.getUnitType() == type) && (other.getSlot() > slot)) {
				index = i;
			}
		}
		this.heroes++;
		return Math.max(0, index);
	}

	/** The first unit of a run with a higher slot; there is one. */
	private static int firstAbove(final UnitGroup group, final int slot, final int start, final int size) {
		int low = start;
		int high = (start + size) - 1;
		// the front first: a unit just made goes there
		int middle = start;
		while (low < high) {
			if (group.getAsIs(middle).getSlot() > slot) {
				high = middle;
			}
			else {
				low = middle + 1;
			}
			middle = (low + high) >>> 1;
		}
		return low;
	}

	private void append(final CUnitType type, final int slot) {
		if ((this.count > 0) && (this.types[this.count - 1] == type)) {
			this.lastSlots[this.count - 1] = slot;
			this.sizes[this.count - 1]++;
			return;
		}
		if (this.count == this.types.length) {
			this.types = Arrays.copyOf(this.types, this.count * 2);
			this.lastSlots = Arrays.copyOf(this.lastSlots, this.count * 2);
			this.sizes = Arrays.copyOf(this.sizes, this.count * 2);
		}
		this.types[this.count] = type;
		this.lastSlots[this.count] = slot;
		this.sizes[this.count++] = 1;
	}

	/** Counts out the unit that was at this place of the list until now. */
	void removed(final UnitGroup group, final int index) {
		if (!this.regular) {
			return;
		}
		if (index < this.heroes) {
			this.heroes--;
			return;
		}
		int run = 0;
		int end = this.heroes + this.sizes[0];
		while (index >= end) {
			end += this.sizes[++run];
		}
		if (--this.sizes[run] == 0) {
			this.count--;
			System.arraycopy(this.types, run + 1, this.types, run, this.count - run);
			System.arraycopy(this.lastSlots, run + 1, this.lastSlots, run, this.count - run);
			System.arraycopy(this.sizes, run + 1, this.sizes, run, this.count - run);
		}
		else if (index == (end - 1)) {
			this.lastSlots[run] = group.getAsIs(index - 1).getSlot();
		}
	}

	private static boolean isHero(final CUnitType type) {
		return (type != null) && type.isHero();
	}
}
