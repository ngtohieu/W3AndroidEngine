package com.etheller.interpreter.ast.execution;

import java.util.HashMap;
import java.util.Map;

/**
 * Counts the threads a script stops on its own (a read of a value that was never set, a division by zero, the
 * operation limit, a wait where the thread cannot wait) per place in the script. A map script that does this on every
 * unit attack would otherwise write thousands of identical lines; the first stop of a place and every tenfold count
 * after it are logged.
 */
public final class ThreadStopLog {
	public static final int UNSET_LOCAL = 0;
	public static final int UNSET_GLOBAL = 1;
	public static final int DIVISION_BY_ZERO = 2;
	public static final int OPERATION_LIMIT = 3;
	public static final int WAIT = 4;
	public static final int NESTED_THREADS = 5;
	public static final int NESTED_FAILURE = 6;

	private final Map<Place, int[]> counts = new HashMap<>();

	/** @return the number of stops at this place so far if it is time to log one, else 0 */
	public int count(final Object function, final int kind, final int line, final int slot) {
		final Place place = new Place(function, kind, line, slot);
		int[] count = this.counts.get(place);
		if (count == null) {
			count = new int[1];
			this.counts.put(place, count);
		}
		final int total = ++count[0];
		int step = 1;
		while ((step <= total / 10) && (step < Integer.MAX_VALUE / 10)) {
			step *= 10;
		}
		return (total == step) ? total : 0;
	}

	public static String suffix(final int total) {
		return (total > 1) ? " (stop number " + total + " at this place)" : "";
	}

	private static final class Place {
		private final Object function;
		private final int kind;
		private final int line;
		private final int slot;

		private Place(final Object function, final int kind, final int line, final int slot) {
			this.function = function;
			this.kind = kind;
			this.line = line;
			this.slot = slot;
		}

		@Override
		public boolean equals(final Object other) {
			if (!(other instanceof Place)) {
				return false;
			}
			final Place place = (Place) other;
			return (this.function == place.function) && (this.kind == place.kind) && (this.line == place.line)
					&& (this.slot == place.slot);
		}

		@Override
		public int hashCode() {
			return (((System.identityHashCode(this.function) * 31) + this.kind) * 31 + this.line) * 31 + this.slot;
		}
	}
}
