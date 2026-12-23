package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

import com.etheller.interpreter.ast.util.EventLists;

/** The registrations of an event, walked as they were when the event fired (see {@link EventLists}). */
public final class CEventLists {
	private CEventLists() {
	}

	public static <E> Iterable<E> firing(final List<E> registered) {
		return EventLists.firing(registered);
	}

	/**
	 * Like {@link #firing}, but the newest registration first (1.29 runs the triggers of a unit state event that
	 * way); a registration removed while firing does not run.
	 */
	public static <E> Iterable<E> firingNewestFirst(final List<E> registered) {
		if (registered.isEmpty()) {
			return Collections.emptyList();
		}
		final List<E> atFiring = new ArrayList<>(registered);
		return () -> new Iterator<E>() {
			private int index = atFiring.size();
			private E upcoming;

			@Override
			public boolean hasNext() {
				while ((this.upcoming == null) && (this.index > 0)) {
					final int position = --this.index;
					final E candidate = atFiring.get(position);
					// unchanged lists are the rule: the entry is still where it was
					if (((position < registered.size()) && (registered.get(position) == candidate))
							|| registered.contains(candidate)) {
						this.upcoming = candidate;
					}
				}
				return this.upcoming != null;
			}

			@Override
			public E next() {
				if (!hasNext()) {
					throw new NoSuchElementException();
				}
				final E result = this.upcoming;
				this.upcoming = null;
				return result;
			}
		};
	}
}
