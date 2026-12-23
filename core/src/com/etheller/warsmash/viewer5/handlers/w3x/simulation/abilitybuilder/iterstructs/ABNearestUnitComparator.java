package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs;

import java.util.Comparator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** Sorts units by their distance to one unit, the nearest first. */
public class ABNearestUnitComparator implements Comparator<CUnit> {
	private final CUnit origin;

	public ABNearestUnitComparator(final CUnit origin) {
		this.origin = origin;
	}

	@Override
	public int compare(CUnit o1, CUnit o2) {
		return Double.compare(this.origin.distance(o1), this.origin.distance(o2));
	}

}
