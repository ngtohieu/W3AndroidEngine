package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;

/**
 * Remembers what a unit pick found, so that the several picks one tap makes at the same point (hover, kind of target,
 * order target, button up) walk the widgets once. A result is reused only while nothing a pick reads has changed: the
 * frame (widgets move, hide and die only in the viewer's update), the widget list, the point, the ray and the camera,
 * and only for a filter that answers the same for the same widget within a frame.
 */
public final class PickCache {
	/** A filter that, within one frame, always answers the same for the same widget and has no state a caller reads. */
	public interface SameWithinFrame extends CWidgetFilterFunction {
	}

	/** The screen point, the ray (near and far point) and the camera's view-projection matrix. */
	static final int KEY_LENGTH = 2 + 6 + 16;

	private static final int SLOTS = 4;

	private final CWidgetFilterFunction[] filters = new CWidgetFilterFunction[SLOTS];
	private final float[][] keys = new float[SLOTS][KEY_LENGTH];
	private final int[] frames = new int[SLOTS];
	private final int[] listVersions = new int[SLOTS];
	private final int[] listSizes = new int[SLOTS];
	private final RenderWidget[] results = new RenderWidget[SLOTS];
	private int next;

	public static boolean isCacheable(final CWidgetFilterFunction filter) {
		return (filter == CWidgetFilterFunction.ACCEPT_ALL) || (filter instanceof SameWithinFrame);
	}

	/** The slot that holds the answer for this pick, or -1. */
	int find(final CWidgetFilterFunction filter, final float[] key, final int frame, final int listVersion,
			final int listSize) {
		for (int i = 0; i < SLOTS; i++) {
			if ((this.filters[i] == filter) && (this.frames[i] == frame) && (this.listVersions[i] == listVersion)
					&& (this.listSizes[i] == listSize) && sameKey(this.keys[i], key)) {
				return i;
			}
		}
		return -1;
	}

	RenderWidget result(final int slot) {
		return this.results[slot];
	}

	void put(final CWidgetFilterFunction filter, final float[] key, final int frame, final int listVersion,
			final int listSize, final RenderWidget result) {
		final int slot = this.next;
		this.next = (slot + 1) % SLOTS;
		this.filters[slot] = filter;
		System.arraycopy(key, 0, this.keys[slot], 0, KEY_LENGTH);
		this.frames[slot] = frame;
		this.listVersions[slot] = listVersion;
		this.listSizes[slot] = listSize;
		this.results[slot] = result;
	}

	static boolean sameKey(final float[] a, final float[] b) {
		for (int i = 0; i < a.length; i++) {
			if (Float.floatToIntBits(a[i]) != Float.floatToIntBits(b[i])) {
				return false;
			}
		}
		return true;
	}
}
