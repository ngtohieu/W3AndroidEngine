package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.Map;
import java.util.TreeMap;

import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.Log;

/**
 * What became of the entries of one of a map's lists of placed objects, so that the log of a load says whether all of
 * them were made.
 */
final class LoadTally {
	static final String DROPPED = "dropped on load";

	private final String kind;
	private int made;
	/** Entries that make no object by their nature, by what they are; not an error. */
	private final Map<String, Integer> expected = new TreeMap<>();
	private final Map<String, Integer> dropped = new TreeMap<>();

	LoadTally(final String kind) {
		this.kind = kind;
	}

	void made() {
		this.made++;
	}

	void expected(final String what) {
		this.expected.merge(what, 1, Integer::sum);
	}

	/** @param id the type of the entry, for the report of data problems */
	void dropped(final String reason, final Object id) {
		this.dropped.merge(reason, 1, Integer::sum);
		DataErrors.record(DROPPED, this.kind + ", " + reason + " " + id);
	}

	private static int sum(final Map<String, Integer> counts) {
		int sum = 0;
		for (final int count : counts.values()) {
			sum += count;
		}
		return sum;
	}

	/** Such as "Placed units and items: 12 in the file, 9 made, 2 start location, 1 dropped (1 unknown id)". */
	String line() {
		final int droppedCount = sum(this.dropped);
		final StringBuilder line = new StringBuilder("Placed ").append(this.kind).append(": ")
				.append(this.made + sum(this.expected) + droppedCount).append(" in the file, ").append(this.made)
				.append(" made");
		for (final Map.Entry<String, Integer> entry : this.expected.entrySet()) {
			line.append(", ").append(entry.getValue()).append(' ').append(entry.getKey());
		}
		line.append(", ").append(droppedCount).append(" dropped");
		String separator = " (";
		for (final Map.Entry<String, Integer> entry : this.dropped.entrySet()) {
			line.append(separator).append(entry.getValue()).append(' ').append(entry.getKey());
			separator = ", ";
		}
		if (droppedCount != 0) {
			line.append(')');
		}
		return line.toString();
	}

	void log() {
		if (this.dropped.isEmpty()) {
			Log.info(line());
		}
		else {
			Log.warn(line());
		}
	}
}
