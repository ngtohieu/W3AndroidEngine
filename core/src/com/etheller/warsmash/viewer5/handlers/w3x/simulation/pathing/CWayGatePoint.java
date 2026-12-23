package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A point of a path in the area of a Way Gate: from there the path goes on where the gate leads. */
public final class CWayGatePoint extends CPathPoint {
	public final CUnit gate;
	public final float toX;
	public final float toY;

	CWayGatePoint(final float x, final float y, final CUnit gate, final float toX, final float toY) {
		super(x, y);
		this.gate = gate;
		this.toX = toX;
		this.toY = toY;
	}
}
