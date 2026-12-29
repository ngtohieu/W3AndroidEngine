package com.etheller.warsmash.testing;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.LauncherText;

/** The engine's own words in each language, which the class path of the tests has in English only. */
public final class OwnWords {
	private OwnWords() {
	}

	public static LauncherText.Source of(final String language) {
		final File resources = new File("../android/res");
		try (InputStream plain = new FileInputStream(new File(resources, "values/strings.xml"));
				InputStream over = new FileInputStream(
						new File(resources, LauncherLanguage.folder(language) + "/strings.xml"))) {
			final LauncherStrings words = new LauncherStrings(plain);
			words.overlay(over);
			return (name, arguments) -> arguments.length == 0 ? words.get(name) : words.get(name, arguments);
		}
		catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
