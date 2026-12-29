package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.List;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.ColorCodedText;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.util.LineBreaks;

/**
 * Sets a text in the place a window has for it, as the launcher does with its own labels: as the frame says when it
 * fits, on more lines where the place is high enough, else smaller, and only then cut. The place was made for the
 * English words of the game; the words of another language, of a map or of a player can be longer.
 */
public final class FrameTextFit {
	/** The sizes tried, as parts of the frame's own; few, since each is a font of its own. */
	private static final float[] SHARES = { 1.0f, 0.9f, 0.8f, 0.7f, 0.6f };
	private static final String ELLIPSIS = "...";

	private FrameTextFit() {
	}

	/** One line in a width; no width yet (a frame file without one) leaves the text as it is. */
	static void line(final GameUI ui, final StringFrame frame, final String text, final float width) {
		lines(ui, frame, text, width, 0);
	}

	/** As many lines as the height has room for, at least one. */
	public static void lines(final GameUI ui, final StringFrame frame, final String text, final float width,
			final float height) {
		ui.setText(frame, shown(ui, frame, text, width, height));
	}

	/** Fits what the frame shows of the text it has; the text itself, which a script can read, stays whole. */
	public static void show(final GameUI ui, final StringFrame frame, final float width, final float height) {
		frame.setDisplayText(shown(ui, frame, frame.getText().replace("\t", "    "), width, height));
	}

	/** Gives the frame the font for the text, and returns what of the text is shown in it. */
	private static String shown(final GameUI ui, final StringFrame frame, final String text, final float width,
			final float height) {
		final BitmapFont own = frame.getOwnFont();
		frame.setSmallerFont(own);
		if ((width <= 0) || fits(ui, own, text, width)) {
			return text;
		}
		for (int i = 0;; i++) {
			final BitmapFont font = SHARES[i] == 1 ? own : ui.smallerFont(own, SHARES[i]);
			frame.setSmallerFont(font);
			final boolean last = i == (SHARES.length - 1);
			if (!last && !wordsFit(ui, font, text, width)) {
				continue;
			}
			final List<String> rows = TextAreaFrame.wrap(text, width, line -> width(ui, font, line));
			final int room = Math.max(1, (int) ((height / frame.getLineSpacing()) + 0.01f));
			if (rows.size() <= room) {
				return String.join("|n", rows);
			}
			if (last) {
				final StringBuilder shown = new StringBuilder();
				for (int j = 0; j < (room - 1); j++) {
					shown.append(rows.get(j)).append("|n");
				}
				final StringBuilder rest = new StringBuilder();
				for (final String row : rows.subList(room - 1, rows.size())) {
					rest.append(rest.length() == 0 ? "" : " ").append(row);
				}
				return shown + LineCut.cut(rest.toString(),
						line -> width(ui, font, ColorCodedText.withoutCodes(line) + ELLIPSIS) <= width) + ELLIPSIS;
			}
		}
	}

	private static boolean fits(final GameUI ui, final BitmapFont font, final String text, final float width) {
		for (final String line : text.split("\\|[nN]|\n", -1)) {
			if (LineBreaks.overflows(width(ui, font, ColorCodedText.withoutCodes(line)), width)) {
				return false;
			}
		}
		return true;
	}

	/** Whether no word has to be cut in the middle to go on the lines. */
	private static boolean wordsFit(final GameUI ui, final BitmapFont font, final String text, final float width) {
		for (final String word : text.split("\\|[nN]|\n| ")) {
			for (final String piece : LineBreaks.pieces(word)) {
				if (LineBreaks.overflows(width(ui, font, ColorCodedText.withoutCodes(piece)), width)) {
					return false;
				}
			}
		}
		return true;
	}

	private static float width(final GameUI ui, final BitmapFont font, final String line) {
		final GlyphLayout layout = ui.getGlyphLayout();
		layout.setText(font, line);
		return layout.width;
	}
}
