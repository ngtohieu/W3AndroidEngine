package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * What the interface and the scripts showed or sounded for a time in the steps of a skip (messages, minimap pings,
 * sounds). None of it is seen or heard meanwhile; at the end of the skip only what still lasts then comes, as far on as
 * it would be, in the order it began. Render thread only.
 */
public final class SkippedMoments {
	private static final int FIRST_PRUNE = 64;

	public interface Moment {
		/** Whether it is over at the step, so that nothing of it is left to show. */
		boolean isOver(int tick);

		/** The picture is shown again, at the step. */
		void show(int tick);
	}

	/** By what shows it: one that begins again takes the place of what it began before. */
	private final Map<Key, Moment> held = new LinkedHashMap<>();
	private int pruneAt = FIRST_PRUNE;
	private final List<IntConsumer> ends = new ArrayList<>();

	private static final class Key {
		private final Object object;

		Key(final Object object) {
			this.object = object;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(this.object);
		}

		@Override
		public boolean equals(final Object other) {
			return (other instanceof Key) && (((Key) other).object == this.object);
		}
	}

	public void hold(final Object owner, final Moment moment, final int tick) {
		final Key key = new Key(owner);
		this.held.remove(key);
		if (this.held.size() >= this.pruneAt) {
			this.held.values().removeIf(other -> other.isOver(tick));
			this.pruneAt = Math.max(FIRST_PRUNE, this.held.size() * 2);
		}
		this.held.put(key, moment);
	}

	/** To be told the end of every skip, before the moments held are shown. */
	public void atEnd(final IntConsumer skippedSteps) {
		this.ends.add(skippedSteps);
	}

	void showLasting(final int start, final int tick) {
		for (final IntConsumer end : this.ends) {
			end.accept(tick - start);
		}
		final List<Moment> moments = new ArrayList<>(this.held.values());
		this.held.clear();
		this.pruneAt = FIRST_PRUNE;
		for (final Moment moment : moments) {
			if (!moment.isOver(tick)) {
				moment.show(tick);
			}
		}
	}
}
