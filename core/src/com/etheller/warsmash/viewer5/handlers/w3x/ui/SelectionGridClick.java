package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/** What a click on a unit's icon in the grid of the selected units does to the selection. */
final class SelectionGridClick {
	private SelectionGridClick() {
	}

	/**
	 * @param inActive   whether the clicked unit is of the type the panel shows
	 * @param inSubgroup whether a unit is in the clicked unit's subgroup, the clicked unit itself too
	 * @return the units selected from now on, null when they stay and the clicked unit's subgroup becomes the active one
	 */
	static <U> List<U> selectionAfter(final List<U> selected, final U clicked, final boolean shiftDown,
			final boolean controlDown, final boolean inActive, final Predicate<U> inSubgroup) {
		if (shiftDown || controlDown) {
			final List<U> after = new ArrayList<>(selected);
			if (shiftDown && controlDown) {
				after.removeIf(inSubgroup);
			}
			else if (shiftDown) {
				after.remove(clicked);
			}
			else {
				after.removeIf(inSubgroup.negate());
			}
			return after;
		}
		return inActive ? new ArrayList<>(Collections.singletonList(clicked)) : null;
	}

	/**
	 * The unit the panel shows after the selection changed: the one it showed, else another one of its subgroup, else
	 * the first.
	 */
	static <U> U leadAfter(final List<U> selection, final U lead, final Predicate<U> inLeadSubgroup) {
		if (selection.contains(lead)) {
			return lead;
		}
		for (final U unit : selection) {
			if (inLeadSubgroup.test(unit)) {
				return unit;
			}
		}
		return selection.isEmpty() ? null : selection.get(0);
	}
}
