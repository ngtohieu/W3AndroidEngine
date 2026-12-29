package com.etheller.warsmash.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.etheller.warsmash.input.touch.TouchInputRouter;

/**
 * The key that a button's or a command's name ends with in brackets, "Quests (F9)" or "Move (M)", also in the full
 * width form of Chinese, Korean and Japanese data. Who plays by touch has no use for it.
 */
public final class KeyMarks {
	private static final String NAMES = "ESC|Escape|Tab|Enter|F1[0-2]|F[1-9]";
	private static final String CODES = "(?:\\|c[0-9a-f]{8})*";
	/** One Latin or Cyrillic letter or digit, of either width, or the name of a key; one Chinese character is a word. */
	private static final String KEY = "(?:[0-9a-z\u00C0-\u024F\u0400-\u04FF\uFF10-\uFF19\uFF21-\uFF3A\uFF41-\uFF5A]"
			+ "|" + NAMES + ")";
	/** The gold key of a command, wherever in its name; "(|cffffcc00Level 2|r)" is none. */
	private static final Pattern GOLD = Pattern
			.compile("(?i)\\s*[(\uFF08]\\|cffffcc00(?:[^|]|" + NAMES + ")\\|r[)\uFF09]");
	/** The name of a skill ends before its level, " - [Level 1]". */
	private static final Pattern MARK = Pattern.compile("(?i)(?:\\s|\\|n)*" + CODES + "[(\uFF08]\\s*" + CODES + KEY
			+ "(?:\\|r)*\\s*[)\uFF09](?=(?:\\s|\\|r)*(?:-\\s*" + CODES + "\\[[^\\]]*\\](?:\\s|\\|r)*)?$)");

	private KeyMarks() {
	}

	/** The name as it is shown now: without its key under the touch scheme. */
	public static String shown(final String name) {
		return TouchInputRouter.isActive() ? without(name) : name;
	}

	/** The name of a command, whose key is gold, without it. */
	public static String withoutGold(final String name) {
		return GOLD.matcher(name).replaceAll("");
	}

	public static String without(final String name) {
		if ((name == null) || ((name.indexOf(')') < 0) && (name.indexOf('\uFF09') < 0))) {
			return name;
		}
		final Matcher mark = MARK.matcher(name);
		// A name that is nothing but the mark stays.
		return mark.find() && (mark.start() > 0) ? name.substring(0, mark.start()) + name.substring(mark.end()) : name;
	}
}
