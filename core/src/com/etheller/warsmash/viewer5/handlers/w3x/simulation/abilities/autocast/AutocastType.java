package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast;

import com.etheller.interpreter.ast.util.CHandle;

public enum AutocastType implements CHandle {
	NONE,
	LOWESTHP,
	HIGESTHP,
	ATTACKTARGETING,
	ATTACKINGALLY,
	ATTACKINGENEMY,
	FARTHESTVALID,
	NEARESTVALID,
	NEARESTENEMY,
	NOTARGET,

	NOAUTOCASTBEHAVIOR,

	FARTHESTATTACKINGENEMY,
	FARTHESTINFIGHT,
	/** A unit an attack has just hit. */
	BEINGATTACKED;

	@Override
	public int getHandleId() {
		return ordinal();
	}

	public static final AutocastType[] VALUES = values();
}
