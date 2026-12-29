package com.etheller.warsmash.viewer5.handlers.mdx;

import java.nio.CharBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;

/**
 * One copy of equal key arrays while a model loads: the timelines of a model mostly have their keys at the same
 * frames, and many hold the same values.
 */
final class ArrayPool {
	private final HashMap<IntKey, int[]> ints = new HashMap<>();
	private final HashMap<CharBuffer, char[]> chars = new HashMap<>();
	private final HashMap<FloatKey, float[]> floats = new HashMap<>();
	// Where each pooled key array went in the model's key store.
	private final IdentityHashMap<Object, Integer> stored = new IdentityHashMap<>();

	int[] intern(final int[] array) {
		final int[] existing = this.ints.putIfAbsent(new IntKey(array), array);
		return existing == null ? array : existing;
	}

	char[] intern(final char[] array) {
		final char[] existing = this.chars.putIfAbsent(CharBuffer.wrap(array), array);
		return existing == null ? array : existing;
	}

	float[] intern(final float[] array) {
		if (array == null) {
			return null;
		}
		final float[] existing = this.floats.putIfAbsent(new FloatKey(array), array);
		return existing == null ? array : existing;
	}

	/** The offset in the store of the array's pooled copy, put there once. */
	int store(final KeyStore store, final int[] array) {
		final int[] pooled = intern(array);
		final Integer address = this.stored.get(pooled);
		if (address != null) {
			return address;
		}
		final int put = store.put(pooled);
		this.stored.put(pooled, put);
		return put;
	}

	/** The offset in the store of the array's pooled copy, put there once; -1 for null. */
	int store(final KeyStore store, final float[] array) {
		if (array == null) {
			return -1;
		}
		final float[] pooled = intern(array);
		final Integer address = this.stored.get(pooled);
		if (address != null) {
			return address;
		}
		final int put = store.put(pooled);
		this.stored.put(pooled, put);
		return put;
	}

	private static final class IntKey {
		private final int[] array;
		private final int hash;

		private IntKey(final int[] array) {
			this.array = array;
			this.hash = Arrays.hashCode(array);
		}

		@Override
		public int hashCode() {
			return this.hash;
		}

		@Override
		public boolean equals(final Object other) {
			return (other instanceof IntKey) && Arrays.equals(this.array, ((IntKey) other).array);
		}
	}

	private static final class FloatKey {
		private final float[] array;
		private final int hash;

		private FloatKey(final float[] array) {
			this.array = array;
			this.hash = Arrays.hashCode(array);
		}

		@Override
		public int hashCode() {
			return this.hash;
		}

		@Override
		public boolean equals(final Object other) {
			return (other instanceof FloatKey) && Arrays.equals(this.array, ((FloatKey) other).array);
		}
	}
}
