package com.etheller.warsmash.launcher;

import java.text.DateFormat;
import java.text.SimpleDateFormat;

/**
 * How the launcher's language writes the date and time of a save or a replay. The order and the signs are its own and
 * not the system's locale data, whose narrow spaces the game's fonts do not have; the names of the months and of the
 * halves of the day are the locale's.
 */
public final class LauncherDates {
	private LauncherDates() {
	}

	/** In numbers, for the rows of a list. */
	public static DateFormat brief() {
		return format(0);
	}

	/** With the month's name where the language writes it, for the details of one entry. */
	public static DateFormat full() {
		return format(1);
	}

	private static DateFormat format(final int length) {
		final String language = LauncherLanguage.current();
		return new SimpleDateFormat(patterns(language)[length], LauncherLanguage.locale(language));
	}

	private static String[] patterns(final String language) {
		switch (language) {
		case "deDE":
			return new String[] { "dd.MM.yy, HH:mm", "dd.MM.yyyy, HH:mm" };
		case "esES":
			return new String[] { "d/M/yy, H:mm", "d MMM yyyy, H:mm" };
		case "esMX":
			return new String[] { "dd/MM/yy, H:mm", "d MMM yyyy, H:mm" };
		case "frFR":
			return new String[] { "dd/MM/yyyy HH:mm", "d MMM yyyy, HH:mm" };
		case "itIT":
			return new String[] { "dd/MM/yy, HH:mm", "d MMM yyyy, HH:mm" };
		case "koKR":
			return new String[] { "yy. M. d. a h:mm", "yyyy. M. d. a h:mm" };
		case "plPL":
			return new String[] { "d.MM.yyyy, HH:mm", "d MMM yyyy, HH:mm" };
		case "ptBR":
			return new String[] { "dd/MM/yyyy, HH:mm", "d 'de' MMM 'de' yyyy, HH:mm" };
		case "ruRU":
			return new String[] { "dd.MM.yyyy, HH:mm", "d MMM yyyy 'г.', HH:mm" };
		case "zhCN":
			return new String[] { "yyyy/M/d HH:mm", "yyyy年M月d日 HH:mm" };
		case "zhTW":
			return new String[] { "yyyy/M/d ah:mm", "yyyy年M月d日 ah:mm" };
		default:
			return new String[] { "M/d/yy, h:mm a", "MMM d, yyyy, h:mm a" };
		}
	}
}
