package com.etheller.warsmash.launcher;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * How the launcher's language writes numbers. The signs are its own and not the system's locale data, whose narrow
 * spaces the game's fonts do not have.
 */
public final class LauncherNumbers {
	private LauncherNumbers() {
	}

	private static String signs(final String language) {
		switch (language) {
		case "deDE":
		case "esES":
		case "itIT":
		case "ptBR":
			return ",.";
		case "frFR":
		case "plPL":
		case "ruRU":
			return ", ";
		default:
			return ".,";
		}
	}

	/** With this many decimals: 1.9, 0.25. */
	public static String decimals(final double value, final int decimals) {
		return decimals(value, decimals, LauncherLanguage.current());
	}

	/** As another language than the launcher's writes it: the one the game itself is shown in. */
	public static String decimals(final double value, final int decimals, final String language) {
		return new BigDecimal(value).setScale(decimals, RoundingMode.HALF_UP).toPlainString().replace('.',
				signs(language).charAt(0));
	}

	/** A whole number with its thousands set apart: 12,345. */
	public static String whole(final long value) {
		final String digits = Long.toString(Math.abs(value));
		final char apart = signs(LauncherLanguage.current()).charAt(1);
		final StringBuilder text = new StringBuilder(value < 0 ? "-" : "");
		for (int i = 0; i < digits.length(); i++) {
			if ((i > 0) && (((digits.length() - i) % 3) == 0)) {
				text.append(apart);
			}
			text.append(digits.charAt(i));
		}
		return text.toString();
	}

	/** A count of weighted wins: whole when it is whole, else with its two decimals (0.25, 1.75). */
	public static String wins(final double value) {
		if (Math.abs(value - Math.rint(value)) < 1e-9) {
			return Long.toString(Math.round(value));
		}
		final String text = decimals(value, 2);
		return text.endsWith("0") ? text.substring(0, text.length() - 1) : text;
	}
}
