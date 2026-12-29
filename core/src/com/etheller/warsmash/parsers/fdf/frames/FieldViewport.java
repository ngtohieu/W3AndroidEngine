package com.etheller.warsmash.parsers.fdf.frames;

/** A viewport whose interface can be shown larger than the field its frames are designed on. */
public interface FieldViewport {
	/** How many times larger than usual the game's own interface is shown; 1 at the usual size. */
	float getFieldZoom();
}
