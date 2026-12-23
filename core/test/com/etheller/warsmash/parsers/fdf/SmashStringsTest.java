package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;

/** The engine's own words in the game are there in every language. */
class SmashStringsTest {
	private static final Pattern USE = Pattern
			.compile("smashString\\(\\s*\"(\\w+)\",\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
	private static final Pattern PLACE = Pattern.compile("%[.0-9]*[a-z]");

	private static FrameTemplateEnvironment table() throws IOException {
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(new FolderDataSource(new File("../resources").toPath()), templates,
				"UI\\FrameDef\\SmashFrameDef.toc");
		return templates;
	}

	/** The keys the sources ask for and their English texts. */
	private static Map<String, String> asked() throws IOException {
		final Map<String, String> asked = new TreeMap<>();
		try (Stream<Path> files = Files.walk(new File("src").toPath())) {
			for (final Path file : files.filter(path -> path.toString().endsWith(".java")).collect(Collectors.toList())) {
				final Matcher use = USE.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
				while (use.find()) {
					asked.put(use.group(1), use.group(2));
				}
			}
		}
		return asked;
	}

	private static void inGame(final String language) {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		final Element section = new Element(GameLanguage.SECTION, ini);
		section.setField(GameLanguage.KEY_LOCALE, language);
		ini.put(GameLanguage.SECTION, section);
		GameLanguage.useInGame(ini);
	}

	@AfterEach
	void english() {
		GameLanguage.useInGame(new DataTable(StringBundle.EMPTY));
	}

	private static String places(final String text) {
		final Matcher matcher = PLACE.matcher(text);
		final StringBuilder places = new StringBuilder();
		while (matcher.find()) {
			places.append(matcher.group()).append(' ');
		}
		return places.toString();
	}

	@Test
	void everyTextTheGameAsksForIsThereInEveryLanguage() throws IOException {
		final GameUI ui = TestObjects.allocate(GameUI.class);
		TestObjects.set(ui, "templates", table());
		final Map<String, String> asked = asked();
		assertTrue(asked.size() > 50, "found " + asked.keySet());
		final List<String> wrong = new ArrayList<>();
		for (final Map.Entry<String, String> entry : asked.entrySet()) {
			// The words of the game's own hints about the mouse: only the data of a language tells them.
			if (entry.getKey().startsWith("SMASH_TOUCH_CLICK") || entry.getKey().startsWith("SMASH_TOUCH_DROP")) {
				continue;
			}
			for (final String language : LauncherLanguage.codes()) {
				inGame(language);
				final String text = ui.smashString(entry.getKey(), "");
				if (text.isEmpty()) {
					wrong.add(entry.getKey() + " is not in the table");
					break;
				}
				if (language.equals(LauncherLanguage.ENGLISH)) {
					assertEquals(entry.getValue(), text, entry.getKey());
				}
				else if (ui.smashLanguageString(entry.getKey()) == null) {
					wrong.add(entry.getKey() + " has no text in " + language);
				}
				assertEquals(places(entry.getValue()), places(text), entry.getKey() + " in " + language);
			}
		}
		assertTrue(wrong.isEmpty(), wrong.size() + " texts:\n" + String.join("\n", wrong));
	}

	@Test
	void theTextsOfAKeyAreTheChosenLanguages() throws IOException {
		final GameUI ui = TestObjects.allocate(GameUI.class);
		TestObjects.set(ui, "templates", table());
		final String[][] captured = { { "deDE", "Fehler festhalten" }, { "ruRU", "Отметить ошибку" },
			{ "koKR", "버그 기록" }, { "zhTW", "記錄錯誤" }, { "plPL", "Zapisz błąd" }, { "jaJP", "Capture a Bug" } };
		for (final String[] language : captured) {
			inGame(language[0]);
			assertEquals(language[1], ui.smashString("SMASH_CAPTURE_A_BUG", ""), language[0].toLowerCase(Locale.ROOT));
		}
	}
}
