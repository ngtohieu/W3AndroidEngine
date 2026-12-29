package com.etheller.warsmash.desktop;

/**
 * Keeps the system pointer inside the game window while the game has it. LWJGL's grabbed mode instead moves the
 * pointer back to the middle each frame and adds up the differences, which left the game with no usable cursor on a
 * desktop where the launcher, reading the pointer's own position, worked.
 */
public final class HeldPointer {
	/** Rectangles are left, top, right, bottom on the screen. */
	public interface Window {
		boolean isActive();

		int[] client();

		int[] workArea();

		/** @param rect where the pointer may go, or null for anywhere */
		void confine(int[] rect);

		void hideArrow(boolean hidden);

		int pointerX();

		int pointerY();

		/** Stands the game's cursor at a place of the window other than the pointer's. */
		void standAt(int x, int y);

		void followPointer();
	}

	private final Window window;
	private final int[] reach = new int[4];
	private boolean held;
	private boolean confined;
	private boolean standing;

	public HeldPointer(final Window window) {
		this.window = window;
	}

	public boolean isHeld() {
		return this.held;
	}

	public void hold(final boolean hold) {
		if (hold == this.held) {
			return;
		}
		this.held = hold;
		this.window.hideArrow(hold);
		update();
	}

	/** Each turn of the main loop: LWJGL frees the pointer of a window it has not grabbed whenever focus changes. */
	public void update() {
		if (!this.held || !this.window.isActive()) {
			if (this.confined) {
				this.confined = false;
				this.window.confine(null);
			}
			follow();
			return;
		}
		final int[] client = this.window.client();
		final int[] area = this.window.workArea();
		// Never over the taskbar, which would swallow the pointer.
		final int left = Math.max(client[0], area[0]);
		final int top = Math.max(client[1], area[1]);
		final int right = Math.min(client[2], area[2]);
		final int bottom = Math.min(client[3], area[3]);
		this.confined = true;
		if ((right <= left) || (bottom <= top)) {
			this.window.confine(client);
			follow();
			return;
		}
		this.reach[0] = left;
		this.reach[1] = top;
		this.reach[2] = right;
		this.reach[3] = bottom;
		this.window.confine(this.reach);
		// Where part of the window cannot be reached, the last place before it counts as the window's own edge,
		// so the view still scrolls there.
		final int x = this.window.pointerX();
		final int y = this.window.pointerY();
		final int atX = edge(x, left - client[0], right - client[0], client[2] - client[0]);
		final int atY = edge(y, top - client[1], bottom - client[1], client[3] - client[1]);
		if ((atX != x) || (atY != y)) {
			this.standing = true;
			this.window.standAt(atX, atY);
		}
		else {
			follow();
		}
	}

	private void follow() {
		if (this.standing) {
			this.standing = false;
			this.window.followPointer();
		}
	}

	private static int edge(final int at, final int low, final int high, final int size) {
		if ((high < size) && (at >= (high - 1))) {
			return size - 1;
		}
		if ((low > 0) && (at <= low)) {
			return 0;
		}
		return at;
	}
}
