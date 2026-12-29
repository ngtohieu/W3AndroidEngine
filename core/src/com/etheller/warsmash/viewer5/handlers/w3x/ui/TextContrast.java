package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.graphics.Color;

/** How well a text can be told from what is behind it, as the web's accessibility guidelines measure it. */
final class TextContrast {
	/** What the guidelines ask of a text of usual size. */
	static final float READABLE = 4.5f;
	private static final int STEPS = 20;

	private TextContrast() {
	}

	private static float linear(final float channel) {
		return channel <= 0.04045f ? channel / 12.92f : (float) Math.pow((channel + 0.055f) / 1.055f, 2.4);
	}

	static float luminance(final Color color) {
		return (0.2126f * linear(color.r)) + (0.7152f * linear(color.g)) + (0.0722f * linear(color.b));
	}

	/** 1 for the same brightness up to 21 for black and white. */
	static float ratio(final Color one, final Color other) {
		final float a = luminance(one) + 0.05f;
		final float b = luminance(other) + 0.05f;
		return Math.max(a, b) / Math.min(a, b);
	}

	/** A color drawn at a part of its strength over an opaque one. */
	static Color over(final Color color, final float alpha, final Color behind) {
		return new Color(behind.r + ((color.r - behind.r) * alpha), behind.g + ((color.g - behind.g) * alpha),
				behind.b + ((color.b - behind.b) * alpha), 1);
	}

	/** Whether a text drawn at a part of its strength can be read on the color. */
	static boolean readable(final Color text, final float alpha, final Color behind) {
		return ratio(over(text, alpha, behind), behind) >= READABLE;
	}

	/** The color, only as much lighter as it takes to be read on the other; white when no color is light enough. */
	static Color lightened(final Color text, final float alpha, final Color behind) {
		for (int i = 0; i < STEPS; i++) {
			final Color lighter = over(Color.WHITE, i / (float) STEPS, text);
			if (readable(lighter, alpha, behind)) {
				return lighter;
			}
		}
		return new Color(Color.WHITE);
	}
}
