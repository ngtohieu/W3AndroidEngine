package com.etheller.warsmash.input;

import java.util.function.IntBinaryOperator;

/**
 * What the keys of a keyboard type where the platform only names the character of each key, as Android does: on the
 * press and again while the key repeats, as on a PC, and an accent key together with the letter after it.
 */
public final class KeyTyping {
	private final IntBinaryOperator accented;
	/** The accent key pressed before, 0 for none. */
	private int accent;

	/** @param accented the letter (second) under the accent (first), 0 when there is none */
	public KeyTyping(final IntBinaryOperator accented) {
		this.accented = accented;
	}

	/**
	 * @param character what the key types, 0 for a key that types nothing (Shift, an arrow)
	 * @param accentKey whether it is an accent that waits for its letter
	 * @param repeat    whether the key is still down from before
	 * @return the text of the press, empty for none
	 */
	public String press(final int character, final boolean accentKey, final boolean repeat) {
		if (character == 0) {
			return "";
		}
		if (character < ' ') {
			// A held Enter must not send the line it has just opened; a held Backspace goes on deleting.
			this.accent = 0;
			return repeat && (character != '\b') ? "" : text(character);
		}
		final int before = this.accent;
		if (accentKey) {
			if (repeat) {
				return "";
			}
			this.accent = before == 0 ? character : 0;
			return before == 0 ? "" : text(before) + text(character);
		}
		this.accent = 0;
		if (before == 0) {
			return text(character);
		}
		final int letter = this.accented.applyAsInt(before, character);
		return letter != 0 ? text(letter) : text(before) + text(character);
	}

	private static String text(final int character) {
		return new String(Character.toChars(character));
	}
}
