package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * Which unit the console shows. The portrait, the texts, the items and the command card of a newly selected unit are
 * not ready in the same frame, so each names the unit it was made for, and the old unit's whole set stays until all
 * of them name the new one, or until the wait took too long. Units are named by their handles, 0 for none.
 */
final class PanelSetGate {
	/** The longest the old set stays, in seconds; the new one is then shown as far as it is. */
	static final float HOLD_LIMIT = 0.1f;

	private int shown;
	/** How long the set shown was not the selected unit's; choosing yet another unit does not start it again. */
	private float waited;

	/** Every frame in which nothing is held back: the next change has the whole limit again. */
	void rest() {
		this.waited = 0;
	}

	/** The unit whose set is drawn. */
	int shown() {
		return this.shown;
	}

	/** Whether the set shown is the selected unit's, so nothing is held back. */
	boolean isShown(final int selected) {
		return this.shown == selected;
	}

	/**
	 * Every frame.
	 *
	 * @param portrait the unit whose portrait can be drawn
	 * @param details  the unit the name, the values and the items at hand are of
	 * @param card     the unit the command card at hand is of
	 * @return the unit whose set is drawn in this frame
	 */
	int update(final int selected, final int portrait, final int details, final int card, final float deltaTime) {
		if (this.shown != selected) {
			this.waited += deltaTime;
			final boolean complete = (portrait == selected) && (details == selected) && (card == selected);
			if (!complete && (selected != 0) && (this.waited <= HOLD_LIMIT)) {
				return this.shown;
			}
			this.shown = selected;
		}
		this.waited = 0;
		return this.shown;
	}
}
