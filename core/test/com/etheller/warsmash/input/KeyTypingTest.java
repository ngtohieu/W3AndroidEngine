package com.etheller.warsmash.input;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.text.Normalizer;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputProcessor;

class KeyTypingTest {
	private final KeyTyping typing = new KeyTyping(KeyTypingTest::accented);

	private static int accented(final int accent, final int letter) {
		if (letter == ' ') {
			return accent;
		}
		final String composed = Normalizer.normalize("" + (char) letter + (accent == '^' ? '\u0302' : '\u0301'),
				Normalizer.Form.NFC);
		return composed.length() == 1 ? composed.charAt(0) : 0;
	}

	private String key(final int character) {
		return this.typing.press(character, false, false);
	}

	private String accentKey(final int character) {
		return this.typing.press(character, true, false);
	}

	@Test
	void aHeldLetterRepeatsButNotEnter() {
		assertEquals("a", key('a'));
		assertEquals("a", this.typing.press('a', false, true));
		assertEquals("\n", key('\n'));
		assertEquals("", this.typing.press('\n', false, true));
		assertEquals("", this.typing.press('\t', false, true));
		assertEquals("\b", this.typing.press('\b', false, true));
		assertEquals("", key(0));
	}

	@Test
	void anAccentGoesOnTheLetterAfterIt() {
		assertEquals("", accentKey('^'));
		// Shift for the capital
		assertEquals("", key(0));
		assertEquals("\u00ca", key('E'));
		assertEquals("e", key('e'));
	}

	@Test
	void anAccentWithoutItsLetterIsTypedAsItIs() {
		accentKey('^');
		assertEquals("^", key(' '));
		accentKey('^');
		assertEquals("^x", key('x'));
		accentKey('^');
		assertEquals("^^", accentKey('^'));
		assertEquals("e", key('e'));
		accentKey('^');
		assertEquals("\b", key('\b'));
		assertEquals("e", key('e'));
	}

	/** The events libGDX makes of a and b pressed one shortly after the other, with the letters of the presses. */
	@Test
	void aLetterIsTypedOnceAndInTheOrderOfThePresses() {
		final StringBuilder typed = new StringBuilder();
		final InputProcessor keys = new ReleaseTypesNothing(new InputAdapter() {
			@Override
			public boolean keyTyped(final char character) {
				typed.append(character == 0 ? '.' : character);
				return true;
			}
		});
		keys.keyDown(Input.Keys.A);
		keys.keyTyped('a');
		keys.keyDown(Input.Keys.B);
		keys.keyTyped('b');
		keys.keyUp(Input.Keys.B);
		keys.keyTyped('b');
		keys.keyUp(Input.Keys.A);
		keys.keyTyped('a');
		// text of an on-screen keyboard has no key
		keys.keyTyped('c');
		assertEquals("ab..c", typed.toString());
	}
}
