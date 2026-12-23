package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * The game data window lives in the Android module, which the tests cannot run: what is checked is its source, that a
 * folder with an older game opens the window of the game under the same condition as an installed one.
 */
class DataFolderOldGameTest {
	private static String condition(final String window, final String begin) {
		final int call = window.indexOf(begin);
		assertTrue(call > 0, begin + " is gone");
		final int branch = window.lastIndexOf("if (", call);
		final Matcher matcher = Pattern.compile("\\(this\\.setupPending \\|\\| setupWindowIdle\\(\\)\\)")
				.matcher(window.substring(branch, call));
		return matcher.find() ? matcher.group() : window.substring(branch, call).trim();
	}

	@Test
	void anOlderGameOpensItsWindowWhenAnInstalledOneWould() throws IOException {
		final String window = new String(Files.readAllBytes(
				new File("../android/src/com/etheller/warsmash/android/DataFolderActivity.java").toPath()),
				StandardCharsets.UTF_8);
		final String installed = condition(window, "beginSetup(result)");
		assertEquals("(this.setupPending || setupWindowIdle())", installed);
		assertEquals(installed, condition(window, "beginSetup(oldGame)"));
	}
}
