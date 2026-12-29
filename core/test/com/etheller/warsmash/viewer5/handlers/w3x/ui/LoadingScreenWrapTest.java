package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;

/** The lines of the loading screen's texts, in a font whose letters are all ten wide. */
class LoadingScreenWrapTest {
	private static final class LetterFont extends BitmapFont.BitmapFontData {
		@Override
		public BitmapFont.Glyph getGlyph(final char ch) {
			final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
			glyph.id = ch;
			glyph.xadvance = 10;
			return glyph;
		}
	}

	private static List<?> lines(final String text, final int letters) throws ReflectiveOperationException {
		final Method wrap = ReforgedLoadingScreen.class.getDeclaredMethod("wrap", BitmapFont.class, String.class,
				float.class, float.class);
		wrap.setAccessible(true);
		return (List<?>) wrap.invoke(null, new BitmapFont(new LetterFont(), Array.with(new TextureRegion()), true),
				text, 0f, letters * 10f);
	}

	@Test
	void aWordWiderThanTheLineIsCut() throws ReflectiveOperationException {
		assertEquals(Arrays.asList("abcde", "fghij", "kl"), lines("abcdefghijkl", 5));
		assertEquals(Arrays.asList("xx", "abcde", "fg xx"), lines("xx abcdefg xx", 5));
	}

	@Test
	void otherTextBreaksWhereItDid() throws ReflectiveOperationException {
		assertEquals(Arrays.asList("ab cd", "efghi", "", "j"), lines("ab cd efghi\n\nj", 5));
		assertEquals(Arrays.asList("\u4F60\u597D", "\u4E16"), lines("\u4F60\u597D\u4E16", 2));
	}

	@Test
	void aLineBreakOfAMapsTextTakesNoRoom() throws ReflectiveOperationException {
		assertEquals(Arrays.asList("ab cd", "", "efgh"), lines("ab cd\r\n\r\nefgh", 5));
	}

	@Test
	void aClosingMarkIsNotLeftAloneByACut() throws ReflectiveOperationException {
		assertEquals(Arrays.asList("abcd", "e. xx"), lines("abcde. xx", 5));
		assertEquals(Arrays.asList("ab cde", "f"), lines("ab cde f", 6));
	}
}
