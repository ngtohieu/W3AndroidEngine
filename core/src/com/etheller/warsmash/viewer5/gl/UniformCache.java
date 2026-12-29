package com.etheller.warsmash.viewer5.gl;

import com.etheller.warsmash.util.RenderMathUtils;

import java.util.Arrays;

/**
 * Remembers the last value sent for each uniform location of one program, so an unchanged value is not sent again.
 * Values are compared by their bits, so only an identical value is skipped. The methods return whether the value
 * must be sent; a negative location (an optimised-out uniform) never must.
 */
public final class UniformCache {
	/** Longer arrays cost more to compare than the call they would save. */
	public static final int MAX_CACHED_LENGTH = 16;

	private static final int LENGTH_BITS = 5;
	private static final int LENGTH_MASK = (1 << LENGTH_BITS) - 1;

	/**
	 * For each location the place of its values, and below it how many of them are known, 0 for none. The check is made
	 * thousands of times a frame, so all values lie in one array.
	 */
	private int[] places = new int[32];
	private float[] floats = new float[32 * 4];
	/** The first places are nobody's, so that place 0 stands for none. */
	private int used = MAX_CACHED_LENGTH;
	private int[] ints = new int[32];
	private boolean[] intKnown = new boolean[32];

	public void clear() {
		Arrays.fill(this.places, 0);
		this.used = MAX_CACHED_LENGTH;
		Arrays.fill(this.intKnown, false);
	}

	public boolean changed(final int location, final int value) {
		if (location < 0) {
			return false;
		}
		if (location >= this.ints.length) {
			grow(location);
		}
		final boolean known = this.intKnown[location];
		this.intKnown[location] = true;
		if (known && (this.ints[location] == value)) {
			return false;
		}
		this.ints[location] = value;
		return true;
	}

	public boolean changed(final int location, final float x) {
		if (location < 0) {
			return false;
		}
		int at = knownPlace(location, 1);
		if (at < 0) {
			at = makePlace(location, 1);
		}
		else if (same(at, x)) {
			return false;
		}
		this.floats[at] = x;
		return true;
	}

	public boolean changed(final int location, final float x, final float y) {
		if (location < 0) {
			return false;
		}
		int at = knownPlace(location, 2);
		if (at < 0) {
			at = makePlace(location, 2);
		}
		else if (same(at, x) && same(at + 1, y)) {
			return false;
		}
		this.floats[at] = x;
		this.floats[at + 1] = y;
		return true;
	}

	public boolean changed(final int location, final float x, final float y, final float z) {
		if (location < 0) {
			return false;
		}
		int at = knownPlace(location, 3);
		if (at < 0) {
			at = makePlace(location, 3);
		}
		else if (same(at, x) && same(at + 1, y) && same(at + 2, z)) {
			return false;
		}
		this.floats[at] = x;
		this.floats[at + 1] = y;
		this.floats[at + 2] = z;
		return true;
	}

	public boolean changed(final int location, final float x, final float y, final float z, final float w) {
		if (location < 0) {
			return false;
		}
		int at = knownPlace(location, 4);
		if (at < 0) {
			at = makePlace(location, 4);
		}
		else if (same(at, x) && same(at + 1, y) && same(at + 2, z) && same(at + 3, w)) {
			return false;
		}
		this.floats[at] = x;
		this.floats[at + 1] = y;
		this.floats[at + 2] = z;
		this.floats[at + 3] = w;
		return true;
	}

	public boolean changed(final int location, final float[] values, final int offset, final int length) {
		if (location < 0) {
			return false;
		}
		if (length > MAX_CACHED_LENGTH) {
			forget(location);
			return true;
		}
		int at = knownPlace(location, length);
		if (at < 0) {
			at = makePlace(location, length);
		}
		else {
			boolean differs = false;
			for (int i = 0; i < length; i++) {
				if (!same(at + i, values[offset + i])) {
					differs = true;
					break;
				}
			}
			if (!differs) {
				return false;
			}
		}
		RenderMathUtils.copy(values, offset, this.floats, at, length);
		return true;
	}

	/** For values written some way that bypasses the cache. */
	public void forget(final int location) {
		if ((location >= 0) && (location < this.places.length)) {
			this.places[location] &= ~LENGTH_MASK;
			this.intKnown[location] = false;
		}
	}

	private boolean same(final int at, final float value) {
		return Float.floatToRawIntBits(this.floats[at]) == Float.floatToRawIntBits(value);
	}

	/** Where the values of the location lie, -1 when not that many of them are known. */
	private int knownPlace(final int location, final int length) {
		if (location >= this.places.length) {
			return -1;
		}
		final int place = this.places[location];
		return (place & LENGTH_MASK) == length ? place >>> LENGTH_BITS : -1;
	}

	/** The place of the location, whose values are known from now on. */
	private int makePlace(final int location, final int length) {
		if (location >= this.places.length) {
			grow(location);
		}
		int at = this.places[location] >>> LENGTH_BITS;
		if (at == 0) {
			at = this.used;
			this.used += MAX_CACHED_LENGTH;
			if (this.used > this.floats.length) {
				this.floats = Arrays.copyOf(this.floats, this.used * 2);
			}
		}
		this.places[location] = (at << LENGTH_BITS) | length;
		return at;
	}

	private void grow(final int location) {
		final int size = Math.max(location + 1, this.places.length * 2);
		this.places = Arrays.copyOf(this.places, size);
		this.ints = Arrays.copyOf(this.ints, size);
		this.intKnown = Arrays.copyOf(this.intKnown, size);
	}
}
