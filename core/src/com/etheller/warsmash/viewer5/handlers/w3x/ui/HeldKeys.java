package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.LinkedHashMap;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;

/**
 * The keys of a keyboard that are down, each with the text box that had the keys when it was pressed: the box its
 * letter is for, and no other, whatever has opened or closed since.
 */
final class HeldKeys {
	private static final class Key {
		private FocusableFrame box;
		/** The key was taken before the interface got it, and its letter with it. */
		private boolean taken;
		private boolean told;
		private boolean typed;
	}

	private final Map<Integer, Key> down = new LinkedHashMap<>();
	/**
	 * The key whose letter comes next, null for one that no key event announced (an on-screen keyboard, a key libGDX
	 * has no code for). A desktop types with the press and again while the key repeats, Android once after the release.
	 */
	private Key typing;
	private boolean released;

	/** @param box the text box that has the keys, or null when they are the game's */
	void press(final int keycode, final FocusableFrame box) {
		final Key key = put(keycode, box);
		// a release that never came must not hide that the map still holds the key down
		key.told |= box == null;
	}

	/** A press that something before the interface has answered. */
	void take(final int keycode) {
		put(keycode, null).taken = true;
	}

	private Key put(final int keycode, final FocusableFrame box) {
		final Key key = new Key();
		final Key before = this.down.put(keycode, key);
		key.told = (before != null) && before.told;
		key.box = box;
		this.typing = key;
		this.released = false;
		return key;
	}

	/** @return whether the press was the game's, so that the map hears of the release too */
	boolean release(final int keycode) {
		final Key key = this.down.remove(keycode);
		this.typing = (key == null) || key.typed ? null : key;
		this.released = true;
		return (key != null) && key.told;
	}

	void expectNoLetter() {
		this.typing = null;
	}

	/** Whether the letter that comes now is for the box. */
	boolean types(final FocusableFrame box) {
		final Key key = this.typing;
		if (key == null) {
			return true;
		}
		key.typed = true;
		if (this.released) {
			this.typing = null;
		}
		return !key.taken && (key.box == box);
	}

	int[] keycodes() {
		final int[] keycodes = new int[this.down.size()];
		int count = 0;
		for (final int keycode : this.down.keySet()) {
			keycodes[count++] = keycode;
		}
		return keycodes;
	}
}
