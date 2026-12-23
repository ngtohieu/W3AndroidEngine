package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * The Android launcher is drawn in the pixels of its board, so neither the font size nor the display size of the
 * system's settings may move or cut anything in it.
 */
class DisplaySizeTest {
	/** Width, height and density of a screen at its usual display size. */
	private static final float[][] SCREENS = { { 1600, 720, 2 }, { 2400, 1080, 2.625f }, { 1280, 800, 1.33f },
			{ 1920, 1200, 1.5f }, { 2560, 1600, 2 }, { 2960, 1848, 2 } };

	@Test
	void theLobbysMarkLeavesTheNameItsRoom() {
		for (final float[] screen : SCREENS) {
			final LauncherBoard board = LauncherBoard.device(screen[0], screen[1]);
			for (final float size : new float[] { 1, 1.15f, 1.3f, 1.5f }) {
				final float rowH = board.tablet ? 104 : 92;
				final float mark = LauncherBoard.markTouch(36 * 1.5f, rowH, screen[2] * size, board.scale);
				assertTrue(mark <= rowH, screen[0] + "x" + screen[1] + " at " + size + ": " + mark);
				if (board.tablet) {
					// The name's column less its margin and the gap before the mark: twelve letters and more.
					assertTrue((340 - 8 - mark - 18) >= 200, screen[0] + "x" + screen[1] + " at " + size);
				}
			}
		}
		assertEquals(96, LauncherBoard.markTouch(54, 104, 2, 1), "48 dp where the row has them");
	}

	@Test
	void nothingInTheLauncherIsMeasuredByTheSystemsFontOrDisplaySize() throws IOException {
		final Path source = Files.isDirectory(Paths.get("../android/src")) ? Paths.get("../android/src")
				: Paths.get("android/src");
		final TreeSet<String> found = new TreeSet<>();
		final List<Path> files;
		try (Stream<Path> all = Files.walk(source)) {
			files = all.filter(file -> file.toString().endsWith(".java")).collect(Collectors.toList());
		}
		for (final Path file : files) {
			for (final String line : new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\n")) {
				if (line.contains("COMPLEX_UNIT_SP") || line.contains("COMPLEX_UNIT_DIP")
						|| line.contains("scaledDensity") || line.contains("getDisplayMetrics().density")) {
					found.add(file.getFileName() + ": " + line.trim());
				}
			}
		}
		// The touch settings are distances of a finger, the setup window scrolls and the radius is of a line.
		found.removeIf(line -> line.startsWith("AndroidLauncher.java") || line.startsWith("SetupPanel.java")
				|| line.startsWith("ProfileViews.java") || line.contains("LauncherBoard.markTouch("));
		assertEquals(new TreeSet<>(), found);
	}
}
