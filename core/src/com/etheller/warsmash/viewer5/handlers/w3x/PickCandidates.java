package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.List;

/**
 * The few widgets of the last pick that its point can reach at all, whatever filter it asked with, so that a tap's
 * next pick at the same point tries these and does not walk every widget of the map again. Good for as long as an
 * answer of {@link PickCache} is.
 */
final class PickCandidates<T> {
	final List<T> found = new ArrayList<>();
	private final float[] key;
	private int frame;
	private int listVersion;
	private int listSize;
	private long shownStep;
	private boolean filled;

	PickCandidates(final int keyLength) {
		this.key = new float[keyLength];
	}

	/**
	 * @param shownStep the step of the game on screen, which the places of trees are read from
	 * @return whether {@link #found} already holds the candidates of this pick; when not, it is empty and to be filled
	 */
	boolean isFor(final float[] key, final int frame, final int listVersion, final int listSize,
			final long shownStep) {
		if (this.filled && (this.frame == frame) && (this.listVersion == listVersion) && (this.listSize == listSize)
				&& (this.shownStep == shownStep) && PickCache.sameKey(this.key, key)) {
			return true;
		}
		System.arraycopy(key, 0, this.key, 0, this.key.length);
		this.frame = frame;
		this.listVersion = listVersion;
		this.listSize = listSize;
		this.shownStep = shownStep;
		this.filled = true;
		this.found.clear();
		return false;
	}
}
