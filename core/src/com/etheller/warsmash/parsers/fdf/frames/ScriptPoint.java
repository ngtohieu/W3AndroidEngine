package com.etheller.warsmash.parsers.fdf.frames;

import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;

/** A point a map's script set: one on the screen itself keeps its place on the field whatever the interface size. */
public class ScriptPoint extends SetPoint {
	public ScriptPoint(final FramePoint myPoint, final UIFrame other, final FramePoint otherPoint, final float x,
			final float y) {
		super(myPoint, other, otherPoint, x, y);
	}
}
