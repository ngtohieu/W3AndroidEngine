package com.etheller.warsmash.input.touch;

/**
 * What the buttons and lists of the launcher get to see of several fingers: the first one alone. A second finger, or the
 * hand resting on the screen, presses nothing, and the first finger's lift is no press either once another one has
 * joined it; a list it holds goes on scrolling.
 */
public final class FirstFinger {
	/** What becomes of an event of a gesture. */
	public enum Pass {
		/** It goes on as it is. */
		WHOLE,
		/** Only the first finger's part goes on. */
		FIRST,
		/** The gesture ends without a press. */
		CANCEL,
		/** It goes no further. */
		NOTHING
	}

	private int first = -1;
	private boolean joined;

	public int first() {
		return this.first;
	}

	/**
	 * @param action what the event tells of the finger {@code pointer}; for {@link PointerEvent.Action#MOVE}, which is of
	 *            all fingers, that one does not matter
	 * @param firstDown whether the event is the first of a gesture: no other finger is on the screen
	 */
	public Pass take(final PointerEvent.Action action, final int pointer, final boolean firstDown) {
		switch (action) {
		case DOWN:
			if (firstDown) {
				this.first = pointer;
				this.joined = false;
				return Pass.WHOLE;
			}
			this.joined = true;
			return Pass.NOTHING;
		case MOVE:
			return this.first == -1 ? Pass.NOTHING : this.joined ? Pass.FIRST : Pass.WHOLE;
		case UP:
			if (!this.joined) {
				this.first = -1;
				return Pass.WHOLE;
			}
			if (pointer != this.first) {
				return Pass.NOTHING;
			}
			this.first = -1;
			return Pass.CANCEL;
		case CANCEL:
			this.joined = true;
			if ((this.first == -1) || (pointer != this.first)) {
				return Pass.NOTHING;
			}
			this.first = -1;
			return Pass.CANCEL;
		default:
			return Pass.WHOLE;
		}
	}
}
