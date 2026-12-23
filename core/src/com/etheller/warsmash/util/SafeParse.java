package com.etheller.warsmash.util;

/**
 * Reads numbers out of object data text. Custom maps leave fields empty or fill them with placeholders or garbage;
 * those read as zero like an unset field in the editor, and never throw.
 */
public final class SafeParse {
	/** Far beyond every value of the game; a sum of many of them is still a number, a product of two is not. */
	private static final float LARGEST = 1e30f;

	private SafeParse() {
	}

	private static boolean blank(final String text) {
		return (text == null) || text.isEmpty() || "-".equals(text) || "_".equals(text);
	}

	public static float parseFloat(final String text) {
		return parseFloat(text, 0f);
	}

	public static float parseFloat(final String text, final float fallback) {
		if (blank(text)) {
			return fallback;
		}
		try {
			final float value = Float.parseFloat(text.trim());
			// "NaN" is no number for the game: one would spread through every sum it gets into.
			return Float.isNaN(value) ? fallback : Math.max(-LARGEST, Math.min(LARGEST, value));
		}
		catch (final NumberFormatException e) {
			return fallback;
		}
	}

	/** Whether a number is one the text held, not one brought back from beyond the largest. */
	public static boolean isInRange(final float number) {
		return Math.abs(number) < LARGEST;
	}

	public static int parseInt(final String text) {
		return parseInt(text, 0);
	}

	public static int parseInt(final String text, final int fallback) {
		if (blank(text)) {
			return fallback;
		}
		final String trimmed = text.trim();
		try {
			return Integer.parseInt(trimmed);
		}
		catch (final NumberFormatException e) {
			try {
				return (int) Double.parseDouble(trimmed);
			}
			catch (final NumberFormatException e2) {
				return fallback;
			}
		}
	}

	public static long parseLong(final String text) {
		if (blank(text)) {
			return 0L;
		}
		final String trimmed = text.trim();
		try {
			return Long.parseLong(trimmed);
		}
		catch (final NumberFormatException e) {
			try {
				return (long) Double.parseDouble(trimmed);
			}
			catch (final NumberFormatException e2) {
				return 0L;
			}
		}
	}
}
