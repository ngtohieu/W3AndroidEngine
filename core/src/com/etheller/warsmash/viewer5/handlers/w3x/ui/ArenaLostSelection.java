package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * When the Hero Arena scheme, whose console shows the selected unit alone, takes the player's hero by itself: nothing
 * has been selected for a moment. One loss of the selection gives one hero. A script that at once takes away the hero
 * taken this way wants nothing selected, so that hero is left alone until something was selected again; another hero
 * is still taken.
 */
final class ArenaLostSelection<T> {
	/** A script that changes the selection in two steps, or puts a new unit in the place of the old, goes first. */
	static final float WAIT_SECONDS = 0.25f;
	/** A script that clears the selection within this time after the hero was taken does it on purpose. */
	static final float ON_PURPOSE_SECONDS = 3f;

	private float lostFor;
	private T taken;
	private float takenFor;
	private T left;

	void reset() {
		this.lostFor = 0;
		this.taken = null;
		this.left = null;
	}

	/** Every frame in which the unit is selected. */
	void selected(final T unit, final float seconds) {
		this.lostFor = 0;
		this.left = null;
		if (unit != this.taken) {
			this.taken = null;
		}
		this.takenFor += seconds;
	}

	/** The hero is not taken before something else was selected. */
	void leave(final T hero) {
		this.left = hero;
	}

	/**
	 * Every frame in which nothing is selected.
	 *
	 * @param byScript whether it was a script that cleared the selection
	 * @param allowed whether the player has the interface and may select
	 * @param hero the hero there is to take, null for none
	 * @return whether the hero is to be selected now
	 */
	boolean lost(final boolean byScript, final boolean allowed, final T hero, final float seconds) {
		if (this.taken != null) {
			if (byScript && (this.takenFor < ON_PURPOSE_SECONDS)) {
				this.left = this.taken;
			}
			this.taken = null;
		}
		if (!allowed) {
			this.lostFor = 0;
			return false;
		}
		this.lostFor += seconds;
		if ((this.lostFor < WAIT_SECONDS) || (hero == null) || (hero == this.left)) {
			return false;
		}
		this.lostFor = 0;
		this.taken = hero;
		this.takenFor = 0;
		return true;
	}
}
