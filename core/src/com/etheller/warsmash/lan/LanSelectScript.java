package com.etheller.warsmash.lan;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * The selections of -Dwarsmash.lan.select (see {@link LanHeadless}): "step:rawcode" or "step:rawcode:2", separated by
 * commas. The unit is the living one of that type with the lowest handle id, whoever owns it. It only says what to
 * select; the caller sends that as the player's own command.
 */
final class LanSelectScript {
	/** The second selection of a double click comes this many steps after the first. */
	static final int REPEAT_STEPS = 4;

	/** Where the selections go: the player's command sender. */
	interface Sender {
		void selectUnits(int[] deselectedUnitHandleIds, int[] selectedUnitHandleIds);
	}

	static final class Entry {
		final int step;
		final War3ID type;
		final int times;

		Entry(final int step, final War3ID type, final int times) {
			this.step = step;
			this.type = type;
			this.times = times;
		}
	}

	private final List<Entry> entries;
	private int next;
	/** What this script selected last. */
	private int[] selected = new int[0];
	/** The step of the second selection that is still to come, or -1. */
	private int repeatAt = -1;

	private LanSelectScript(final List<Entry> entries) {
		this.entries = entries;
	}

	static LanSelectScript parse(final String text) {
		final List<Entry> entries = new ArrayList<Entry>();
		for (final String part : text.split(",", -1)) {
			entries.add(entry(part.trim()));
		}
		entries.sort((a, b) -> Integer.compare(a.step, b.step));
		for (int i = 1; i < entries.size(); i++) {
			final Entry before = entries.get(i - 1);
			if ((before.times == 2) && (entries.get(i).step <= (before.step + REPEAT_STEPS))) {
				throw new IllegalArgumentException("the selection at step " + entries.get(i).step
						+ " comes before the double selection of step " + before.step + " is done");
			}
		}
		return new LanSelectScript(entries);
	}

	private static Entry entry(final String text) {
		final String[] fields = text.split(":", -1);
		if ((fields.length < 2) || (fields.length > 3)) {
			throw bad(text, "it is not <step>:<rawcode>[:<times>]");
		}
		final int step = number(text, fields[0]);
		if (step < 0) {
			throw bad(text, "the step is negative");
		}
		if (fields[1].length() != 4) {
			throw bad(text, "a rawcode has 4 characters");
		}
		final int times = fields.length < 3 ? 1 : number(text, fields[2]);
		if ((times != 1) && (times != 2)) {
			throw bad(text, "a unit is selected 1 or 2 times");
		}
		return new Entry(step, War3ID.fromString(fields[1]), times);
	}

	private static int number(final String text, final String field) {
		try {
			return Integer.parseInt(field);
		}
		catch (final NumberFormatException e) {
			throw bad(text, "\"" + field + "\" is not a number");
		}
	}

	private static IllegalArgumentException bad(final String text, final String why) {
		return new IllegalArgumentException("bad selection \"" + text + "\": " + why);
	}

	List<Entry> entries() {
		return this.entries;
	}

	/** The living unit of the type with the lowest handle id, or null. */
	static CUnit choose(final List<CUnit> units, final War3ID type) {
		CUnit chosen = null;
		for (final CUnit unit : units) {
			if (type.equals(unit.getTypeId()) && !unit.isDead()
					&& ((chosen == null) || (unit.getHandleId() < chosen.getHandleId()))) {
				chosen = unit;
			}
		}
		return chosen;
	}

	/** Whether {@link #step} has something to do at that step. */
	boolean isDue(final int tick) {
		return ((this.repeatAt >= 0) && (tick >= this.repeatAt))
				|| ((this.next < this.entries.size()) && (tick >= this.entries.get(this.next).step));
	}

	void step(final int tick, final List<CUnit> units, final Sender sender) {
		if ((this.repeatAt >= 0) && (tick >= this.repeatAt)) {
			this.repeatAt = -1;
			sender.selectUnits(this.selected, new int[0]);
			sender.selectUnits(new int[0], this.selected);
		}
		while ((this.next < this.entries.size()) && (tick >= this.entries.get(this.next).step)) {
			final Entry entry = this.entries.get(this.next++);
			final CUnit unit = choose(units, entry.type);
			if (unit == null) {
				Log.warn("LAN: no living " + entry.type + " to select at step " + tick);
				continue;
			}
			final int[] previous = this.selected;
			this.selected = new int[] { unit.getHandleId() };
			Log.warn("LAN: selecting " + entry.type + " " + unit.getHandleId() + " of player " + unit.getPlayerIndex()
					+ " at step " + tick);
			sender.selectUnits(previous, this.selected);
			if (entry.times == 2) {
				this.repeatAt = tick + REPEAT_STEPS;
			}
		}
	}
}
