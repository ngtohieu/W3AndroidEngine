package com.etheller.warsmash.util;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;

/**
 * Makes lines of runs of one color out of text that comes character by character. A line breaks at spaces and where
 * {@link LineBreaks#canBreakBetween} allows; a change of color is no such place, so a word of several colors goes to
 * the next line as a whole. Only a word wider than a whole line is cut, see {@link LineBreaks#cutPlace}.
 */
public final class TextLines {
	/** Knows the widths of text, passes along the line being made and takes its runs. */
	public interface Pen extends LineBreaks.Measure {
		/** The x at which text that starts with this character lands after the text the pen has passed. */
		float nextX(char c);

		void pass(String text);

		/** Text of one color on this line; an empty one for a line with nothing on it. */
		void addRun(String text, Color color, float x);

		void newLine();
	}

	private final float wrapWidth;
	private final Pen pen;
	private final StringBuilder word = new StringBuilder();
	private Color wordColor;
	/** The color of each character of a word of several colors; empty while the word has only one, as nearly all do. */
	private final List<Color> wordColors = new ArrayList<>();
	/** The run being made: what it has of its text, none if that is empty. */
	private final StringBuilder run = new StringBuilder();
	private Color runColor;
	private float runX;
	private boolean lineEmpty = true;
	private Color color;

	/** Lines no wider than wrapWidth, or as wide as they come when it is 0. */
	public TextLines(final float wrapWidth, final Pen pen, final Color color) {
		this.wrapWidth = wrapWidth;
		this.pen = pen;
		this.color = color;
	}

	public void setColor(final Color color) {
		this.color = color;
	}

	public void appendChar(final char c) {
		if ((this.word.length() > 0) && LineBreaks.canBreakBetween(this.word.charAt(this.word.length() - 1), c)) {
			endWord();
		}
		if (this.word.length() == 0) {
			this.wordColor = this.color;
		}
		this.word.append(c);
		if ((this.color != this.wordColor) || !this.wordColors.isEmpty()) {
			while (this.wordColors.size() < (this.word.length() - 1)) {
				this.wordColors.add(this.wordColor);
			}
			this.wordColors.add(this.color);
		}
		if (c == ' ') {
			endWord();
		}
	}

	public void breakLine() {
		finish();
		newLine();
	}

	/** Ends the last line. */
	public void finish() {
		endWord();
		endRun();
		if (this.lineEmpty) {
			this.pen.addRun("", this.color, 0);
		}
	}

	private void endWord() {
		if (this.word.length() == 0) {
			return;
		}
		if (this.wrapWidth > 0) {
			final float width = this.pen.width(shownWord());
			if (!this.lineEmpty && LineBreaks.overflows(this.pen.nextX(this.word.charAt(0)) + width, this.wrapWidth)) {
				newLine();
			}
			if (LineBreaks.overflows(width, this.wrapWidth)) {
				cutWord();
			}
		}
		placeWord(this.word.length());
	}

	/** Fills lines with a word that is wider than one, until what is left of it fits. */
	private void cutWord() {
		String shown = shownWord();
		do {
			final int end = LineBreaks.cutPlace(shown, this.wrapWidth, this.pen);
			if (end == shown.length()) {
				return;
			}
			placeWord(end);
			newLine();
			shown = shown.substring(end);
		}
		while (LineBreaks.overflows(this.pen.width(shown), this.wrapWidth));
	}

	/** The word without the space it ends with, which takes no room at the end of a line. */
	private String shownWord() {
		final int length = this.word.length();
		return this.word.substring(0, (length > 1) && (this.word.charAt(length - 1) == ' ') ? length - 1 : length);
	}

	/** Puts the word up to this character on the line. */
	private void placeWord(final int end) {
		if (this.wordColors.isEmpty()) {
			placePart(this.word.substring(0, end), this.wordColor);
		}
		else {
			int start = 0;
			for (int i = 1; i <= end; i++) {
				if ((i == end) || (this.wordColors.get(i) != this.wordColors.get(start))) {
					placePart(this.word.substring(start, i), this.wordColors.get(start));
					start = i;
				}
			}
			this.wordColors.subList(0, end).clear();
		}
		this.word.delete(0, end);
	}

	private void placePart(final String part, final Color partColor) {
		if ((this.run.length() > 0) && (partColor != this.runColor)) {
			endRun();
		}
		if (this.run.length() == 0) {
			this.runX = this.pen.nextX(part.charAt(0));
			this.runColor = partColor;
		}
		this.pen.pass(part);
		this.run.append(part);
		this.lineEmpty = false;
	}

	private void endRun() {
		if (this.run.length() > 0) {
			this.pen.addRun(this.run.toString(), this.runColor, this.runX);
			this.run.setLength(0);
		}
	}

	private void newLine() {
		endRun();
		this.pen.newLine();
		this.lineEmpty = true;
	}
}
