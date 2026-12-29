package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.units.DataTable;

/** The texts that send the player to a tab or a button call it by the name it has, in every language. */
class NamedPlacesTest {
	private static final File RESOURCES = new File("../android/res");

	@AfterEach
	void ownWordsAgain() {
		LauncherText.use((LauncherText.Source) null);
	}

	private static LauncherStrings strings(final File folder) throws IOException {
		try (FileInputStream english = new FileInputStream(new File(RESOURCES, "values/strings.xml"));
				FileInputStream in = new FileInputStream(new File(folder, "strings.xml"))) {
			final LauncherStrings texts = new LauncherStrings(english);
			texts.overlay(in);
			return texts;
		}
	}

	private static void names(final String language, final String text, final String... places) {
		for (final String place : places) {
			assertTrue(text.contains(place), language + " does not name " + place + ": " + text);
		}
		assertTrue(!text.contains("%"), language + ": " + text);
	}

	@Test
	void everyTextNamesTheTabsAndButtonsAsTheyAreLabelled() throws IOException {
		int languages = 0;
		for (final File folder : RESOURCES.listFiles()) {
			if (!folder.getName().startsWith("values") || !new File(folder, "strings.xml").isFile()) {
				continue;
			}
			final String language = folder.getName();
			final LauncherStrings s = strings(folder);
			LauncherText.use(s);
			final String tab = s.get(LauncherOptions.Tab.DEV.label);
			final String report = s.get("options_report");
			final String data = s.get("options_group_game_data");
			final String change = s.get("options_change").replace("…", "");
			names(language, NamedPlaces.sessionLogNotice("|cffffffffThe|r Options"), "The Options › " + tab, report);
			names(language, NamedPlaces.sessionLogQuestion("Mark It"), report, "Mark It");
			final String allow = s.get("data_folder_allow");
			names(language, s.get("data_folder_pick_downloads_all_files", "Let Me In"), "Let Me In");
			names(language, s.get("data_folder_storage_denied", allow), allow);
			names(language, NamedPlaces.gameFilesNotFound("The Options"), "The Options", tab, data, change);
			names(language, NamedPlaces.gameNotStarted(), tab, data);
			names(language, NamedPlaces.needsReforged(), data);
			names(language, NamedPlaces.needsHdGraphics(), data);
			languages++;
		}
		assertEquals(12, languages);
	}

	@Test
	void aFailedStartSaysWhatToDoAboveTheTechnicalLine() throws IOException {
		LauncherText.use(strings(new File(RESOURCES, "values")));
		final GameResult failed = new GameResult();
		failed.result = "error";
		failed.map = "Maps/a.w3x";
		failed.reason = "NullPointerException";
		assertEquals(NamedPlaces.gameNotStarted() + "\n\nMaps/a.w3x\nNullPointerException",
				NamedPlaces.failedStart(failed, "Options"));
		failed.reason = "NoSuchFileException: Data/data/data.003";
		assertEquals(NamedPlaces.gameFilesNotFound("Options") + "\n\nMaps/a.w3x\nNoSuchFileException: Data/data/data.003",
				NamedPlaces.failedStart(failed, "Options"));
		failed.reason = null;
		failed.issue = MapIssue.MISSING;
		assertTrue(NamedPlaces.failedStart(failed, "Options").startsWith(NamedPlaces.gameFilesNotFound("Options")));
		failed.issue = MapIssue.NO_SINGLE_PLAYER;
		assertNull(NamedPlaces.failedStart(failed, "Options"));
	}

	@Test
	void theMenuButtonIsNamedAsTheGameShowsIt() {
		final Map<String, String> strings = new HashMap<>();
		strings.put("SMASH_CAPTURE_A_BUG", "Capture a Bug!");
		strings.put("SMASH_CAPTURE_A_BUG_ESES", "|cffffffffCapturar|r");
		final DataTable ini = new DataTable(null);
		try {
			assertEquals("Capture a Bug!", NamedPlaces.captureButton(strings::getOrDefault));
			GameLanguage.apply(ini, "esES");
			GameLanguage.useInGame(ini);
			assertEquals("Capturar", NamedPlaces.captureButton(strings::getOrDefault));
			GameLanguage.apply(ini, "deDE");
			GameLanguage.useInGame(ini);
			assertEquals("Capture a Bug!", NamedPlaces.captureButton(strings::getOrDefault));
			assertEquals("Capture a Bug", NamedPlaces.captureButton((key, own) -> own));
		}
		finally {
			GameLanguage.useInGame(new DataTable(null));
		}
	}

	@Test
	void aRenamedTabIsNamedAnew() throws IOException {
		final LauncherStrings english = strings(new File(RESOURCES, "values"));
		LauncherText.use((name, arguments) -> name.equals("options_dev") ? "Workshop" : english.get(name, arguments));
		assertTrue(NamedPlaces.sessionLogNotice("Options").contains("Options › Workshop."));
		assertTrue(NamedPlaces.gameNotStarted().contains("Workshop"));
	}
}
