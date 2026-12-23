package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherNumbersTest {
	private static final String RESOURCES = "../android/res/";

	@AfterEach
	void english() {
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
	}

	@Test
	void everyLanguageHasItsOwnSigns() {
		final String[][] written = { { "enUS", "1.9 GB", "1,234,567" }, { "deDE", "1,9 GB", "1.234.567" },
			{ "esES", "1,9 GB", "1.234.567" }, { "esMX", "1.9 GB", "1,234,567" }, { "frFR", "1,9 GB", "1 234 567" },
			{ "itIT", "1,9 GB", "1.234.567" }, { "koKR", "1.9 GB", "1,234,567" }, { "plPL", "1,9 GB", "1 234 567" },
			{ "ptBR", "1,9 GB", "1.234.567" }, { "ruRU", "1,9 GB", "1 234 567" }, { "zhCN", "1.9 GB", "1,234,567" },
			{ "zhTW", "1.9 GB", "1,234,567" } };
		assertEquals(LauncherLanguage.codes().length, written.length);
		for (final String[] language : written) {
			LauncherLanguage.use(language[0]);
			assertEquals(language[1], LauncherStrings.size(1_900_000_000L), language[0]);
			assertEquals(language[2], LauncherNumbers.whole(1_234_567), language[0]);
		}
	}

	@Test
	void wholeNumbersAndSizesWithoutDecimals() {
		assertEquals("0", LauncherNumbers.whole(0));
		assertEquals("999", LauncherNumbers.whole(999));
		assertEquals("-1,000", LauncherNumbers.whole(-1000));
		assertEquals("850 MB", LauncherStrings.size(850_000_000L));
		assertEquals("0.25", LauncherNumbers.decimals(0.25, 2));
	}

	@Test
	void aTimeOverAnHourIsInHours() {
		final GameSetupText.Texts texts = (name, arguments) -> arguments[0]
				+ (name.equals("import_seconds") ? " s" : name.equals("import_minutes") ? " min" : " h");
		assertEquals("40 s", SetupWindows.duration(40, texts));
		assertEquals("59 min", SetupWindows.duration(59 * 60, texts));
		assertEquals("1 h", SetupWindows.duration(3600, texts));
		assertEquals("1 h 15 min", SetupWindows.duration(75 * 60, texts));
		assertEquals("2 h 1 min", SetupWindows.duration(7201, texts));
	}

	/**
	 * Polish and Russian have three forms of a counted word (1, 2 to 4, 5 and up, and again from 21). Their texts avoid
	 * the choice: the number stands apart from the word, except for the units and after "of".
	 */
	@Test
	void polishAndRussianNumbersDoNotGovernAWord() throws Exception {
		final List<String> units = Arrays.asList("ms", "min", "мин", "мс", "godz", "XP", "MB", "МБ", "шт", "dp",
				"gr", "przez", "памятью", "из",
				"игр", "мастерства");
		final Pattern counted = Pattern.compile("(.{0,2})%\\d\\$d (\\p{L}{2,})");
		final List<String> wrong = new ArrayList<>();
		for (final String language : new String[] { "pl", "ru" }) {
			for (final String line : Files.readAllLines(new File(RESOURCES + "values-" + language + "/strings.xml").toPath(),
					StandardCharsets.UTF_8)) {
				final Matcher matcher = counted.matcher(line);
				while (matcher.find()) {
					if (!units.contains(matcher.group(2)) && !matcher.group(1).equals("/ ")) {
						wrong.add(language + ": " + line.trim());
					}
				}
			}
		}
		assertTrue(wrong.isEmpty(), String.join("\n", wrong));
	}

	@Test
	void oneThingHasATextOfItsOwn() throws Exception {
		final String[] english = { "1 file is damaged.", "2 files are damaged.", "21 files are damaged." };
		final int[] counts = { 1, 2, 21 };
		final LauncherStrings texts;
		try (java.io.InputStream in = Files.newInputStream(new File(RESOURCES + "values/strings.xml").toPath())) {
			texts = new LauncherStrings(in);
		}
		for (int i = 0; i < counts.length; i++) {
			final String line = GameSetupText.problem(
					new GameSetup.Problem(GameSetup.Issue.HASH_MISMATCH, true, counts[i], ""), texts::get);
			assertTrue(line.startsWith(english[i]), line);
		}
	}

	@Test
	void theFilesOfAFolderAreCountedInTheChosenLanguage(@TempDir final File folder) throws Exception {
		final String[][] counted = { { "", "enUS", "1 file", "2 files" }, { "-de", "deDE", "1 Datei", "2 Dateien" },
			{ "-pl", "plPL", "Pliki: 1", "Pliki: 2" }, { "-ru", "ruRU", "Файлов: 1", "Файлов: 2" } };
		try {
			for (int files = 1; files <= 2; files++) {
				final File data = new File(folder, "data" + files);
				assertTrue(data.mkdir());
				for (int i = 0; i < files; i++) {
					Files.write(new File(data, "file" + i).toPath(), new byte[1]);
				}
				for (final String[] language : counted) {
					try (java.io.InputStream in = Files
							.newInputStream(new File(RESOURCES + "values" + language[0] + "/strings.xml").toPath())) {
						LauncherText.use(new LauncherStrings(in));
					}
					LauncherLanguage.use(language[1]);
					assertEquals(language[1 + files], DataFolderCheck.describe(DataFolderCheck.Kind.FOLDER, data));
				}
			}
		}
		finally {
			LauncherText.use((LauncherText.Source) null);
		}
	}

	@Test
	void theBareVersionOfAnInstalledGameHasNoWordOfALanguage(@TempDir final File folder) throws Exception {
		Files.write(new File(folder, ".build.info").toPath(),
				"Active!DEC:1|Version!STRING:0\n1|1.36.1.20719\n".getBytes(StandardCharsets.UTF_8));
		try (java.io.InputStream in = Files.newInputStream(new File(RESOURCES + "values-pl/strings.xml").toPath())) {
			LauncherText.use(new LauncherStrings(in));
			LauncherLanguage.use("plPL");
			assertEquals("1.36.1.20719", DataFolderCheck.installedVersion(folder));
			assertTrue(DataFolderCheck.describe(DataFolderCheck.Kind.CASC, folder).endsWith(" 1.36.1.20719"));
		}
		finally {
			LauncherText.use((LauncherText.Source) null);
		}
	}
}
