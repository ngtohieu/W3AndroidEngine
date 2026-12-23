package com.etheller.warsmash.launcher;

import java.util.Locale;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.units.DataTable;

/**
 * The language of the launcher's own texts: the player's choice among the languages the game is made in, English
 * until they choose. It is a setting of the launcher alone; neither the system's language nor the game data's
 * changes it, and it does not change the language the game itself is played in, which is the data's.
 */
public final class LauncherLanguage {
	/** The preference that keeps the choice. */
	public static final String KEY = "LauncherLanguage";
	public static final String ENGLISH = "enUS";

	/** The languages of the game, each with its own name for itself, in the order the choice lists them. */
	private static final String[][] LANGUAGES = { { "enUS", "English" }, { "deDE", "Deutsch" },
			{ "esES", "Español (España)" }, { "esMX", "Español (Latinoamérica)" }, { "frFR", "Français" },
			{ "itIT", "Italiano" }, { "koKR", "한국어" }, { "plPL", "Polski" }, { "ptBR", "Português (Brasil)" },
			{ "ruRU", "Русский" }, { "zhCN", "简体中文" }, { "zhTW", "繁體中文" } };

	/** The folders of the Android string resources that hold each language's texts. */
	private static final String[] FOLDERS = { "values", "values-de", "values-es", "values-es-rMX", "values-fr",
			"values-it", "values-ko", "values-pl", "values-pt-rBR", "values-ru", "values-zh-rCN", "values-zh-rTW" };

	private static volatile String current = ENGLISH;
	private static volatile String dataLanguage = ENGLISH;

	private LauncherLanguage() {
	}

	/** The language codes in the order of the choice. */
	public static String[] codes() {
		final String[] codes = new String[LANGUAGES.length];
		for (int i = 0; i < codes.length; i++) {
			codes[i] = LANGUAGES[i][0];
		}
		return codes;
	}

	/** Every language by its own name, in the order of {@link #codes()}. */
	public static String[] names() {
		final String[] names = new String[LANGUAGES.length];
		for (int i = 0; i < names.length; i++) {
			names[i] = LANGUAGES[i][1];
		}
		return names;
	}

	/** A stored choice as one of the codes; English for none or one the launcher does not have. */
	public static String supported(final String stored) {
		final String code = GameLanguage.canonical(stored);
		return index(code) >= 0 ? code : ENGLISH;
	}

	/** The place of a language in {@link #codes()}, or -1. */
	public static int index(final String code) {
		for (int i = 0; i < LANGUAGES.length; i++) {
			if (LANGUAGES[i][0].equals(code)) {
				return i;
			}
		}
		return -1;
	}

	/** The folder of the string resources of a language, below the Android res folder. */
	public static String folder(final String code) {
		final int at = index(code);
		return FOLDERS[Math.max(0, at)];
	}

	/** The locale whose string resources Android reads for a language. */
	public static Locale locale(final String code) {
		final String chosen = supported(code);
		return new Locale(chosen.substring(0, 2), chosen.substring(2));
	}

	/** Chooses the language of the launcher's texts. */
	public static void use(final String stored) {
		current = supported(stored);
	}

	public static String current() {
		return current;
	}

	/** Notes the language the game data of a configuration is read in, whose glue strings the launcher shows. */
	public static void useData(final DataTable ini) {
		dataLanguage = ini == null ? ENGLISH : languageOf(ini);
	}

	/**
	 * The language the data is read in: the chosen one, else the one its folder says it was made in; empty for a
	 * folder that does not say, as its paths alone look the same in every language.
	 */
	private static String languageOf(final DataTable ini) {
		final String chosen = GameLanguage.configured(ini);
		// A choice that the data does not hold is not read.
		return chosen.isEmpty() || !chosen.equals(GameLanguage.effective(ini)) ? DataFolderCheck.toldLanguage(ini)
				: chosen;
	}

	/**
	 * Whether the game data's glue strings are known to be in the launcher's language. When they are not, the launcher
	 * words its own buttons and labels in its language; the names of campaigns, missions and maps stay the data's.
	 */
	public static boolean dataSpeaksLauncherLanguage() {
		return current.equals(dataLanguage);
	}
}
