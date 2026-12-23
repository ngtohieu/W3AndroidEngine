package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.Arrays;
import java.util.List;

/**
 * Walks the lists of what works with a unit (its abilities, the listeners of its hits) as they were when the walk
 * began: a script inside a call may take any of them off the unit, or add to them, without another being called twice
 * or left out. A call may start walks of its own, which stand on top of this one, so no walk makes a copy to throw
 * away. Use: <code>for (int i = first; i &lt; end; i++)</code> with first from {@link #start} and end from
 * {@link #end()} right after it, and {@link #finish} with first in a finally block.
 */
public final class CListenerWalk {
	private Object[] entries = new Object[64];
	private int size;

	/** Returns the place of the list's first entry. */
	public int start(final List<?> list) {
		final int first = this.size;
		final int count = list.size();
		if ((first + count) > this.entries.length) {
			this.entries = Arrays.copyOf(this.entries, (first + count) * 2);
		}
		for (int i = 0; i < count; i++) {
			this.entries[first + i] = list.get(i);
		}
		this.size = first + count;
		return first;
	}

	/** The place after the last entry of the walk started last. */
	public int end() {
		return this.size;
	}

	@SuppressWarnings("unchecked")
	public <E> E get(final int place) {
		return (E) this.entries[place];
	}

	/** Whether the entry of a walk that started at first is still in its list. */
	public boolean isStillIn(final List<?> list, final int first, final int place) {
		final Object entry = this.entries[place];
		final int index = place - first;
		return ((index < list.size()) && (list.get(index) == entry)) || list.contains(entry);
	}

	public void finish(final int first) {
		Arrays.fill(this.entries, first, this.size, null);
		this.size = first;
	}
}
