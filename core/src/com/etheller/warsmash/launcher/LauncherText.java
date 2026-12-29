package com.etheller.warsmash.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import com.etheller.warsmash.datasources.GameLanguage;

/**
 * Where the launcher's own words come from for the code that has no view of its own: the platform's string resources
 * (the Android strings file, which the desktop launcher reads as it is), in the game language. A platform that does not
 * have the file on its class path tells where they come from with {@link #use} and {@link #useLanguages}.
 *
 * {@link #get} speaks the launcher's language and is for the launchers; what a game or its loading screen draws takes
 * {@link #inGame}, which speaks the language of the game's data as everything around it there does.
 */
public final class LauncherText {
	/** Where the words come from: a resource name and the values of its %n$s places. */
	public interface Source {
		String get(String name, Object... arguments);
	}

	private static volatile Source source;
	private static volatile Function<String, Source> languages = LauncherText::read;
	/** The words of each language asked for so far. */
	private static final Map<String, Source> BY_LANGUAGE = new ConcurrentHashMap<>();

	private LauncherText() {
	}

	public static void use(final Source words) {
		source = words;
	}

	public static void use(final LauncherStrings words) {
		source = fromStrings(words);
	}

	/** @param words the words in the language of a code of {@link LauncherLanguage}; null for the class path's */
	public static void useLanguages(final Function<String, Source> words) {
		languages = words == null ? LauncherText::read : words;
		BY_LANGUAGE.clear();
	}

	/** The words of the class path, over which a language's translation lies. */
	private static Source read(final String language) {
		try (InputStream plain = LauncherText.class.getResourceAsStream("/strings.xml");
				InputStream translation = LauncherLanguage.ENGLISH.equals(language) ? null
						: LauncherText.class
								.getResourceAsStream("/" + LauncherLanguage.folder(language) + "/strings.xml")) {
			if (plain != null) {
				final LauncherStrings words = new LauncherStrings(plain);
				if (translation != null) {
					words.overlay(translation);
				}
				return fromStrings(words);
			}
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to read the words of " + language, e);
		}
		return (name, arguments) -> name;
	}

	/** The words in a language, in English for one the launcher does not have. */
	static String inLanguage(final String language, final String name, final Object... arguments) {
		return BY_LANGUAGE.computeIfAbsent(LauncherLanguage.supported(language), languages).get(name, arguments);
	}

	/** The words a game shows, in the language of its data. */
	public static String inGame(final String name, final Object... arguments) {
		return inLanguage(GameLanguage.ofOwnWords(), name, arguments);
	}

	private static Source fromStrings(final LauncherStrings words) {
		return (name, arguments) -> arguments.length == 0 ? words.get(name) : words.get(name, arguments);
	}

	private static Source source() {
		Source found = source;
		if (found == null) {
			try (InputStream in = LauncherText.class.getResourceAsStream("/strings.xml")) {
				if (in != null) {
					found = fromStrings(new LauncherStrings(in));
					source = found;
				}
			}
			catch (final IOException e) {
				// the names stand in for the words
			}
		}
		return found;
	}

	/** The name of the text for a count: the one for a single thing has a text of its own beside the one for more. */
	public static String counted(final String name, final int count) {
		return count == 1 ? name + "_one" : name;
	}

	/** The words by their resource name; the name itself when there are none. */
	public static String get(final String name, final Object... arguments) {
		final Source words = source();
		return words == null ? name : words.get(name, arguments);
	}
}
