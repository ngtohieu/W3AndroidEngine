package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.function.Supplier;

/**
 * A height only the render side can tell (the bounds of a model, the surface flyers are drawn over), found when the
 * render thread first asks for it. What is given such a height does not wait for it on the simulation thread; nothing a
 * script or the simulation can read depends on it.
 */
public final class DrawnHeight {
	private Supplier<Float> source;
	private float height;

	public DrawnHeight(final Supplier<Float> source) {
		this.source = source;
	}

	/** Render thread, or the only one. */
	public float get() {
		if (this.source != null) {
			this.height = this.source.get();
			this.source = null;
		}
		return this.height;
	}
}
