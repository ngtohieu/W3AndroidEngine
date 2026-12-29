package com.etheller.warsmash.launcher;

import java.util.List;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.launcher.SetupWindow.Act;
import com.etheller.warsmash.launcher.SetupWindow.Art;
import com.etheller.warsmash.launcher.SetupWindow.Row;

/**
 * The windows of the game import, for both launchers: what each state of {@link GameSetup} and {@link GameImport}
 * says and which buttons it has. The first start has no game data to take art from, so the windows that come before a
 * game is found are plain there; a Cancel is added only where something is installed to go back to.
 */
public final class SetupWindows {
	/** What the launcher knows of the build beside the flow itself. */
	public static final class ImportState {
		/** The player asked to delete the originals and is asked once more. */
		public volatile boolean askingDelete;
		/** The archives of the original game and their size, which the Done window offers to delete. */
		public volatile int originalsCount;
		public volatile long originalsBytes;
		/** Bytes freed by deleting the originals, or -1 while they are kept. */
		public volatile long freedBytes = -1;
		/** The bar of the stages of a build that nothing measures, such as reading the game's files to plan it. */
		public final SetupClock clock = new SetupClock();
	}

	private SetupWindows() {
	}

	/** The search of the device, or the look at the folder the player chose, with the part of it done, 0 to 1. */
	public static SetupWindow searching(final GameSetupText.Texts texts, final boolean installed,
			final double fraction) {
		final SetupWindow window = new SetupWindow(texts.get("setup_title"), Art.INSTALLED)
				.step(texts.get("setup_step_looking"), fraction, percent(fraction, texts))
				.line(Row.DETAIL, texts.get("setup_searching_line"));
		if (installed) {
			window.end(Act.CANCEL, texts.get("data_folder_import_cancel"));
		}
		return window;
	}

	/** Nothing was found yet: the player chooses the folder. */
	public static SetupWindow absent(final GameSetupText.Texts texts, final boolean installed) {
		final SetupWindow window = new SetupWindow(texts.get("setup_absent_title"), Art.INSTALLED).icon()
				.line(Row.TEXT, texts.get("setup_absent_line"));
		if (installed) {
			window.left(Act.CANCEL, texts.get("data_folder_import_cancel"));
		}
		return window.right(Act.CHOOSE_FOLDER, texts.get("setup_choose_folder"));
	}

	/** The folder the player chose holds no game files. */
	public static SetupWindow noFiles(final GameSetupText.Texts texts, final String place) {
		return new SetupWindow(texts.get("setup_not_found_title"), Art.INSTALLED).icon()
				.line(Row.TEXT, texts.get("setup_no_files_line", place))
				.left(Act.CANCEL, texts.get("data_folder_import_cancel"))
				.right(Act.CHOOSE_FOLDER, texts.get("setup_choose_other"));
	}

	/** The folder holds a game the packer could not read. */
	public static SetupWindow unreadable(final GameSetupText.Texts texts) {
		return new SetupWindow(texts.get("setup_unreadable_title"), Art.INSTALLED).icon()
				.line(Row.TEXT, texts.get("setup_unreadable_line"))
				.left(Act.CANCEL, texts.get("data_folder_import_cancel"))
				.right(Act.CHOOSE_FOLDER, texts.get("setup_choose_other"));
	}

	/** Why the chosen folder could not be looked at or used. */
	public static SetupWindow failed(final GameSetup setup, final String place, final GameSetupText.Texts texts) {
		switch (setup.failure()) {
		case NOT_A_GAME:
			return noFiles(texts, place);
		case TARGET_BUSY:
		case WRITE_FAILED:
			return new SetupWindow(texts.get("import_failed_title"), Art.INSTALLED).icon()
					.line(Row.TEXT, failure(setup.failure(), texts))
					.left(Act.CANCEL, texts.get("data_folder_import_cancel"))
					.right(Act.CHOOSE_FOLDER, texts.get("setup_choose_other"));
		default:
			return unreadable(texts);
		}
	}

	/** A game that cannot be used: an old game without The Frozen Throne, or files it cannot run without. */
	public static SetupWindow blocked(final GameSetup.Found found, final List<GameSetup.Problem> problems,
			final GameSetupText.Texts texts) {
		final SetupWindow window = new SetupWindow(GameSetupText.blockedTitle(found, texts), Art.INSTALLED).icon();
		window.line(Row.TEXT, String.join(" ", GameSetupText.blockedLines(problems, texts)));
		return window.left(Act.CANCEL, texts.get("data_folder_import_cancel"))
				.right(Act.CHOOSE_FOLDER, texts.get("setup_choose_other"));
	}

	/** An old game without The Frozen Throne, as the import flow reports it. */
	public static SetupWindow tftRequired(final GameSetupText.Texts texts) {
		return new SetupWindow(texts.get("setup_tft_title"), Art.INSTALLED).icon()
				.line(Row.TEXT, texts.get("setup_tft_line"))
				.left(Act.CANCEL, texts.get("data_folder_import_cancel"))
				.right(Act.CHOOSE_FOLDER, texts.get("setup_choose_other"));
	}

	/** The game found: what it is, and the one step it takes. */
	public static SetupWindow found(final GameSetup.Found found, final String place,
			final GameSetupText.Texts texts) {
		final SetupWindow window = new SetupWindow(texts.get("setup_title"), Art.FOUND);
		final List<String> card = GameSetupText.card(found, place, texts);
		window.game(card.get(0)).step(texts.get("setup_step_looking"), 1, percent(1, texts))
				.line(Row.DETAIL, card.get(1)).line(Row.DETAIL, card.get(2));
		window.link(Act.ANOTHER_FOLDER, texts.get("setup_another"));
		if (found.needsImport()) {
			return window.right(Act.IMPORT, texts.get("setup_import"));
		}
		return window.right(Act.CONTINUE, texts.get("setup_continue"), texts.get("setup_continue_tip"));
	}

	/** A CASC game is checked; nothing is copied. The check with its part done, 0 to 1. */
	public static SetupWindow checking(final GameSetup.Found found, final GameSetupText.Texts texts,
			final double fraction) {
		final SetupWindow window = new SetupWindow(texts.get("setup_title"), Art.FOUND);
		if (found != null) {
			window.game(GameSetupText.name(found, texts));
		}
		window.step(texts.get("setup_step_looking"), 1, percent(1, texts)).step(texts.get("setup_step_check"),
				fraction, percent(fraction, texts));
		return window.end(Act.CANCEL, texts.get("data_folder_import_cancel"));
	}

	/** "46 %" for a part done, 0 to 1. */
	public static String percent(final double fraction, final GameSetupText.Texts texts) {
		return texts.get("import_percent", (int) Math.round(Math.max(0, Math.min(1, fraction)) * 100));
	}

	/** The pointer of an earlier setup says the game is gone, or its files cannot be read. */
	public static SetupWindow moved(final GameSetupText.Texts texts, final boolean broken) {
		return new SetupWindow(texts.get(broken ? "setup_broken_title" : "setup_moved_title"), Art.INSTALLED).icon()
				.line(Row.TEXT, texts.get(broken ? "setup_broken_line" : "setup_moved_line"))
				.right(Act.CHOOSE_FOLDER, texts.get("setup_choose_other"));
	}

	/** "Warcraft III 1.27.1 · Español"; a game that names no version is shown by its edition. */
	public static String source(final GameImport.Plan plan, final GameSetupText.Texts texts) {
		final String version = (plan != null) && plan.versionKnown() ? shortVersion(plan.gameVersion)
				: (plan == null) || (plan.edition.isEmpty() && !"mpq".equals(plan.kind)) ? "?"
				: texts.get(DataManifest.EDITION_ROC.equals(plan.edition) ? "setup_edition_roc" : "setup_edition_tft");
		final String language = (plan == null) || plan.locale.isEmpty() ? "?" : GameLanguage.displayName(plan.locale);
		return texts.get("import_source", version, language);
	}

	private static String shortVersion(final String version) {
		final String[] parts = version.split("\\.");
		return parts.length >= 3 ? parts[0] + "." + parts[1] + "." + parts[2] : version;
	}

	/** "40 s", "3 min" or "1 h 15 min". */
	public static String duration(final long seconds, final GameSetupText.Texts texts) {
		if (seconds < 60) {
			return texts.get("import_seconds", (int) Math.max(1, seconds));
		}
		final int minutes = (int) ((seconds + 59) / 60);
		if (minutes < 60) {
			return texts.get("import_minutes", minutes);
		}
		final String hours = texts.get("profile_hours", minutes / 60);
		return (minutes % 60) == 0 ? hours : hours + " " + texts.get("import_minutes", minutes % 60);
	}

	/** The window of a game data build, or null while there is nothing to show (idle, or stopped by the player). */
	public static SetupWindow importing(final GameImport flow, final ImportState state,
			final GameSetupText.Texts texts) {
		final GameImport.Plan plan = flow.plan();
		if (flow.phase() != GameImport.Phase.PLANNING) {
			state.clock.reset();
		}
		switch (flow.phase()) {
		case PLANNING: {
			final double fraction = state.clock.fraction("plan", -1, 0.9, 6);
			return new SetupWindow(texts.get("setup_title"), Art.FOUND)
					.step(texts.get("setup_step_looking"), 1, percent(1, texts))
					.step(texts.get("import_notification_title"), fraction, percent(fraction, texts))
					.end(Act.CANCEL, texts.get("data_folder_import_cancel"));
		}
		case PLANNED:
			if (plan.continues()) {
				return new SetupWindow(texts.get("import_stopped_title"), Art.FOUND)
						.line(Row.NAME, source(plan, texts))
						.line(Row.TEXT, texts.get("import_kept_line", plan.doneFiles, plan.files))
						.left(Act.START_OVER, texts.get("import_start_over"))
						.right(Act.RESUME, texts.get("import_continue"));
			}
			if (!flow.spaceOk()) {
				return noSpace(flow, texts);
			}
			if (flow.workers() == 0) {
				return error(texts.get("import_memory_low", LauncherStrings.size(flow.freeMemoryBytes())), texts);
			}
			// The build starts by itself; this is the frame before it does.
			return running(flow, plan, texts, false);
		case RUNNING:
			return running(flow, plan, texts, false);
		case PAUSED:
			return running(flow, plan, texts, true);
		case COMMITTING:
			final double processing = state.clock.fraction("commit", -1, 0.9, 4);
			return new SetupWindow(texts.get("setup_title"), Art.FOUND).game(source(plan, texts))
					.step(texts.get("setup_step_looking"), 1, percent(1, texts))
					.step(texts.get("import_notification_title"), 1, percent(1, texts))
					.step(texts.get("import_committing"), processing, percent(processing, texts))
					.notes(texts.get("import_almost_done"), "");
		case DONE:
			return done(plan, state, texts);
		case FAILED:
			return failed(flow, texts);
		default:
			return null;
		}
	}

	private static SetupWindow running(final GameImport flow, final GameImport.Plan plan,
			final GameSetupText.Texts texts, final boolean paused) {
		final GameImport.Progress progress = flow.progress();
		final double fraction = progress == null ? 0 : Math.max(0, Math.min(1, progress.fraction));
		final int files = progress == null ? 0 : Math.min(progress.files, plan.files);
		final long bytes = progress == null ? 0 : Math.min(progress.bytes, plan.bytes);
		final SetupWindow window = new SetupWindow(texts.get("setup_title"), Art.FOUND).game(source(plan, texts))
				.step(texts.get("setup_step_looking"), 1, percent(1, texts));
		if (paused) {
			window.line(Row.STATUS, texts.get(
					flow.pause() == GameImport.Pause.LOW_BATTERY ? "import_paused_battery" : "import_paused_hot"));
		}
		window.step(texts.get("import_notification_title"), fraction, percent(fraction, texts));
		window.notes(texts.get("import_files", files, plan.files, LauncherStrings.size(bytes),
				LauncherStrings.size(plan.bytes)),
				paused || (progress == null) ? "" : texts.get("import_left", duration(flow.remainingSeconds(), texts)));
		return window.end(Act.CANCEL, texts.get("data_folder_import_cancel"));
	}

	private static SetupWindow noSpace(final GameImport flow, final GameSetupText.Texts texts) {
		final long needed = flow.plan().neededBytes;
		final long free = flow.freeBytes();
		return noSpace(needed, free, texts);
	}

	private static SetupWindow noSpace(final long needed, final long free, final GameSetupText.Texts texts) {
		return new SetupWindow(texts.get("import_no_space_title"), Art.FOUND).icon()
				.line(Row.TEXT, texts.get("import_no_space_line", LauncherStrings.size(needed),
						LauncherStrings.size(free), LauncherStrings.size(Math.max(0, needed - free))))
				.left(Act.CANCEL, texts.get("data_folder_import_cancel"))
				.right(Act.RETRY, texts.get("data_folder_retry"));
	}

	private static SetupWindow error(final String text, final GameSetupText.Texts texts) {
		// The mockup has no place for a report; it stands beside Close so that a failed build can always be reported.
		return new SetupWindow(texts.get("import_failed_title"), Art.FOUND).icon().line(Row.TEXT, text)
				.left(Act.CLOSE, texts.get("import_close"))
				.left(Act.REPORT, texts.get("import_report"), texts.get("import_report_tip"))
				.right(Act.RETRY, texts.get("data_folder_retry"));
	}

	private static SetupWindow done(final GameImport.Plan plan, final ImportState state,
			final GameSetupText.Texts texts) {
		if (state.askingDelete && (state.originalsCount > 0)) {
			return new SetupWindow(texts.get("import_originals_title"), Art.FOUND).icon()
					.line(Row.TEXT, texts.get("import_originals_question", state.originalsCount,
							LauncherStrings.size(state.originalsBytes)))
					.left(Act.KEEP_ORIGINALS, texts.get("import_keep"))
					.right(Act.DELETE_ORIGINALS, texts.get("import_delete"));
		}
		final SetupWindow window = new SetupWindow(texts.get("setup_title"), Art.FOUND)
				.game(source(plan, texts) + (plan == null ? "" : " · " + LauncherStrings.size(plan.bytes)))
				.step(texts.get("setup_step_looking"), 1, percent(1, texts))
				.step(texts.get("import_notification_title"), 1, percent(1, texts))
				.step(texts.get("import_committing"), 1, percent(1, texts)).line(Row.STATUS, texts.get("import_done"));
		if (state.freedBytes >= 0) {
			window.line(Row.DETAIL, texts.get("import_originals_deleted", LauncherStrings.size(state.freedBytes)));
		}
		else if (state.originalsCount > 0) {
			window.left(Act.ASK_DELETE_ORIGINALS,
					texts.get("import_originals", LauncherStrings.size(state.originalsBytes)));
		}
		return window.right(Act.PLAY, texts.get("import_play"));
	}

	private static SetupWindow failed(final GameImport flow, final GameSetupText.Texts texts) {
		switch (flow.failure()) {
		case TFT_REQUIRED:
			return tftRequired(texts);
		case NO_SPACE: {
			final GameImport.Plan plan = flow.plan();
			return plan == null ? error(failure(flow, texts), texts)
					: noSpace(plan.neededBytes, flow.freeBytes(), texts);
		}
		default:
			return error(failure(flow, texts), texts);
		}
	}

	/** The sentence of a failed build. */
	public static String failure(final GameImport flow, final GameSetupText.Texts texts) {
		switch (flow.failure()) {
		case BLOCKED: {
			final List<String> reasons = GameSetupText.blockedLines(flow.problems(), texts);
			return reasons.isEmpty() ? texts.get("setup_blocked_title") : String.join(" ", reasons);
		}
		case LOW_MEMORY:
			return texts.get("import_memory_low", LauncherStrings.size(flow.freeMemoryBytes()));
		case READ_FAILED:
			return texts.get("import_fail_read", flow.failedFile());
		default:
			return failure(flow.failure(), texts);
		}
	}

	/** The sentence of a failure that needs nothing beside it. */
	private static String failure(final GameImport.Failure failure, final GameSetupText.Texts texts) {
		switch (failure) {
		case NOT_A_GAME:
			return texts.get("import_fail_not_a_game");
		case INSTALLED_GAME:
			return texts.get("import_fail_installed");
		case TFT_REQUIRED:
			return texts.get("setup_tft_line");
		case NO_CLASSIC_FILES:
			return texts.get("import_fail_no_classic");
		case NO_SPACE:
			return texts.get("import_fail_space");
		case WRITE_FAILED:
			return texts.get("import_fail_write");
		case NO_GAME_DATA:
			return texts.get("import_fail_no_game_data");
		case SOURCE_CHANGED:
			return texts.get("import_fail_changed");
		case TARGET_BUSY:
			return texts.get("import_fail_busy");
		case SOURCE_UNREADABLE:
			return texts.get("import_fail_unreadable");
		default:
			return texts.get("import_fail_io");
		}
	}
}
