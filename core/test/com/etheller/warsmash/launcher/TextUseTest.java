package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.TouchLayout;

/** The tables of texts and the code name the same texts: none is missing and none is left that nothing shows. */
class TextUseTest {
	private static final String RESOURCES = "../android/res/";
	private static final Pattern WORD = Pattern.compile("\"(\\w+)\"");
	private static final Pattern RESOURCE = Pattern.compile("(?<!android\\.)R\\.string\\.(\\w+)|@string/(\\w+)");
	private static final Pattern LANGUAGE = Pattern
			.compile("_(DEDE|ESES|ESMX|FRFR|ITIT|KOKR|PLPL|PTBR|RURU|ZHCN|ZHTW)$");
	/** Names in the code that start as the names of texts do and are none: a page's part and a map's file name. */
	private static final Set<String> NO_TEXTS = new HashSet<>(Arrays.asList("campaign_model", "custom_0000"));

	private static String read(final Path file) throws IOException {
		return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
	}

	private static String all(final String end, final String... folders) throws IOException {
		final StringBuilder all = new StringBuilder();
		for (final String folder : folders) {
			try (Stream<Path> files = Files.walk(new File(folder).toPath())) {
				final List<Path> found = files.filter(path -> path.toString().endsWith(end)).sorted()
						.collect(Collectors.toList());
				for (final Path file : found) {
					all.append(read(file)).append('\n');
				}
			}
		}
		return all.toString();
	}

	private static Set<String> matches(final Pattern pattern, final String text) {
		final Set<String> found = new TreeSet<>();
		final Matcher matcher = pattern.matcher(text);
		while (matcher.find()) {
			for (int i = 1; i <= matcher.groupCount(); i++) {
				if (matcher.group(i) != null) {
					found.add(matcher.group(i));
				}
			}
		}
		return found;
	}

	private static Set<String> texts() throws IOException {
		final Pattern name = Pattern.compile("<string name=\"([^\"]+)\"");
		final Set<String> texts = matches(name, read(new File(RESOURCES + "values/strings.xml").toPath()));
		texts.addAll(matches(name, read(new File(RESOURCES + "values/strings_lan_host.xml").toPath())));
		texts.addAll(matches(name, read(new File(RESOURCES + "values/notch.xml").toPath())));
		return texts;
	}

	/** The names of texts that are put together while the launcher runs. */
	private static Set<String> built(final Set<String> words) {
		final Set<String> built = new TreeSet<>();
		for (final String word : words) {
			if (word.equals(word.toUpperCase(Locale.ROOT))) {
				built.add("glue_" + word.toLowerCase(Locale.ROOT));
			}
			built.add("controls_" + word);
			built.add(word + "_one");
		}
		return built;
	}

	private static Set<String> builtAlways() {
		final Set<String> built = new TreeSet<>();
		for (final TouchLayout layout : TouchLayout.values()) {
			built.add("options_layout_" + layout.textKey);
			built.add("options_layout_" + layout.textKey + "_tip");
		}
		for (final ArenaSetting setting : ArenaSetting.values()) {
			built.add(setting.label());
		}
		for (final ArenaOptions group : ArenaOptions.values()) {
			built.add(group.label);
			built.add(group.tip());
		}
		return built;
	}

	@Test
	void theLaunchersShowEveryTextOfTheTableAndNoOther() throws IOException {
		final Set<String> texts = texts();
		final String code = all(".java", "src", "../android/src", "../desktop/src");
		final Set<String> words = matches(WORD, code);
		final Set<String> named = matches(RESOURCE, code + all(".xml", "../android/res/xml")
				+ read(new File("../android/AndroidManifest.xml").toPath()));
		named.addAll(builtAlways());

		final Set<String> used = new HashSet<>(words);
		used.addAll(named);
		used.addAll(built(words));
		final Set<String> unused = new TreeSet<>(texts);
		unused.removeAll(used);
		assertEquals(new TreeSet<>(), unused, "texts nothing shows");

		final Set<String> beginnings = new HashSet<>();
		for (final String text : texts) {
			beginnings.add(text.substring(0, text.indexOf('_') + 1));
		}
		beginnings.remove("");
		final Set<String> missing = new TreeSet<>(named);
		for (final String word : words) {
			if (word.matches("[a-z]+_[a-z0-9_]*[a-z0-9]")
					&& beginnings.contains(word.substring(0, word.indexOf('_') + 1))) {
				missing.add(word);
			}
		}
		missing.removeAll(texts);
		missing.removeAll(NO_TEXTS);
		assertEquals(new TreeSet<>(), missing, "texts the table does not have");
		assertTrue(words.containsAll(NO_TEXTS), "not in the code any more");
	}

	/** The strings in the calls of glue and glueLabel that name no text of their own for data without the key. */
	private static Set<String> keysWithoutFallback(final String code) {
		final Set<String> keys = new TreeSet<>();
		final Matcher call = Pattern.compile("\\b(?:glue|glueLabel)\\(").matcher(code);
		while (call.find()) {
			final Set<String> named = new TreeSet<>();
			int depth = 1;
			boolean fallback = false;
			for (int i = call.end(); depth > 0; i++) {
				final char c = code.charAt(i);
				if (c == '"') {
					final int end = code.indexOf('"', i + 1);
					named.add(code.substring(i + 1, end));
					i = end;
				}
				else if (c == '(') {
					depth++;
				}
				else if (c == ')') {
					depth--;
				}
				else {
					fallback |= (c == ',') && (depth == 1);
				}
			}
			if (!fallback) {
				named.removeIf(key -> !key.matches("[A-Z][A-Z0-9_]+"));
				keys.addAll(named);
			}
		}
		return keys;
	}

	/** Game data of another version may lack any key: the player must not read the key itself then. */
	@Test
	void everyWordTakenFromTheGameDataHasATextOfTheLauncherToo() throws IOException {
		assertEquals(new HashSet<>(Arrays.asList("A_KEY", "B_KEY")), keysWithoutFallback(
				"x = glue(all ? \"A_KEY\" : NAMES[at(1, 2)]); glueLabel(\"B_KEY\"); glue(\"C_KEY\", s(\"c\"));"));
		final Set<String> missing = new TreeSet<>();
		for (final String key : keysWithoutFallback(all(".java", "src/com/etheller/warsmash/launcher", "../android/src",
				"../desktop/src/com/etheller/warsmash/desktop/launcher"))) {
			missing.add("glue_" + key.toLowerCase(Locale.ROOT));
		}
		assertTrue(missing.size() > 40, "found " + missing);
		missing.removeAll(texts());
		assertEquals(new TreeSet<>(), missing, "keys the player would read with game data that lacks them");
	}

	/** What Android itself shows of the program: names and descriptions of its parts. */
	@Test
	void theAndroidFilesNameTheirTextsToo() throws IOException {
		final Matcher text = Pattern
				.compile("android:(?:label|text|title|summary|description|hint|contentDescription)=\"([^@?\"][^\"]*)\"")
				.matcher(all(".xml", "../android/res") + read(new File("../android/AndroidManifest.xml").toPath()));
		final Set<String> found = new TreeSet<>();
		while (text.find()) {
			found.add(text.group(1));
		}
		assertEquals(new TreeSet<>(), found, "written in the Android files");
	}

	@Test
	void theGameShowsEveryTextOfItsOwnTable() throws IOException {
		final Set<String> keys = new TreeSet<>();
		for (final String key : matches(Pattern.compile("(?m)^\\s+([A-Z0-9_]+)\\s+\""),
				read(new File("../resources/UI/FrameDef/SmashUI/SmashStrings.fdf").toPath()))) {
			keys.add(LANGUAGE.matcher(key).replaceFirst(""));
		}
		assertTrue(keys.size() > 60, "found " + keys);
		final Set<String> used = matches(Pattern.compile("\"([A-Z0-9_]+)\""),
				all(".java", "src") + all(".fdf", "../resources/UI").replaceAll("(?m)^\\s+[A-Z0-9_]+\\s+\".*$", ""));
		for (final TouchLayout layout : TouchLayout.values()) {
			used.add("SMASH_LAYOUT_" + layout.textKey.toUpperCase(Locale.ROOT));
		}
		keys.removeAll(used);
		assertEquals(new TreeSet<>(), keys, "texts nothing shows");
	}
}
