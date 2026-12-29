package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

/** The app says it draws beside a notch, from the version of Android that tells the interface where the notch is. */
class NotchDeclarationTest {
	private static String read(final String file) throws IOException {
		Path android = Paths.get("android");
		if (!Files.isDirectory(android)) {
			android = Paths.get("..", "android");
		}
		return new String(Files.readAllBytes(android.resolve(file)), StandardCharsets.UTF_8);
	}

	@Test
	void theMakersDeclarationsAreThereAndOffBeforeAndroidNine() throws IOException {
		final String manifest = read("AndroidManifest.xml");
		assertTrue(manifest.contains("android:name=\"notch.config\""));
		assertTrue(manifest.contains("android:name=\"android.notch_support\""));
		assertTrue(read("res/values-v28/notch.xml").contains("portrait|landscape"));
		assertTrue(read("res/values/notch.xml").contains(">none<"));
	}
}
