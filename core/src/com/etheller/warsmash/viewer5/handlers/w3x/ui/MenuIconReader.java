package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter.MenuIcon;

/**
 * Gets the icons of the menus the selected unit can open before one is opened, which would read them all in the frame
 * of the tap. A frame reads one file or uploads one picture; decoding it, which takes most of the time, is done on
 * another thread meanwhile. Render thread only.
 */
final class MenuIconReader {
	/** Files that wait for their decoding at most. */
	private static final int WAITING = 4;

	interface Textures {
		/** @return false when there is nothing to wait for: the icon is known, or is of a kind that is not read ahead */
		boolean readAhead(MenuIcon icon);

		boolean isDecoded(MenuIcon icon);

		void load(MenuIcon icon);
	}

	private final Supplier<MenuIcon> icons;
	private final Textures textures;
	private final Deque<MenuIcon> waiting = new ArrayDeque<>(WAITING);

	MenuIconReader(final Supplier<MenuIcon> icons, final Textures textures) {
		this.icons = icons;
		this.textures = textures;
	}

	void update() {
		final MenuIcon first = this.waiting.peek();
		if ((first != null) && this.textures.isDecoded(first)) {
			this.textures.load(this.waiting.poll());
			return;
		}
		final MenuIcon next = this.waiting.size() < WAITING ? this.icons.get() : null;
		if (next == null) {
			return;
		}
		if (this.textures.readAhead(next)) {
			this.waiting.add(next);
		}
		else {
			this.textures.load(next);
		}
	}
}
