package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.ArrayList;
import java.util.List;

/**
 * One of the search queues of a player: a number of nodes its searches may use up until they are counted from zero
 * again, and the searches waiting for that. One starts while no more than that are used, and is never cut short then.
 */
public final class SearchPot<T> {
	private static final class Turn<T> {
		private final Object owner;
		/** Null when the owner has taken its search back; its place in the row is kept. */
		private T search;

		private Turn(final Object owner, final T search) {
			this.owner = owner;
			this.search = search;
		}
	}

	private final int budget;
	private int used;
	private final List<Turn<T>> waiting = new ArrayList<>();

	public SearchPot(final int budget) {
		this.budget = budget;
	}

	/** Puts a search at the end of the row, or in the place its owner has in it. */
	public void put(final Object owner, final T search) {
		final Turn<T> turn = turnOf(owner);
		if (turn != null) {
			turn.search = search;
		}
		else {
			this.waiting.add(new Turn<>(owner, search));
		}
	}

	/** Takes a search back; a new one of the same owner before its turn comes takes the same place. */
	public void withdraw(final Object owner) {
		final Turn<T> turn = turnOf(owner);
		if (turn != null) {
			turn.search = null;
		}
	}

	/** Gives up the owner's place. */
	public void leave(final Object owner) {
		this.waiting.remove(turnOf(owner));
	}

	private Turn<T> turnOf(final Object owner) {
		for (int i = 0; i < this.waiting.size(); i++) {
			if (this.waiting.get(i).owner == owner) {
				return this.waiting.get(i);
			}
		}
		return null;
	}

	/** The search whose turn it is, taken out of the row, or null when none may start now. */
	public T takeNext() {
		while ((this.used <= this.budget) && !this.waiting.isEmpty()) {
			final T search = this.waiting.remove(0).search;
			if (search != null) {
				return search;
			}
		}
		return null;
	}

	/** Counts the nodes a search has looked at. */
	public void use(final int nodes) {
		this.used += nodes;
	}

	public void reset() {
		this.used = 0;
	}

	public int getUsed() {
		return this.used;
	}

	/** The searches waiting, without the ones taken back. */
	public int size() {
		int count = 0;
		for (int i = 0; i < this.waiting.size(); i++) {
			if (this.waiting.get(i).search != null) {
				count++;
			}
		}
		return count;
	}
}
