package com.etheller.warsmash.desktop.launcher;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Align;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.SetupWindow;
import com.etheller.warsmash.launcher.SkinArt;

/**
 * Draws a {@link SetupWindow}: over the whole screen the art's background and a dialog of the skin, or the launcher's
 * plain look (icon, gold title, dark buttons) where there is no art, as on the first start. The window has the app's
 * icon, its title and the game's name on top, one row for each step of the setup, and its buttons below.
 */
final class SetupWindowView {
	private static final int PLAIN_BACKGROUND = 0xFF0A0C16;
	private static final int PLAIN_TITLE = 0xFFF5C518;
	private static final int PLAIN_TEXT = 0xFFFFFFFF;
	private static final int PLAIN_GREY = 0xFFBDB6A6;
	private static final int CHECK_GREEN = 0xFF3CCB5A;

	private final Gui g;
	private final LauncherBoard b;
	private final LauncherArt art;
	private final TextureRegion emblem;

	private SetupWindowView(final Gui g, final LauncherBoard b, final LauncherArt art, final TextureRegion emblem) {
		this.g = g;
		this.b = b;
		this.art = art;
		this.emblem = emblem;
	}

	/**
	 * @param art the skin to draw with, or null for the plain look
	 * @return the act of the button that was clicked, or null
	 */
	static SetupWindow.Act draw(final Gui g, final LauncherBoard b, final LauncherArt art,
			final TextureRegion emblem, final SetupWindow window) {
		final SetupWindowView view = new SetupWindowView(g, b, art, emblem);
		return art == null ? view.plain(window) : view.skinned(window);
	}

	// ---------------------------------------------------------------- sizes

	private float titleSize() {
		return this.b.tablet ? 52 : 38;
	}

	private float textSize() {
		return this.b.tablet ? 37 : 27;
	}

	private float smallSize() {
		return this.b.tablet ? 31 : 23;
	}

	private float buttonH() {
		return this.b.tablet ? 114 : 96;
	}

	private float unit() {
		return this.b.tablet ? 40 : 28;
	}

	private float dialogW() {
		return Math.min(this.b.width * 0.94f, this.b.tablet ? 1700 : 1200);
	}

	private float barH() {
		return buttonH() * 0.34f;
	}

	/** A step's row: its name and percent over its bar. */
	private float stepH() {
		return (smallSize() * 1.5f) + barH() + (unit() * 0.25f);
	}

	private boolean stepped(final SetupWindow window) {
		return !window.steps().isEmpty() || !window.game.isEmpty();
	}

	// ---------------------------------------------------------------- shared rows

	private float lineHeight(final SetupWindow.Line line, final float width) {
		switch (line.row) {
		case NAME:
			return textSize() * 1.4f;
		case DETAIL:
		case STATUS:
			return smallSize() * 1.4f;
		default:
			return Math.max(textSize() * 1.4f, this.g.linesHeight(line.text, width, textSize()) + (textSize() * 0.35f));
		}
	}

	private void drawLine(final SetupWindow.Line line, final float x, final float y, final float w, final float h,
			final int text, final int grey, final int gold, final int align) {
		switch (line.row) {
		case NAME:
			this.g.text(line.text, x, y, w, h, textSize(), text, align);
			break;
		case DETAIL:
			this.g.text(line.text, x, y, w, h, smallSize(), grey, align);
			break;
		case STATUS:
			this.g.text(line.text, x, y, w, h, smallSize(), gold, align);
			break;
		default:
			this.g.lines(line.text, x, y, w, h, textSize(), text, align);
			break;
		}
	}

	/** The rows of the steps, from y; returns the height they take. */
	private float steps(final SetupWindow window, final float x, final float y, final float w, final int text,
			final int grey, final boolean reforged, final boolean plain) {
		float cy = y;
		for (final SetupWindow.Step step : window.steps()) {
			final float labelH = smallSize() * 1.5f;
			this.g.text(step.label, x, cy, w * 0.72f, labelH, smallSize(), text, Align.left);
			this.g.text(step.percent, x + (w * 0.7f), cy, w * 0.3f, labelH, smallSize(), grey, Align.right);
			cy += labelH;
			final float bh = barH();
			final float mark = bh * 1.5f;
			drawBar(step.fraction, x, cy, w - mark - (unit() * 0.3f), bh, reforged, plain);
			if (step.done()) {
				check(x + w - mark, cy + (bh / 2) - (mark / 2), mark);
			}
			cy += bh + (unit() * 0.25f);
		}
		return cy - y;
	}

	/** A green check mark in a box of the size. */
	private void check(final float x, final float y, final float size) {
		final float thick = Math.max(3, size * 0.16f);
		this.g.line(x + (size * 0.12f), y + (size * 0.55f), x + (size * 0.4f), y + (size * 0.82f), thick, CHECK_GREEN);
		this.g.line(x + (size * 0.4f), y + (size * 0.82f), x + (size * 0.92f), y + (size * 0.2f), thick, CHECK_GREEN);
	}

	/**
	 * A bar: the track, the fill, then the frame over both. The fill reaches the frame's inner edge on every side, so at
	 * 100 % nothing of the groove shows at either end, and at 0 % nothing is drawn.
	 */
	private void drawBar(final double fraction, final float x, final float y, final float w, final float h,
			final boolean reforged, final boolean plain) {
		final Gui g = this.g;
		final boolean classic = !plain && !reforged;
		final float inset = classic ? h * 0.14f : 2;
		if (plain) {
			g.fill(x, y, w, h, 0xFF18181F);
		}
		else if (reforged) {
			g.fill(x, y, w, h, 0xFF0A0908);
		}
		else {
			final float edge = h * 0.2f;
			g.tiled(this.art.image(SkinArt.SLIDER_BACKGROUND), x + edge, y + edge, w - (2 * edge), h - (2 * edge),
					h * 0.4f, h * 0.4f);
		}
		final int from = plain ? 0xFF2A45BF : reforged ? 0xFF5AA0F0 : 0xFF3A3AE0;
		final int to = plain ? 0xFF131D70 : reforged ? 0xFF1D4F9E : 0xFF12128A;
		final float fillW = (float) ((w - (2 * inset)) * Math.max(0, Math.min(1, fraction)));
		if (fillW > 0) {
			g.gradient(x + inset, y + inset, fillW, h - (2 * inset), from, to, true);
		}
		if (plain) {
			g.outline(x, y, w, h, 2, 0xFF3A3430);
		}
		else if (reforged) {
			g.outline(x, y, w, h, 2, 0xFF3A3631);
		}
		else {
			g.nine(this.art.frame(SkinArt.SLIDER_BORDER), x, y, w, h, h * 0.35f);
		}
	}

	// ---------------------------------------------------------------- skinned

	private SetupWindow.Act skinned(final SetupWindow window) {
		final Gui g = this.g;
		final LauncherBoard b = this.b;
		final SkinArt.Palette palette = g.palette;
		final boolean reforged = this.art.reforged;
		final String own = SkinArt.setupBackground(reforged);
		final TextureRegion background = this.art.image(this.art.has(own) ? own : SkinArt.BACKGROUND);
		g.cover(background, 0, 0, b.width, b.height, 0.5f);
		g.fill(0, 0, b.width, b.height, 0x6B000000);

		final boolean stepped = stepped(window);
		final float edge = b.tablet ? 48 : 32;
		final float pad = unit();
		final float w = dialogW();
		final float iconSize = stepped ? (b.tablet ? 150 : 100) : window.icon ? (b.tablet ? 130 : 90) : 0;
		final float iconGap = iconSize > 0 ? pad : 0;
		final float innerX = edge + pad;
		final float bodyX = innerX + iconSize + iconGap;
		final float bodyW = w - bodyX - innerX;
		final float gap = pad * 0.45f;
		final float titleH = titleSize() * 1.3f;
		final float gameH = window.game.isEmpty() ? 0 : textSize() * 1.4f;

		float bodyH = titleH + gap;
		if (gameH > 0) {
			bodyH += gameH + gap;
		}
		final List<Float> heights = new ArrayList<>();
		for (final SetupWindow.Line line : window.lines()) {
			final float h = lineHeight(line, bodyW);
			heights.add(h);
			bodyH += h + gap;
		}
		bodyH += window.steps().size() * stepH();
		final boolean notes = !window.noteLeft.isEmpty() || !window.noteRight.isEmpty();
		if (notes) {
			bodyH += smallSize() * 1.4f + gap;
		}
		final boolean buttons = !window.buttons().isEmpty();
		if (buttons) {
			bodyH += buttonH() + (gap * 0.4f);
		}
		final float h = Math.max(bodyH, iconSize + titleH) + (2 * edge) + (pad * 0.8f);
		final float x = (b.width - w) / 2;
		final float y = (b.height - h) / 2;
		g.dialog(x, y, w, h);
		final float top = y + edge + (pad * 0.4f);
		if (stepped) {
			g.image(this.emblem, x + innerX, top, iconSize, iconSize);
		}
		else if (window.icon) {
			g.image(SkinArt.QUESTION, x + innerX, top, iconSize, iconSize);
		}
		float cy = top;
		g.text(window.title, x + bodyX, cy, bodyW, titleH, titleSize(), palette.gold, Align.left);
		cy += titleH + gap;
		if (gameH > 0) {
			g.text(window.game, x + bodyX, cy, bodyW, gameH, textSize(), palette.text, Align.left);
			cy += gameH + gap;
		}
		cy += steps(window, x + bodyX, cy, bodyW, palette.text, palette.text2, reforged, false);
		for (int i = 0; i < window.lines().size(); i++) {
			final float lh = heights.get(i);
			drawLine(window.lines().get(i), x + bodyX, cy, bodyW, lh, palette.text, palette.text2, palette.gold,
					Align.left);
			cy += lh + gap;
		}
		if (notes) {
			final float nh = smallSize() * 1.4f;
			g.text(window.noteLeft, x + bodyX, cy, bodyW * 0.62f, nh, smallSize(), palette.text2, Align.left);
			g.text(window.noteRight, x + bodyX + (bodyW * 0.5f), cy, bodyW * 0.5f, nh, smallSize(), palette.text2,
					Align.right);
		}
		SetupWindow.Act clicked = null;
		if (buttons) {
			final float by = (y + h) - edge - (pad * 0.4f) - buttonH();
			clicked = skinnedButtons(window, x + innerX, by, w - (2 * innerX));
		}
		return clicked;
	}

	private SetupWindow.Act skinnedButtons(final SetupWindow window, final float x, final float y, final float w) {
		final Gui g = this.g;
		final float h = buttonH();
		final float size = textSize();
		SetupWindow.Act clicked = null;
		float left = x;
		float right = x + w;
		final List<SetupWindow.Button> list = window.buttons();
		for (int i = list.size() - 1; i >= 0; i--) {
			final SetupWindow.Button button = list.get(i);
			if (!button.right) {
				continue;
			}
			final float bw = itemW(button, h, size);
			right -= bw;
			clicked = place(g, button, right, y, bw, h, size, clicked);
			right -= unit() * 0.5f;
		}
		for (final SetupWindow.Button button : list) {
			if (button.right) {
				continue;
			}
			final float bw = itemW(button, h, size);
			clicked = place(g, button, left, y, bw, h, size, clicked);
			left += bw + (unit() * 0.5f);
		}
		return clicked;
	}

	private float buttonW(final String label, final float h, final float size) {
		return Math.max(h * 3, this.g.width(label, size) + (h * 0.9f));
	}

	/** The width a button takes, or a link: its words and a little room on both sides. */
	private float itemW(final SetupWindow.Button button, final float h, final float size) {
		return button.link ? this.g.width(button.label, size) + (unit() * 0.7f) : buttonW(button.label, h, size);
	}

	private SetupWindow.Act place(final Gui g, final SetupWindow.Button button, final float x, final float y,
			final float w, final float h, final float size, final SetupWindow.Act clicked) {
		if (button.link) {
			final int gold = this.art == null ? PLAIN_TITLE : g.palette.gold;
			return g.link("setup:" + button.act, button.label, x, y, w, h, size, gold) ? button.act : clicked;
		}
		final boolean hit = g.button("setup:" + button.act, button.label, x, y, w, h, size, Gui.TONE_NORMAL);
		if ((button.tip != null) && g.over(x, y, w, h)) {
			g.tip(button.tip);
		}
		return hit ? button.act : clicked;
	}

	// ---------------------------------------------------------------- plain

	private SetupWindow.Act plain(final SetupWindow window) {
		final Gui g = this.g;
		final LauncherBoard b = this.b;
		g.fill(0, 0, b.width, b.height, PLAIN_BACKGROUND);
		final float em = (b.tablet ? 330 : 148) * 0.75f;
		final float pad = unit();
		final float w = dialogW();
		final float colW = w * 0.72f;
		final float gap = pad * 0.7f;
		final float th = titleSize() * 0.8f * 1.3f;
		final float gameH = window.game.isEmpty() ? 0 : textSize() * 1.4f;
		float stack = em + gap + th;
		if (gameH > 0) {
			stack += gap * 0.5f + gameH;
		}
		final List<Float> heights = new ArrayList<>();
		for (final SetupWindow.Line line : window.lines()) {
			final float lh = Math.max(textSize() * 1.4f, g.linesHeight(line.text, w, textSize()) + 2);
			heights.add(lh);
			stack += gap + lh;
		}
		if (!window.steps().isEmpty()) {
			stack += gap + (window.steps().size() * stepH());
		}
		final boolean notes = !window.noteLeft.isEmpty() || !window.noteRight.isEmpty();
		if (notes) {
			stack += smallSize() * 1.4f;
		}
		final float bh = buttonH();
		final boolean buttons = !window.buttons().isEmpty();
		if (buttons) {
			stack += gap + bh;
		}
		float y = (b.height - stack) / 2;
		final float cx = b.width / 2;
		g.image(this.emblem, cx - (em / 2), y, em, em);
		y += em + gap;
		g.text(window.title, 0, y, b.width, th, titleSize() * 0.8f, PLAIN_TITLE, Align.center);
		y += th;
		if (gameH > 0) {
			y += gap * 0.5f;
			g.text(window.game, 0, y, b.width, gameH, textSize(), PLAIN_TEXT, Align.center);
			y += gameH;
		}
		if (!window.steps().isEmpty()) {
			y += gap;
			y += steps(window, cx - (colW / 2), y, colW, PLAIN_TEXT, PLAIN_GREY, false, true);
		}
		for (int i = 0; i < window.lines().size(); i++) {
			final float lh = heights.get(i);
			y += gap;
			drawLine(window.lines().get(i), cx - (w / 2), y, w, lh, PLAIN_TEXT, PLAIN_GREY, PLAIN_TITLE, Align.center);
			y += lh;
		}
		if (notes) {
			final float nh = smallSize() * 1.4f;
			g.text(window.noteLeft, cx - (colW / 2), y, colW * 0.62f, nh, smallSize(), PLAIN_GREY, Align.left);
			g.text(window.noteRight, (cx - (colW / 2)) + (colW * 0.5f), y, colW * 0.5f, nh, smallSize(), PLAIN_GREY,
					Align.right);
			y += nh;
		}
		SetupWindow.Act clicked = null;
		if (buttons) {
			y += gap;
			final List<SetupWindow.Button> list = window.buttons();
			final float between = pad * 0.6f;
			float rowW = between * (list.size() - 1);
			for (final SetupWindow.Button button : list) {
				rowW += itemW(button, bh, textSize());
			}
			float x = cx - (rowW / 2);
			for (final SetupWindow.Button button : list) {
				final float bw = itemW(button, bh, textSize());
				if (button.link) {
					if (g.link("setup:" + button.act, button.label, x, y, bw, bh, textSize(), PLAIN_TITLE)) {
						clicked = button.act;
					}
					x += bw + between;
					continue;
				}
				final boolean hover = g.over(x, y, bw, bh);
				if (button.primary) {
					g.gradient(x, y, bw, bh, hover ? 0xFF3A5CE0 : 0xFF2A46C0, hover ? 0xFF1A2E90 : 0xFF111C70, false);
					g.outline(x, y, bw, bh, 3, 0xFF9AA8F0);
				}
				else {
					g.fill(x, y, bw, bh, hover ? 0xFF2A2A36 : 0xFF18181F);
					g.outline(x, y, bw, bh, 3, 0xFF6A5A40);
				}
				if (g.button("setup:" + button.act, button.label, x, y, bw, bh, textSize(), Gui.TONE_NORMAL)) {
					clicked = button.act;
				}
				x += bw + between;
			}
		}
		return clicked;
	}
}
