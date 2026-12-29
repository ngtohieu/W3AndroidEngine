package com.etheller.warsmash.desktop.launcher;

import java.util.function.Consumer;

/**
 * One asking at a time on one thread: while it is open, another one brings it forward instead of opening a second.
 */
final class OneAtATime {
	private boolean open;
	private Runnable forward;

	/**
	 * @param asking opens and returns only when closed; it says first how to bring what it opened forward
	 */
	void ask(final Consumer<Consumer<Runnable>> asking) {
		if (this.open) {
			if (this.forward != null) {
				this.forward.run();
			}
			return;
		}
		this.open = true;
		try {
			asking.accept(how -> this.forward = how);
		}
		finally {
			this.open = false;
			this.forward = null;
		}
	}
}
