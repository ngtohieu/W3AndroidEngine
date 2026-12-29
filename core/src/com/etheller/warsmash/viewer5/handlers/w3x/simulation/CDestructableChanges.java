package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

/**
 * Which destructables changed last, for what keeps a copy of all of them (the frames for the render side): a map has
 * thousands of trees, and in most steps none of them changes. Written and read between the start and the end of a step
 * by the thread that makes it; the game itself never reads it.
 */
public final class CDestructableChanges {
	static final int KEPT = 256;

	private final CDestructable[] last = new CDestructable[KEPT];
	private long count;
	private int restarts;

	void add(final CDestructable destructable) {
		if (destructable.isRemovedFromGame()) {
			// a script still changes one it removed, which no copy holds any more
			return;
		}
		addRemoved(destructable);
	}

	/** The destructable has left the list. */
	void addRemoved(final CDestructable destructable) {
		this.last[(int) (this.count % KEPT)] = destructable;
		this.count++;
	}

	/** All of them may have changed (a loaded game): every copy made so far is out of date. */
	void restart() {
		this.restarts++;
	}

	public int restarts() {
		return this.restarts;
	}

	/** How many changes there have been; {@link #get} still knows the last of them. */
	public long count() {
		return this.count;
	}

	/** Whether every change from the number on is still known. */
	public boolean isKnownSince(final long number) {
		return (this.count - number) <= KEPT;
	}

	public CDestructable get(final long number) {
		return this.last[(int) (number % KEPT)];
	}
}
