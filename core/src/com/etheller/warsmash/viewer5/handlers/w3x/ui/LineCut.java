package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.Predicate;

import com.etheller.warsmash.parsers.fdf.frames.ColorCodedText;

/** Cuts a text of a map to one line of a board. */
final class LineCut {
	private LineCut() {
	}

	/** The text cut where it fits: at a word when one fits, else after a letter; empty when no letter fits. */
	static String cut(final String text, final Predicate<String> fits) {
		if (fits.test(text)) {
			return text;
		}
		int fit = 0;
		int next = 0;
		while (next < text.length()) {
			final int code = ColorCodedText.codeLength(text, next);
			if (code > 0) {
				// Half a code is no code and would be measured, and drawn, as letters.
				next += code;
				continue;
			}
			next += letterLength(text, next);
			if (!fits.test(text.substring(0, next))) {
				break;
			}
			fit = next;
		}
		if ((fit > 0) && (fit < text.length()) && (text.charAt(fit) != ' ')) {
			final int space = text.lastIndexOf(' ', fit);
			if (space > 0) {
				return text.substring(0, space);
			}
		}
		return text.substring(0, fit).trim();
	}

	/** How much of the text the letter there takes: "||" is one bar. */
	private static int letterLength(final String text, final int start) {
		return text.startsWith("||", start) ? 2 : Character.charCount(text.codePointAt(start));
	}

	/** The text up to the end of its first letter, with the color it has. */
	static String firstLetter(final String text) {
		int next = 0;
		while (next < text.length()) {
			final int code = ColorCodedText.codeLength(text, next);
			if (code == 0) {
				return text.substring(0, next + letterLength(text, next));
			}
			next += code;
		}
		return "";
	}
}
