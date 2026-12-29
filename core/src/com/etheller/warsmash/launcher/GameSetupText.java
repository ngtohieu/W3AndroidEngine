package com.etheller.warsmash.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.datasources.GameLanguage;

/** The words of the first window, for both launchers: what a found game is called and what is wrong with it. */
public final class GameSetupText {
	/** The launcher's own texts by resource name, with their %1$s arguments. */
	public interface Texts {
		String get(String name, Object... arguments);
	}

	/** The first version that is Reforged (1.32.0). */
	private static final int REFORGED_MINOR = 32;

	private GameSetupText() {
	}

	/** "Warcraft III Reforged 1.32.10 · English". */
	public static String name(final GameSetup.Found found, final Texts texts) {
		final String version = found.shortVersion();
		final String game;
		if (version.isEmpty()) {
			game = texts.get("setup_name_unknown");
		}
		else {
			game = texts.get(reforged(found) ? "setup_name_reforged" : "setup_name", version);
		}
		return found.locale.isEmpty() ? game : game + " · " + GameLanguage.displayName(found.locale);
	}

	private static boolean reforged(final GameSetup.Found found) {
		final String[] parts = found.gameVersion.split("\\.");
		try {
			return (parts.length > 1) && ((Integer.parseInt(parts[0]) > 1) || (Integer.parseInt(parts[1]) >= REFORGED_MINOR));
		}
		catch (final NumberFormatException e) {
			return false;
		}
	}

	/** "The Frozen Throne · Graphics: Classic · HD · DE". */
	public static String edition(final GameSetup.Found found, final Texts texts) {
		final StringBuilder line = new StringBuilder(texts.get(
				found.edition.equals(DataManifest.EDITION_ROC) ? "setup_edition_roc" : "setup_edition_tft"));
		final List<String> graphics = found.graphicsNames();
		if (!graphics.isEmpty()) {
			line.append(" · ").append(texts.get("setup_graphics", String.join(" · ", graphics)));
		}
		return line.toString();
	}

	/** "34 GB · Internal storage › Games › Warcraft III": the size and where the player's folder is. */
	public static String sizeAndPlace(final GameSetup.Found found, final String place) {
		return LauncherStrings.size(found.sizeBytes()) + " · " + place;
	}

	/** The lines of the info card of a found game. */
	public static List<String> card(final GameSetup.Found found, final String place, final Texts texts) {
		final List<String> lines = new ArrayList<>();
		lines.add(name(found, texts));
		lines.add(edition(found, texts));
		lines.add(sizeAndPlace(found, place));
		return lines;
	}

	/** One problem as a sentence for the player. */
	public static String problem(final GameSetup.Problem problem, final Texts texts) {
		switch (problem.issue) {
		case TFT_REQUIRED:
			return texts.get("setup_tft_line");
		case NOT_DOWNLOADED:
			return texts.get(LauncherText.counted("setup_problem_not_downloaded", problem.count), problem.count);
		case REQUIRED_MISSING:
			return texts.get("setup_problem_required_missing");
		case INCOMPLETE:
			return texts.get("setup_problem_incomplete", problem.message);
		case UNSUPPORTED_VERSION:
			return texts.get("setup_problem_unsupported");
		case HASH_MISMATCH:
			return texts.get(LauncherText.counted("setup_problem_damaged", problem.count), problem.count);
		case UNREADABLE_FILES:
			return texts.get(LauncherText.counted("setup_problem_unreadable", problem.count), problem.count);
		case INACTIVE_BUILD:
			return texts.get("setup_problem_inactive");
		default:
			return texts.get("setup_problem_other");
		}
	}

	/** The title of a window that refuses a game: the Frozen Throne one, or the general one. */
	public static String blockedTitle(final GameSetup.Found found, final Texts texts) {
		return texts.get(found != null && found.tftRequired() ? "setup_tft_title" : "setup_blocked_title");
	}

	/** The lines under the title of a window that refuses a game: only the blocking problems. */
	public static List<String> blockedLines(final List<GameSetup.Problem> problems, final Texts texts) {
		final List<String> lines = new ArrayList<>();
		for (final GameSetup.Problem problem : problems) {
			if (problem.blocking) {
				lines.add(problem(problem, texts));
			}
		}
		return lines;
	}

	/** The English name of the game kind for logs. */
	static String kindLog(final GameSetup.Found found) {
		return found.kind.toUpperCase(Locale.ROOT) + " " + found.gameVersion;
	}
}
