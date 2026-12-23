package com.etheller.warsmash.util;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;

/**
 * Where a line of text may break. Latin text breaks at spaces only. Chinese and Japanese text has no spaces, so a
 * line may also break between any two characters when one of them is an ideograph, a kana or another full width
 * character, except where the break would leave a closing mark ("\uFF0C\u3002\uFF1B\uFF1A\uFF01\uFF1F\uFF09\u300D" and the like) at the start of the
 * next line or an opening mark ("\uFF08\u300C\u300A" and the like) at the end of this one. Color codes take no room and never
 * decide a break.
 */
public final class LineBreaks {
	private static final String NO_LINE_START = ",.;:!?)]}%\u00A2\u2019\u201D\u2026\u2025\u2030\u2103\u00B0"
			+ "\u3001\u3002\u3003\u3005\u3009\u300B\u300D\u300F\u3011\u3015\u3017\u3019\u301B\u301C\u301E\u301F"
			+ "\u3041\u3043\u3045\u3047\u3049\u3063\u3083\u3085\u3087\u308E\u3095\u3096\u309B\u309C\u309D\u309E"
			+ "\u30A0\u30A1\u30A3\u30A5\u30A7\u30A9\u30C3\u30E3\u30E5\u30E7\u30EE\u30F5\u30F6\u30FB\u30FC\u30FD\u30FE"
			+ "\u31F0\u31F1\u31F2\u31F3\u31F4\u31F5\u31F6\u31F7\u31F8\u31F9\u31FA\u31FB\u31FC\u31FD\u31FE\u31FF"
			+ "\uFE50\uFE51\uFE52\uFE54\uFE55\uFE56\uFE57\uFE5A\uFE5C\uFE5E"
			+ "\uFF01\uFF05\uFF09\uFF0C\uFF0E\uFF1A\uFF1B\uFF1F\uFF3D\uFF5D\uFF5E\uFF60\uFF61\uFF63\uFF64\uFF70\uFF9E\uFF9F";
	private static final String NO_LINE_END = "([{\u00A3\u00A5\u2018\u201C\u3008\u300A\u300C\u300E\u3010\u3014\u3016\u3018"
			+ "\u301A\u301D\uFE59\uFE5B\uFE5D\uFF04\uFF08\uFF3B\uFF5B\uFF5F\uFF62\uFFE1\uFFE5";

	/** The part of a line's width that is only the rounding of adding up its glyphs in another order. */
	private static final float ROUNDING = 1e-5f;

	private LineBreaks() {
	}

	/**
	 * Whether text of this width is too wide for the line. Text exactly as wide as the line fits, also where the two
	 * widths were added up from the glyphs in a different order.
	 */
	public static boolean overflows(final float textWidth, final float lineWidth) {
		return textWidth > (lineWidth + (lineWidth * ROUNDING));
	}

	/** The length of the color code that starts here, "|cAARRGGBB" or "|r", or 0. */
	public static int colorCodeLength(final CharSequence text, final int start) {
		if ((text.charAt(start) != '|') || ((start + 1) >= text.length())) {
			return 0;
		}
		final char code = text.charAt(start + 1);
		if ((code == 'r') || (code == 'R')) {
			return 2;
		}
		if (((code != 'c') && (code != 'C')) || ((start + 10) > text.length())) {
			return 0;
		}
		for (int i = start + 2; i < (start + 10); i++) {
			if ("0123456789abcdefABCDEF".indexOf(text.charAt(i)) < 0) {
				return 0;
			}
		}
		return 10;
	}

	/**
	 * Whether a character is full width text that may break from the characters around it: CJK radicals, symbols and
	 * punctuation, kana, bopomofo, ideographs, compatibility and full width forms. Hangul is not: Korean has spaces
	 * and keeps its words together.
	 */
	public static boolean isBreakable(final char c) {
		if (c < 0x2E80) {
			return false;
		}
		return ((c >= 0x2E80) && (c <= 0x303F)) || ((c >= 0x3040) && (c <= 0x30FF)) || ((c >= 0x3100) && (c <= 0x312F))
				|| ((c >= 0x3190) && (c <= 0x31FF)) || ((c >= 0x3200) && (c <= 0x4DBF))
				|| ((c >= 0x4E00) && (c <= 0x9FFF)) || ((c >= 0xA000) && (c <= 0xA4CF))
				|| ((c >= 0xF900) && (c <= 0xFAFF)) || ((c >= 0xFE30) && (c <= 0xFE4F))
				|| ((c >= 0xFF00) && (c <= 0xFFEF));
	}

	/** A mark that must not start a line. */
	public static boolean noLineStart(final char c) {
		return NO_LINE_START.indexOf(c) >= 0;
	}

	/** A mark that must not end a line. */
	public static boolean noLineEnd(final char c) {
		return NO_LINE_END.indexOf(c) >= 0;
	}

	/**
	 * Whether a line may break between two neighbouring characters of a word, which hold no space. False for all
	 * Latin text.
	 */
	public static boolean canBreakBetween(final char previous, final char next) {
		if (!isBreakable(previous) && !isBreakable(next)) {
			return false;
		}
		if ((previous <= ' ') || (next <= ' ')) {
			return false;
		}
		if (Character.isSurrogate(previous) || Character.isSurrogate(next)) {
			return false;
		}
		return !noLineStart(next) && !noLineEnd(previous);
	}

	/** Where the character that starts here ends: a surrogate pair is one character. */
	static int characterEnd(final CharSequence text, final int start) {
		return start + Character.charCount(Character.codePointAt(text, start));
	}

	/** Whether the text holds a character a line may break next to without a space. */
	public static boolean hasBreakable(final CharSequence text) {
		for (int i = 0; i < text.length(); i++) {
			if (isBreakable(text.charAt(i))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Cuts a word into the pieces a line may break between, keeping its color codes: "|cAARRGGBB" goes with the
	 * character after it and "|r" with the one before; "||" is one character. A word a line cannot break stays whole.
	 */
	public static List<String> pieces(final String word) {
		final List<String> pieces = new ArrayList<>();
		int start = 0;
		int end = 0;
		char previous = 0;
		final int length = word.length();
		for (int i = 0; i < length; i++) {
			final char c = word.charAt(i);
			final int codeLength = colorCodeLength(word, i);
			if (codeLength > 0) {
				if ((codeLength == 2) && (end == i)) {
					end = i + codeLength;
				}
				i += codeLength - 1;
				continue;
			}
			int characterEnd = i + 1;
			if ((c == '|') && (characterEnd < length) && (word.charAt(characterEnd) == '|')) {
				characterEnd++;
			}
			if ((previous != 0) && canBreakBetween(previous, c)) {
				pieces.add(word.substring(start, end));
				start = end;
			}
			previous = c;
			end = characterEnd;
			i = characterEnd - 1;
		}
		pieces.add(word.substring(start));
		return pieces;
	}

	/** The width of a line of plain text. */
	public interface Measure {
		float width(String text);
	}

	/**
	 * Breaks plain text into lines no wider than the width: at line breaks, at spaces and where {@link
	 * #canBreakBetween} allows. A piece wider than a line alone is cut where it overflows. Spaces at the end of a
	 * line take no room.
	 */
	public static List<String> wrap(final String text, final float width, final Measure measure) {
		final List<String> lines = new ArrayList<>();
		for (final String paragraph : text.split("\r\n|\r|\n", -1)) {
			wrapParagraph(paragraph, width, measure, lines);
		}
		return lines;
	}

	private static void wrapParagraph(final String paragraph, final float width, final Measure measure,
			final List<String> lines) {
		final StringBuilder line = new StringBuilder();
		final int length = paragraph.length();
		int start = 0;
		for (int i = 1; i <= length; i++) {
			final boolean pieceEnd = (i == length) || (paragraph.charAt(i - 1) == ' ' && paragraph.charAt(i) != ' ')
					|| canBreakBetween(paragraph.charAt(i - 1), paragraph.charAt(i));
			if (!pieceEnd) {
				continue;
			}
			final String piece = paragraph.substring(start, i);
			start = i;
			if ((line.length() > 0) && overflows(measure.width(trimEnd(line + piece)), width)) {
				lines.add(trimEnd(line.toString()));
				line.setLength(0);
			}
			line.append(piece);
			String shown = trimEnd(line.toString());
			while ((shown.length() > 1) && overflows(measure.width(shown), width)) {
				final int cut = cutPlace(shown, width, measure);
				if (cut == shown.length()) {
					break;
				}
				lines.add(shown.substring(0, cut));
				line.delete(0, cut);
				shown = shown.substring(cut);
			}
		}
		lines.add(trimEnd(line.toString()));
	}

	/** Where to cut a word that is wider than a line alone: after the last character that fits, at least after one. */
	public static int cutPlace(final String word, final float width, final Measure measure) {
		int end = characterEnd(word, 0);
		while (end < word.length()) {
			final int next = characterEnd(word, end);
			if (overflows(measure.width(word.substring(0, next)), width)) {
				return keepMarksCompany(word, end, width, measure);
			}
			end = next;
		}
		return end;
	}

	/**
	 * A cut that leaves nothing but closing marks of the word moves back, so that the character before them goes to the
	 * next line with them, unless no character would stay or they do not fit there together.
	 */
	public static int keepMarksCompany(final String word, final int cut, final float width, final Measure measure) {
		for (int i = cut; i < word.length(); i++) {
			if (!noLineStart(word.charAt(i))) {
				return cut;
			}
		}
		int place = cut;
		do {
			place -= Character.charCount(Character.codePointBefore(word, place));
		}
		while ((place > 0) && noLineStart(word.charAt(place)));
		return (place == 0) || overflows(measure.width(word.substring(place)), width) ? cut : place;
	}

	private static String trimEnd(final String text) {
		int end = text.length();
		while ((end > 0) && (text.charAt(end - 1) == ' ')) {
			end--;
		}
		return text.substring(0, end);
	}

	/**
	 * Lays plain text out in a font within a width, wrapped as {@link GlyphLayout} wraps it when the text has only
	 * Latin characters, and as {@link #wrap} when it has full width ones.
	 */
	public static void setWrapped(final GlyphLayout layout, final BitmapFont font, final String text, final Color color,
			final float width, final int align) {
		if (!hasBreakable(text)) {
			layout.setText(font, text, color, width, align, true);
			return;
		}
		final StringBuilder wrapped = new StringBuilder();
		for (final String line : wrap(text, width, shown -> {
			layout.setText(font, shown);
			return layout.width;
		})) {
			if (wrapped.length() > 0) {
				wrapped.append('\n');
			}
			wrapped.append(line);
		}
		layout.setText(font, wrapped, 0, wrapped.length(), color, width, align, false, null);
	}
}
