package com.etheller.warsmash.input;

import java.util.HashSet;
import java.util.Set;

/**
 * Which keys of a real keyboard the platform's input method gets to see: those pressed while a text box has them. One
 * for Korean, Japanese or Chinese keeps the letters to build syllables of them, and the game's hotkeys with them.
 */
public final class KeyRoute {
	private final Set<Integer> withInputMethod = new HashSet<>();

	/**
	 * @param press  whether the key goes down or repeats, else it is let go
	 * @param repeat whether it was down before
	 * @param typing whether a text box has the keys
	 * @return whether the game gets the key at once; a key goes where its first press went until it is let go
	 */
	public boolean isForGame(final int key, final boolean press, final boolean repeat, final boolean typing) {
		if (!press) {
			return !this.withInputMethod.remove(key);
		}
		if (!repeat) {
			if (typing) {
				this.withInputMethod.add(key);
			}
			else {
				this.withInputMethod.remove(key);
			}
		}
		return !this.withInputMethod.contains(key);
	}
}
