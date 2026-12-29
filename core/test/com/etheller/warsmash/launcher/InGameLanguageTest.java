package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.launcher.lan.LanText;
import com.etheller.warsmash.testing.OwnWords;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;

/** What a game shows is in the language of its data, what a launcher shows in the launcher's. */
class InGameLanguageTest {
	@TempDir
	File temp;

	@BeforeEach
	void words() {
		LauncherText.useLanguages(OwnWords::of);
	}

	@AfterEach
	void back() {
		LauncherText.useLanguages(null);
		LauncherText.use((LauncherText.Source) null);
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
		GameLanguage.noteWords("");
		GameLanguage.useInGame(new DataTable(StringBundle.EMPTY));
	}

	private static void launcher(final String language) {
		LauncherLanguage.use(language);
		LauncherText.use(OwnWords.of(language));
	}

	/** @param language what the folder's config.txt names, null for a folder that does not say */
	private DataTable data(final String name, final String language) throws IOException {
		final File folder = new File(this.temp, name);
		folder.mkdirs();
		if (language != null) {
			Files.write(new File(folder, "config.txt").toPath(),
					("LANGID='" + language + "'\n").getBytes(StandardCharsets.UTF_8));
		}
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		final Element sources = new Element("DataSources", ini);
		sources.setField("Type00", "Folder");
		sources.setField("Path00", folder.getPath());
		ini.put("DataSources", sources);
		return ini;
	}

	private static void shows(final String launcher, final String game) {
		for (final String name : new String[] { "options_goldmine_counter", "map_issue_missing", "options_arena_open" }) {
			assertEquals(OwnWords.of(launcher).get(name), LauncherText.get(name));
			assertEquals(OwnWords.of(game).get(name), LauncherText.inGame(name));
		}
		assertEquals(OwnWords.of(launcher).get("lan_waiting_for_players"), LanText.waitingForPlayers());
		assertEquals(OwnWords.of(game).get("lan_line_left", "Ann"), LanText.leftLine("Ann"));
	}

	@Test
	void theDataChoosesTheLanguageOfTheGameAndNotTheLauncher() throws IOException {
		assertNotEquals(OwnWords.of("ruRU").get("options_arena_open"), OwnWords.of("enUS").get("options_arena_open"));
		final DataTable english = data("english", "enUS");
		final DataTable russian = data("russian", "ruRU");
		launcher("ruRU");
		GameLanguage.useInGame(english);
		shows("ruRU", "enUS");
		launcher("enUS");
		GameLanguage.useInGame(russian);
		shows("enUS", "ruRU");
		// other data is picked while the launcher runs
		GameLanguage.useInGame(english);
		shows("enUS", "enUS");
		// the launcher has no Japanese
		GameLanguage.useInGame(data("japanese", "jaJP"));
		launcher("ruRU");
		shows("ruRU", "enUS");
	}

	private static String wordsOf(final String language) {
		final LauncherText.Source data = OwnWords.of(language);
		return WordsLanguage.of(key -> {
			final String text = data.get("glue_" + key.toLowerCase(java.util.Locale.ROOT));
			return "|cffffffff" + text.substring(0, 1) + "|r" + text.substring(1);
		});
	}

	@Test
	void dataThatNamesNoLanguageIsKnownByItsWords() throws IOException {
		for (final String language : LauncherLanguage.codes()) {
			assertEquals(language, wordsOf(language));
		}
		assertEquals("", WordsLanguage.of(key -> key));
		launcher("ruRU");
		GameLanguage.useInGame(data("silent", null));
		shows("ruRU", "enUS");
		GameLanguage.noteWords(wordsOf("deDE"));
		shows("ruRU", "deDE");
		// data that names it is not asked for its words
		GameLanguage.useInGame(data("english", "enUS"));
		shows("ruRU", "enUS");
	}

	/** A line added to a game's interface with the launcher's words would be in the launcher's language again. */
	@Test
	void nothingAGameDrawsAsksForTheLaunchersLanguage() throws IOException {
		final List<String> wrong = new ArrayList<>();
		for (final String folder : new String[] { "viewer5", "lan", "parsers", "movie" }) {
			try (Stream<Path> files = Files.walk(new File("src/com/etheller/warsmash/" + folder).toPath())) {
				for (final Path file : files.filter(path -> path.toString().endsWith(".java"))
						.collect(Collectors.toList())) {
					for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
						// what the menu hands to the launcher that asked for the game
						if ((line.contains("LauncherText.get(") && !line.contains("OUT_OF_MEMORY"))
								|| line.contains("LanText.waitingForPlayers(") || line.contains("LanText.rejoining(")) {
							wrong.add(file.getFileName() + ": " + line.trim());
						}
					}
				}
			}
		}
		assertEquals(List.of(), wrong);
	}
}
