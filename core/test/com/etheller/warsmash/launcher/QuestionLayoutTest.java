package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Every question window of the launchers shows its whole text, in every language and on the smallest boards. */
class QuestionLayoutTest {
	private static final File RESOURCES = new File("../android/res");
	private static final float LINE_HEIGHT = 1.3f;

	/** Letters a little wider than the ones of the game's font, wrapped at spaces, or anywhere in Chinese. */
	static final QuestionLayout.Measure MEASURE = new QuestionLayout.Measure() {
		@Override
		public float height(final String text, final float width, final float size) {
			int lines = 0;
			for (final String paragraph : text.split("\n", -1)) {
				float used = 0;
				lines++;
				for (final String word : paragraph.split("(?<= )|(?<=[\\u3000-\\u9fff\\uff00-\\uffef])")) {
					final float wide = width(word, size);
					if ((used > 0) && ((used + wide) > width)) {
						lines++;
						used = 0;
					}
					for (used += wide; used > width; used -= width) {
						lines++;
					}
				}
			}
			return lines * size * LINE_HEIGHT;
		}

		@Override
		public float width(final String text, final float size) {
			float wide = 0;
			for (int i = 0; i < text.length(); i++) {
				wide += text.charAt(i) >= 0x1100 ? size : size * 0.56f;
			}
			return wide;
		}
	};

	private static Map<String, LauncherStrings> languages() throws IOException {
		final Map<String, LauncherStrings> found = new LinkedHashMap<>();
		for (final File folder : RESOURCES.listFiles()) {
			final File strings = new File(folder, "strings.xml");
			if (!folder.getName().startsWith("values") || !strings.isFile()) {
				continue;
			}
			try (FileInputStream english = new FileInputStream(new File(RESOURCES, "values/strings.xml"));
					FileInputStream in = new FileInputStream(strings)) {
				final LauncherStrings texts = new LauncherStrings(english);
				texts.overlay(in);
				found.put(folder.getName(), texts);
			}
		}
		assertEquals(12, found.size());
		return found;
	}

	private static List<LauncherBoard> boards() {
		final List<LauncherBoard> boards = new ArrayList<>();
		boards.add(LauncherBoard.device(2960, 1848));
		boards.add(LauncherBoard.device(2400, 1080));
		boards.add(LauncherBoard.device(1280, 720));
		for (int percent = LauncherBoard.UI_MIN; percent <= LauncherBoard.UI_MAX; percent += 5) {
			boards.add(LauncherBoard.window(1920, 1080, percent));
			boards.add(LauncherBoard.window(800, 600, percent));
			boards.add(LauncherBoard.window(640, 900, percent));
			boards.add(LauncherBoard.window(1600, 500, percent));
		}
		return boards;
	}

	/** The title, the explanation and the button texts of the launchers' longer questions. */
	private static List<String[]> questions(final LauncherStrings s) {
		final List<String[]> questions = new ArrayList<>();
		final String map = "Way of the Northern Watchtowers and the Seven Rivers v1.32b";
		final String no = s.get("game_no");
		final String yes = s.get("game_yes");
		final String confirm = s.get("glue_replay_confirm");
		questions.add(new String[] { confirm, s.get("replay_other_version"), no, yes });
		questions.add(new String[] { confirm,
			s.get("replay_unplayable", map + " – " + s.get("map_issue_missing")), no, yes });
		questions.add(new String[] { confirm, s.get("replay_unplayable",
				"the map Maps\\Downloads\\" + map + ".w3x is not the one the game was played on"), no, yes });
		questions.add(new String[] { s.get("replay_delete", map), "", no, yes });
		questions.add(new String[] { s.get("game_delete_save", map), "", no, yes });
		questions.add(new String[] { s.get("replay_overwrite"), "", no, yes });
		questions.add(new String[] { s.get("game_import_replace_question", map), "", no, yes });
		questions.add(new String[] { s.get("backup_ask_dated", "2 de noviembre de 2026, 12:34"), s.get("backup_ask_line"), no,
			yes });
		questions.add(new String[] { s.get("backup_not_restored"), s.get("backup_not_now"), s.get("game_ok") });
		questions.add(new String[] { s.get("session_logs_title"), NamedPlaces.sessionLogQuestion("Capturar un error"),
			s.get("crash_logs_cancel"), s.get("crash_logs_turn_on") });
		questions.add(new String[] { s.get("session_logs_notice_title"), NamedPlaces.sessionLogNotice(s.get("glue_key_options")),
			s.get("game_ok") });
		questions.add(new String[] { s.get("unlock_title"), s.get("unlock_line"), s.get("unlock_cancel"),
			s.get("unlock_turn_on") });
		questions.add(new String[] { s.get("mapdl_disclaimer_title"), s.get("mapdl_disclaimer_text"),
			s.get("mapdl_decline"), s.get("mapdl_agree_wait", 5) });
		questions.add(new String[] { s.get("mapdl_disclaimer2_title"), s.get("mapdl_disclaimer2_text"),
			s.get("mapdl_decline"), s.get("mapdl_agree_wait", 5) });
		questions.add(new String[] { s.get("update_title"), s.get("update_offer_desktop", "v0.6.40", "0.6.29"),
			s.get("update_github"), s.get("update_later"), s.get("update_skip") });
		questions.add(new String[] { s.get("options_report"),
			s.get("options_report_done", "Download/Warsmash/warsmash-report-2026-01-01-120000.zip", "12.3 MB") + "\n"
					+ s.get("options_report_left_out", map + ".w3x (120 MB); " + map + ".sav (35 MB)"),
			s.get("options_report_ok"), s.get("options_report_copy"), s.get("options_report_share") });
		questions.add(new String[] { s.get("game_not_started"),
			NamedPlaces.gameFilesNotFound(s.get("glue_key_options")) + "\n\nThe map " + map + " needs a file that is not in the game data",
			s.get("game_ok"), s.get("options_report") });
		final GameResult failed = new GameResult();
		failed.map = "Maps\\Download\\" + map + ".w3x";
		failed.reason = "IllegalStateException: Unable to read the terrain of the map";
		questions.add(new String[] { s.get("game_not_started"),
			NamedPlaces.failedStart(failed, s.get("glue_key_options")), s.get("game_ok"), s.get("options_report") });
		for (final MapIssue issue : MapIssue.values()) {
			if (issue != MapIssue.NONE) {
				questions.add(new String[] { s.get("game_not_started"), s.get(issue.message), s.get("game_ok") });
			}
		}
		questions.add(new String[] { s.get("lan_leave_lobby"), s.get("lan_map_failed_hash"), no,
			s.get("lan_leave_lobby"), s.get("lan_back_to_lobby") });
		return questions;
	}

	@AfterEach
	void ownWordsAgain() {
		LauncherText.use((LauncherText.Source) null);
	}

	@Test
	void noQuestionIsCutInAnyLanguageOnAnyBoard() throws IOException {
		for (final Map.Entry<String, LauncherStrings> language : languages().entrySet()) {
			LauncherText.use(language.getValue());
			for (final LauncherBoard board : boards()) {
				final QuestionLayout.Style[] styles = { QuestionLayout.Style.android(board, false),
					QuestionLayout.Style.android(board, true), QuestionLayout.Style.desktop(board),
					QuestionLayout.Style.desktopNotice(board) };
				for (int i = 0; i < styles.length; i++) {
					for (final String[] question : questions(language.getValue())) {
						final String where = language.getKey() + " style " + i + " board " + board.width + "x"
								+ board.height + ": " + question[0] + " / " + question[1];
						check(styles[i], board, question, where);
					}
				}
			}
		}
	}

	private static void check(final QuestionLayout.Style style, final LauncherBoard board, final String[] question,
			final String where) {
		final String[] buttons = new String[question.length - 2];
		System.arraycopy(question, 2, buttons, 0, buttons.length);
		final QuestionLayout at = QuestionLayout.of(style, MEASURE, question[0], question[1], buttons,
				board.width - 40, board.height - 40);
		assertTrue(at.width <= (board.width - 40), "too wide: " + where);
		assertTrue(at.height <= (board.height - 40), "too high: " + where);
		final float title = MEASURE.height(question[0], at.textW, at.titleSize);
		assertTrue((at.titleY + title) <= at.lineY, "title runs into the text: " + where);
		final float line = question[1].isEmpty() ? 0 : MEASURE.height(question[1], at.textW, at.lineSize);
		assertTrue((Math.max(at.titleY + title, line == 0 ? 0 : at.lineY + line)) <= at.buttonY,
				"text under the buttons: " + where);
		assertTrue(((buttons.length * at.buttonW) + ((buttons.length - 1) * style.buttonGap)
				+ (2 * style.buttonInset)) <= (at.width + 0.1f), "buttons leave the window: " + where);
		for (final String button : buttons) {
			assertTrue(MEASURE.width(button, at.buttonText) <= ((at.buttonW - style.buttonRim) + 0.1f),
					"button cut: " + button + " " + where);
		}
		assertTrue(at.lineSize >= (style.lineSize * 0.7f), "unreadably small: " + where + " " + at.lineSize);
		assertTrue(at.buttonText >= (style.buttonText * 0.7f), "unreadably small button: " + where);
	}

	@Test
	void aShortQuestionKeepsItsSize() {
		final LauncherBoard board = LauncherBoard.device(2960, 1848);
		final QuestionLayout.Style style = QuestionLayout.Style.android(board, false);
		final QuestionLayout at = QuestionLayout.of(style, MEASURE, "Quit?", null, new String[] { "No", "Yes" },
				board.width, board.height);
		assertEquals(1200, at.width);
		assertEquals(620, at.height);
		assertEquals(480, at.buttonW);
		assertEquals(board.title, at.titleSize);
	}
}
