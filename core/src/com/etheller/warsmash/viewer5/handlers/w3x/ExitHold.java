package com.etheller.warsmash.viewer5.handlers.w3x;

/**
 * What leaves a map while a full screen cinematic plays. The last campaign mission asks for the cinematic and for the
 * victory in one go, and the victory must not take the cinematic away.
 */
final class ExitHold {
	private Runnable held;

	void leave(final boolean cinematicPlaying, final Runnable leave) {
		if (cinematicPlaying) {
			this.held = leave;
		}
		else {
			leave.run();
		}
	}

	/** The cinematic is over. */
	void release() {
		final Runnable leave = this.held;
		this.held = null;
		if (leave != null) {
			leave.run();
		}
	}

	/** The map is taken down by other means. */
	void drop() {
		this.held = null;
	}
}
