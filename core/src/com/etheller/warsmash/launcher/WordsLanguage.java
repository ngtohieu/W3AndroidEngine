package com.etheller.warsmash.launcher;

import java.util.Locale;
import java.util.function.UnaryOperator;

/** Tells the language of game data that does not name it, from the words the data has for a few of the game's strings. */
public final class WordsLanguage {
	/** Strings the launcher has in every language too. */
	private static final String[] KEYS = { "CANCEL", "VICTORY", "DEFEAT", "KEY_OPTIONS", "LOAD_GAME", "PLAYERS", "RANDOM",
			"HUMAN", "UNDEAD", "NIGHT_ELF", "DELETE", "TEAM", "NONE", "RACE", "SCORE" };
	/** As many have to be a language's own words; one or two are the same in several languages. */
	private static final int ENOUGH = 3;

	private WordsLanguage() {
	}

	/**
	 * @param strings the data's string for a key, the key itself where it has none
	 * @return the code of a language of the launcher, or "" when the words are none of theirs
	 */
	public static String of(final UnaryOperator<String> strings) {
		final String[] words = new String[KEYS.length];
		int cyrillic = 0;
		int hangul = 0;
		for (int i = 0; i < KEYS.length; i++) {
			final String text = strings.apply(KEYS[i]);
			words[i] = (text == null) || text.equals(KEYS[i]) ? "" : GlueText.plain(text).trim();
			if (hasScript(words[i], Character.UnicodeScript.CYRILLIC)) {
				cyrillic++;
			}
			if (hasScript(words[i], Character.UnicodeScript.HANGUL)) {
				hangul++;
			}
		}
		if (Math.max(cyrillic, hangul) >= ENOUGH) {
			return cyrillic > hangul ? "ruRU" : "koKR";
		}
		String found = "";
		int most = ENOUGH - 1;
		for (final String code : LauncherLanguage.codes()) {
			int same = 0;
			for (int i = 0; i < KEYS.length; i++) {
				if (!words[i].isEmpty() && words[i].equalsIgnoreCase(
						LauncherText.inLanguage(code, "glue_" + KEYS[i].toLowerCase(Locale.ROOT)))) {
					same++;
				}
			}
			if (same > most) {
				most = same;
				found = code;
			}
		}
		return found;
	}

	private static boolean hasScript(final String text, final Character.UnicodeScript script) {
		return text.codePoints().anyMatch(point -> Character.UnicodeScript.of(point) == script);
	}
}
