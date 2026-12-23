package com.etheller.warsmash.launcher;

/**
 * The places of a question window: its title, an explanation and a row of buttons, in design pixels from the window's
 * top left corner. The window grows with its texts, first in height, then in width; only when the whole board is too
 * small for them the letters shrink. No text is ever cut.
 */
public final class QuestionLayout {
	/** Measures text as the launcher draws it, in design pixels. */
	public interface Measure {
		/** The height of the text wrapped to a width, with the room of its last line's descenders. */
		float height(String text, float width, float size);

		/** The width of a line. */
		float width(String text, float size);
	}

	/** The look of a launcher's question window: the smallest sizes, which short texts keep. */
	public static final class Style {
		public float width, height;
		/** The room at the left (with the picture) and right of the texts and above the title. */
		public float textLeft, textRight, textTop;
		public float titleSize, lineSize;
		/** Between the title and the explanation, and how far down the explanation starts at least. */
		public float lineGap, lineTop;
		/** The buttons: their room to the window's sides and bottom, and between each other. */
		public float buttonInset, buttonGap, buttonW, buttonH, buttonText;
		/** What a button's frame takes of its width on both sides together. */
		public float buttonRim;
		/** Between the texts and the buttons. */
		public float buttonsGap;

		/** The Android launcher's question: centred, or beside its picture. */
		public static Style android(final LauncherBoard b, final boolean picture) {
			final boolean t = b.tablet;
			final Style style = new Style();
			style.width = t ? 1200 : 900;
			style.height = t ? 620 : 440;
			style.buttonInset = t ? 80 : 56;
			style.textRight = style.buttonInset;
			style.textLeft = style.buttonInset + (picture ? androidPicture(b) + (t ? 40 : 24) : 0);
			style.textTop = t ? 100 : 64;
			style.titleSize = picture ? b.body * 1.25f : b.title;
			style.lineSize = b.body;
			style.lineGap = t ? 32 : 20;
			style.buttonsGap = t ? 32 : 20;
			style.buttonGap = t ? 32 : 24;
			style.buttonW = t ? 480 : 360;
			style.buttonH = b.buttonH;
			style.buttonText = b.buttonText;
			style.buttonRim = b.buttonH * 0.4f;
			return style;
		}

		/** The side of the picture of an Android question. */
		public static float androidPicture(final LauncherBoard b) {
			return b.tablet ? 160 : 112;
		}

		/** The desktop launcher's question: beside its picture, with the buttons at the right. */
		public static Style desktop(final LauncherBoard b) {
			final boolean t = b.tablet;
			final Style style = desktopNotice(b);
			style.width = t ? 1400 : 1000;
			style.height = t ? 620 : 440;
			style.textLeft = desktopEdge(b) + desktopPicture(b) + 60;
			style.textTop = desktopEdge(b) + 30;
			style.lineTop = desktopEdge(b) + (t ? 250 : 180);
			return style;
		}

		/** The desktop launcher's notice with a heading line and no picture. */
		public static Style desktopNotice(final LauncherBoard b) {
			final boolean t = b.tablet;
			final float edge = desktopEdge(b);
			final Style style = new Style();
			style.width = t ? 1500 : 1100;
			style.height = t ? 620 : 470;
			style.buttonInset = edge + 20;
			style.textLeft = style.buttonInset;
			style.textRight = style.buttonInset;
			style.textTop = edge + 20;
			style.lineTop = edge + (t ? 100 : 70);
			style.titleSize = t ? 44 : 32;
			style.lineSize = t ? 32 : 24;
			style.lineGap = 16;
			style.buttonsGap = 12;
			style.buttonGap = t ? 32 : 20;
			style.buttonW = t ? 360 : 260;
			style.buttonH = t ? 112 : 96;
			style.buttonText = t ? 40 : 30;
			style.buttonRim = style.buttonH * 0.4f;
			return style;
		}

		public static float desktopEdge(final LauncherBoard b) {
			return b.tablet ? 48 : 32;
		}

		public static float desktopPicture(final LauncherBoard b) {
			return b.tablet ? 140 : 96;
		}
	}

	private static final int SHRINK_STEPS = 12;
	private static final float SHRINK = 0.95f;
	private static final int WIDTH_STEPS = 4;

	public final float width, height;
	public final float textX, textW;
	public final float titleY, titleH, titleSize;
	public final float lineY, lineH, lineSize;
	public final float buttonY, buttonW, buttonText;

	private QuestionLayout(final Style style, final Measure measure, final String title, final String line,
			final String[] buttons, final float width, final float shrink) {
		this.width = width;
		this.textX = style.textLeft;
		this.textW = width - style.textLeft - style.textRight;
		this.titleSize = style.titleSize * shrink;
		this.lineSize = style.lineSize * shrink;
		this.titleY = style.textTop;
		this.titleH = title.isEmpty() ? 0 : measure.height(title, this.textW, this.titleSize);
		this.lineY = Math.max(style.lineTop * shrink, this.titleY + this.titleH + (style.lineGap * shrink));
		this.lineH = line.isEmpty() ? 0 : measure.height(line, this.textW, this.lineSize);
		final float room = ((width - (2 * style.buttonInset)) - ((buttons.length - 1) * style.buttonGap))
				/ buttons.length;
		float widest = 0;
		for (final String button : buttons) {
			widest = Math.max(widest, measure.width(button, style.buttonText));
		}
		this.buttonW = Math.min(room, Math.max(style.buttonW, widest + style.buttonRim));
		final float label = this.buttonW - style.buttonRim;
		this.buttonText = widest <= label ? style.buttonText : (style.buttonText * label) / widest;
		final float textsEnd = this.lineH > 0 ? this.lineY + this.lineH : this.titleY + this.titleH;
		this.height = Math.max(style.height, textsEnd + style.buttonsGap + style.buttonH + style.buttonInset);
		this.buttonY = this.height - style.buttonInset - style.buttonH;
	}

	/**
	 * @param line      the explanation, or empty
	 * @param maxWidth  the widest the window may get on the board
	 * @param maxHeight the highest the window may get on the board
	 */
	public static QuestionLayout of(final Style style, final Measure measure, final String title, final String line,
			final String[] buttons, final float maxWidth, final float maxHeight) {
		final float narrow = Math.min(style.width, maxWidth);
		final String heading = title == null ? "" : title;
		final String text = line == null ? "" : line;
		float shrink = 1;
		for (int step = 0;; step++) {
			for (int i = 0; i <= WIDTH_STEPS; i++) {
				final QuestionLayout layout = new QuestionLayout(style, measure, heading, text, buttons,
						narrow + (((maxWidth - narrow) * i) / WIDTH_STEPS), shrink);
				final boolean last = i == WIDTH_STEPS;
				if (((layout.height <= maxHeight) && ((layout.buttonText >= style.buttonText) || last))
						|| (last && (step == SHRINK_STEPS))) {
					return layout;
				}
			}
			shrink *= SHRINK;
		}
	}
}
