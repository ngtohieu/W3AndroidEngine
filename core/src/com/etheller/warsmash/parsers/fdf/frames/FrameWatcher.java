package com.etheller.warsmash.parsers.fdf.frames;

/**
 * Told, on the thread that changes the interface, when a frame's visibility, its parent or the list of its children
 * changed, by the one that keeps a copy of what scripts read of the frame.
 */
public interface FrameWatcher {
	void changed(UIFrame frame);

	/** The text, the value, the opacity of the frame or whether it is enabled is not what it was. */
	void valuesChanged(UIFrame frame);
}
