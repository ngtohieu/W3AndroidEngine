package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;

class LauncherLanguageTest {
	private static final Pattern STRING = Pattern.compile("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>",
			Pattern.DOTALL);
	private static final Pattern PLACE = Pattern.compile("%(\\d+\\$)?[sd]|%%|\\|c[0-9a-fA-F]{8}|\\|r");
	private static final String[] FILES = { "strings.xml", "strings_lan_host.xml" };

	@AfterEach
	void englishAgain() {
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
		LauncherLanguage.useData(null);
	}

	@Test
	void theLauncherSpeaksEnglishUntilALanguageIsChosen() {
		assertEquals("enUS", LauncherLanguage.supported(null));
		assertEquals("enUS", LauncherLanguage.supported(""));
		assertEquals("enUS", LauncherLanguage.supported("jaJP"));
		assertEquals("enUS", LauncherLanguage.supported("enGB"));
		assertEquals("zhTW", LauncherLanguage.supported("zhtw"));
	}

	@Test
	void everyLanguageHasItsOwnFolderAndLocale() {
		assertEquals(12, LauncherLanguage.codes().length);
		assertEquals("values", LauncherLanguage.folder("enUS"));
		assertEquals("values-es-rMX", LauncherLanguage.folder("esMX"));
		assertEquals("values-zh-rTW", LauncherLanguage.folder("zhTW"));
		assertEquals(new Locale("pt", "BR"), LauncherLanguage.locale("ptBR"));
		assertEquals(new Locale("en", "US"), LauncherLanguage.locale("lt"));
	}

	@Test
	void theLauncherWordsItsOwnButtonsWhenTheDataSpeaksAnotherLanguage() {
		final DataTable german = new DataTable(null);
		final Element language = new Element(GameLanguage.SECTION, german);
		language.setField(GameLanguage.KEY_LOCALE, "deDE");
		german.put(GameLanguage.SECTION, language);
		LauncherLanguage.useData(german);
		LauncherLanguage.use("deDE");
		assertTrue(LauncherLanguage.dataSpeaksLauncherLanguage());
		assertEquals("Zurück", GlueText.shown("BACK", "Zurück", "Back"));
		LauncherLanguage.use("ruRU");
		assertFalse(LauncherLanguage.dataSpeaksLauncherLanguage());
		assertEquals("Назад", GlueText.shown("BACK", "Zurück", "Назад"));
		// A campaign's text has no launcher translation; it stays the data's.
		assertEquals("Kapitel", GlueText.shown("CAMP_CHAPTER", "Kapitel", "CAMP_CHAPTER"));
		assertEquals("Назад", GlueText.shown("BACK", null, "Назад"));
	}

	private static DataTable folderData(final File folder) {
		final DataTable ini = new DataTable(null);
		final Element sources = new Element("DataSources", ini);
		sources.setField("Count", "1");
		sources.setField("Type00", "Folder");
		sources.setField("Path00", "\"" + folder.getAbsolutePath() + "\"");
		ini.put("DataSources", sources);
		return ini;
	}

	/** "OK" is written like its key, which is no sign of a text the launcher does not have. */
	@Test
	void aTextWrittenLikeItsKeyIsTheLaunchersOwn() {
		final DataTable ini = new DataTable(null);
		GameLanguage.apply(ini, "esES");
		LauncherLanguage.useData(ini);
		assertEquals("OK", GlueText.shown("OK", "Aceptar", "OK"));
		assertEquals("Texto", GlueText.shown("NOT_OURS", "Texto", "NOT_OURS"));
	}

	@Test
	void extractedDataSpeaksTheLanguageItWasPackedIn(@TempDir final File folder) throws IOException {
		Files.write(new File(folder, "w3-datapacker.txt").toPath(),
				"tool=packer\nlocale=esES\n".getBytes(StandardCharsets.UTF_8));
		LauncherLanguage.useData(folderData(folder));
		assertFalse(LauncherLanguage.dataSpeaksLauncherLanguage());
		assertEquals("Options", GlueText.shown("KEY_OPTIONS", "|cffffffffO|rpciones", "Options"));
		assertEquals("Level", GlueText.shown("LEVEL", "Nivel", "Level"));
		assertEquals("Capítulo", GlueText.shown("CAMP_CHAPTER", "Capítulo", "CAMP_CHAPTER"));
		assertEquals("Capítulo", GlueText.shown("CAMP_HUMAN_HEADER", "Capítulo", "Human"));
		LauncherLanguage.use("esES");
		assertTrue(LauncherLanguage.dataSpeaksLauncherLanguage());
		assertEquals("|cffffffffO|rpciones", GlueText.shown("KEY_OPTIONS", "|cffffffffO|rpciones", "Opciones"));
	}

	@Test
	void dataThatDoesNotSayItsLanguageIsNotTakenForEnglish(@TempDir final File folder) {
		LauncherLanguage.useData(folderData(folder));
		assertEquals("Back", GlueText.shown("BACK", "Atrás", "Back"));
		// The same words keep the colour of their shortcut.
		assertEquals("|cffffffffO|rptions", GlueText.shown("KEY_OPTIONS", "|cffffffffO|rptions", "Options"));
	}

	/** Every glue string a launcher page asks for without words of its own beside it. */
	@Test
	void everyStringAPageAsksForHasTheLaunchersOwnWords() throws IOException {
		final Pattern asked = Pattern.compile("\\bglue(?:Label)?\\(\\s*\"([A-Z][A-Z_0-9]*)\"\\s*(?:\\)|,\\s*\"\"\\s*\\))");
		final Map<String, String> own = read(new File("../android/res/values/strings.xml"));
		final List<String> without = new ArrayList<>();
		for (final String folder : new String[] { "../android/src/com/etheller/warsmash/android",
				"../desktop/src/com/etheller/warsmash/desktop/launcher" }) {
			for (final File file : new File(folder).listFiles()) {
				if (!file.isFile()) {
					continue;
				}
				final Matcher matcher = asked
						.matcher(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
				while (matcher.find()) {
					final String key = matcher.group(1);
					if (!own.containsKey("glue_" + key.toLowerCase(Locale.ROOT)) && !without.contains(key)) {
						without.add(key);
					}
				}
			}
		}
		assertEquals(new ArrayList<>(), without);
		assertTrue(own.containsKey("glue_unranked"));
	}

	@Test
	void everyTranslationHasEveryTextWithItsPlaces() throws IOException {
		final File res = new File("../android/res");
		for (final String code : LauncherLanguage.codes()) {
			for (final String file : FILES) {
				final Map<String, String> english = read(new File(new File(res, "values"), file));
				final Map<String, String> translated = read(new File(new File(res, LauncherLanguage.folder(code)), file));
				if (!LauncherLanguage.folder(code).equals("values")) {
					english.keySet().removeAll(untranslated(new File(new File(res, "values"), file)));
				}
				assertEquals(new ArrayList<>(english.keySet()), new ArrayList<>(translated.keySet()), code + " " + file);
				for (final Map.Entry<String, String> entry : english.entrySet()) {
					assertEquals(places(entry.getValue()), places(translated.get(entry.getKey())),
							code + " " + entry.getKey());
				}
			}
		}
	}

	private static Map<String, String> read(final File file) throws IOException {
		final Map<String, String> strings = new LinkedHashMap<>();
		final Matcher matcher = STRING.matcher(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
		while (matcher.find()) {
			strings.put(matcher.group(1), matcher.group(2));
		}
		return strings;
	}

	/** The names that are the same in all languages: they stand in the English table alone. */
	private static List<String> untranslated(final File file) throws IOException {
		final List<String> names = new ArrayList<>();
		final Matcher matcher = Pattern.compile("<string name=\"([^\"]+)\" translatable=\"false\"")
				.matcher(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
		while (matcher.find()) {
			names.add(matcher.group(1));
		}
		return names;
	}

	private static List<String> places(final String text) {
		final List<String> found = new ArrayList<>();
		final Matcher matcher = PLACE.matcher(text);
		while (matcher.find()) {
			found.add(matcher.group());
		}
		found.sort(null);
		return found;
	}
}
