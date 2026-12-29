package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** Every way an import can fail is told in the language of the launcher, in a sentence of its own. */
class ImportFailureTextTest {
	private static final File RESOURCES = new File("../android/res");

	/** The texts by language; a language has only its own, so that one it lacks is not taken from the English. */
	private static Map<String, LauncherStrings> languages() throws IOException {
		final Map<String, LauncherStrings> languages = new TreeMap<>();
		for (final File folder : RESOURCES.listFiles()) {
			final File file = new File(folder, "strings.xml");
			if (folder.getName().startsWith("values") && file.isFile()) {
				try (InputStream in = new FileInputStream(file)) {
					languages.put(folder.getName(), new LauncherStrings(in));
				}
			}
		}
		assertEquals(12, languages.size());
		return languages;
	}

	private static GameSetupText.Texts texts(final String language, final LauncherStrings strings) {
		return (name, arguments) -> {
			assertNotEquals(name, strings.get(name), language + " has no text of this name");
			return strings.get(name, arguments);
		};
	}

	private interface Told {
		String by(GameSetupText.Texts texts);
	}

	private static void assertToldInEveryLanguage(final Object failure, final Told told) throws IOException {
		final Map<String, LauncherStrings> languages = languages();
		final String english = told.by(texts("values", languages.get("values")));
		assertFalse(english.isEmpty(), failure.toString());
		for (final Map.Entry<String, LauncherStrings> language : languages.entrySet()) {
			if (!language.getKey().equals("values")) {
				assertNotEquals(english, told.by(texts(language.getKey(), language.getValue())),
						failure + " is told in English in " + language.getKey());
			}
		}
	}

	private static GameImport failed(final GameImport.Failed failure) {
		final GameImport flow = new GameImport(false);
		flow.planning(new File("game"));
		flow.fail(failure);
		return flow;
	}

	private static GameSetup.Problem problem(final GameSetup.Issue issue) {
		return new GameSetup.Problem(issue, true, 3, "Data/data.004");
	}

	@Test
	void theFailuresOfMakingTheGameData() throws IOException {
		final Map<GameImport.Failure, String> english = new EnumMap<>(GameImport.Failure.class);
		final LauncherStrings strings = languages().get("values");
		for (final GameImport.Failure failure : GameImport.Failure.values()) {
			if (failure != GameImport.Failure.NONE) {
				final GameImport flow = failed(new GameImport.Failed(failure, "units/unitdata.slk"));
				assertToldInEveryLanguage(failure, texts -> SetupWindows.failure(flow, texts));
				english.put(failure, SetupWindows.failure(flow, texts("values", strings)));
			}
		}
		assertEquals(english.size(), new HashSet<>(english.values()).size(), english.toString());
	}

	@Test
	void aRefusedGameSaysWhatIsWrongWithIt() throws IOException {
		for (final GameSetup.Issue issue : GameSetup.Issue.values()) {
			assertToldInEveryLanguage(issue, texts -> GameSetupText.problem(problem(issue), texts));
			final GameImport flow = failed(new GameImport.Failed(GameImport.Failure.BLOCKED,
					Collections.singletonList(problem(issue)), "blocked"));
			final GameSetupText.Texts english = texts("values", languages().get("values"));
			assertEquals(GameSetupText.problem(problem(issue), english), SetupWindows.failure(flow, english));
		}
	}

	@Test
	void theFailuresOfUsingAGameWhereItIs() throws Exception {
		for (final GameImport.Failure failure : new GameImport.Failure[] { GameImport.Failure.NOT_A_GAME,
				GameImport.Failure.SOURCE_UNREADABLE, GameImport.Failure.TARGET_BUSY, GameImport.Failure.WRITE_FAILED }) {
			final GameSetup setup = new GameSetup(new GameSetup.Backend() {
				@Override
				public GameSetup.Found inspect(final File folder) throws GameSetup.Failed {
					throw new GameSetup.Failed(failure, "", null);
				}

				@Override
				public java.util.List<GameSetup.Problem> check(final File folder, final File target) {
					return null;
				}

				@Override
				public java.util.List<GameSetup.Problem> checkAgain(final File target) {
					return null;
				}
			});
			setup.inspect(new File("game"));
			for (int i = 0; (i < 1000) && (setup.phase() != GameSetup.Phase.FAILED); i++) {
				Thread.sleep(5);
			}
			assertEquals(failure, setup.failure());
			assertToldInEveryLanguage(failure, texts -> text(SetupWindows.failed(setup, "D:/game", texts)));
		}
	}

	private static String text(final SetupWindow window) {
		final StringBuilder text = new StringBuilder();
		for (final SetupWindow.Line line : window.lines()) {
			text.append(line.text).append('\n');
		}
		return text.toString();
	}

	@Test
	void theFailuresOfAPickedMapAndCampaign() throws IOException {
		for (final CustomContent.Problem problem : CustomContent.Problem.values()) {
			assertToldInEveryLanguage(problem, texts -> texts.get(problem.mapText, "Map.w3x"));
			assertToldInEveryLanguage(problem, texts -> texts.get(problem.campaignText, "Campaign.w3n"));
		}
		assertToldInEveryLanguage("no space", texts -> texts.get("game_import_no_space", "Map.w3x", "2 MB", "1 MB"));
		assertToldInEveryLanguage("no space", texts -> texts.get("game_import_no_space_unknown", "Map.w3x", "1 MB"));
	}

	/** Only the Android launcher takes packages; its page words them. */
	@Test
	void theFailuresOfAPackage() throws IOException {
		final String page = new String(Files.readAllBytes(
				new File("../android/src/com/etheller/warsmash/android/DataFolderActivity.java").toPath()),
				StandardCharsets.UTF_8);
		final int start = page.indexOf("String problemText(final String name, final DataPackage.ImportException");
		assertTrue(start > 0);
		final String words = page.substring(start, page.indexOf("\n	}", start));
		for (final DataPackage.Problem problem : DataPackage.Problem.values()) {
			// what is no zip is the case of the default
			assertEquals(problem != DataPackage.Problem.NOT_ZIP, words.contains("case " + problem + ":"), problem.name());
		}
		final Set<String> names = new HashSet<>();
		final Matcher name = Pattern.compile("R\\.string\\.(\\w+)").matcher(words);
		while (name.find()) {
			names.add(name.group(1));
		}
		assertTrue(names.size() >= DataPackage.Problem.values().length, names.toString());
		for (final String text : names) {
			assertToldInEveryLanguage(text, texts -> texts.get(text, "data.zip", "units/unitdata.slk"));
		}
	}
}
