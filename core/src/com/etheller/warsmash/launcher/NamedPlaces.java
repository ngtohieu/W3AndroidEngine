package com.etheller.warsmash.launcher;

import java.util.Locale;
import java.util.function.BinaryOperator;

import com.etheller.warsmash.datasources.GameLanguage;

/**
 * The launcher's texts that send the player to a tab, a group or a button. Each takes the names from the texts those have
 * themselves, so that it still leads there when one is renamed or translated otherwise.
 */
public final class NamedPlaces {
	private static final String CAPTURE_KEY = "SMASH_CAPTURE_A_BUG";

	private NamedPlaces() {
	}

	/** @param options the rail's Options entry as it is shown, which the game data may word */
	public static String sessionLogNotice(final String options) {
		return LauncherText.get("session_logs_notice_line", LauncherText.get("options_report"), GlueText.plain(options),
				tab());
	}

	/** @param captureButton the button of the game's menu, see {@link #captureButton} */
	public static String sessionLogQuestion(final String captureButton) {
		return LauncherText.get("session_logs_line", LauncherText.get("options_report"), captureButton);
	}

	/**
	 * The label of Capture a Bug in the game's menu: the engine's string list words it for the game's language or in
	 * English, as the menu itself reads it.
	 *
	 * @param strings the game data's string for a key, or the given text when it has none
	 */
	public static String captureButton(final BinaryOperator<String> strings) {
		final String english = strings.apply(CAPTURE_KEY, "Capture a Bug");
		return GlueText.plain(strings.apply(CAPTURE_KEY + "_" + GameLanguage.ofOwnWords().toUpperCase(Locale.ROOT), english));
	}

	/** @param options the rail's Options entry as it is shown, which the game data may word */
	public static String gameFilesNotFound(final String options) {
		return LauncherText.get("game_not_started_data", GlueText.plain(options), tab(), gameData(),
				LauncherText.get("options_change").replace("…", ""));
	}

	public static String gameNotStarted() {
		return LauncherText.get("game_not_started_plain", tab(), gameData());
	}

	/**
	 * What a game that did not start is told with, beside the button of the bug report: what to do in plain words, and
	 * the technical line below it. Null for a map the engine refuses, whose own text says all there is to do.
	 *
	 * @param options the rail's Options entry as it is shown, which the game data may word
	 */
	public static String failedStart(final GameResult failed, final String options) {
		if ((failed.issue != MapIssue.NONE) && (failed.issue != MapIssue.MISSING)) {
			return null;
		}
		return (failed.dataFilesProblem() ? gameFilesNotFound(options) : gameNotStarted()) + "\n\n" + failed.failureText();
	}

	public static String needsReforged() {
		return LauncherText.get("options_reforged_locked_note", gameData());
	}

	public static String needsHdGraphics() {
		return LauncherText.get("options_graphics_locked_note", gameData());
	}

	private static String tab() {
		return LauncherText.get(LauncherOptions.Tab.DEV.label);
	}

	private static String gameData() {
		return LauncherText.get("options_group_game_data");
	}
}
