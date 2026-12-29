package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class LauncherWindowTest {
	@Test
	void aWindowThatIsTooSmallGrowsToTheLeastSize() {
		assertArrayEquals(new int[] { 1280, 720 }, LauncherWindow.grown(900, 500, 1920, 1080));
		assertArrayEquals(new int[] { 1500, 720 }, LauncherWindow.grown(1500, 500, 1920, 1080));
		assertNull(LauncherWindow.grown(1280, 720, 1920, 1080));
	}

	@Test
	void itNeverGrowsPastTheScreen() {
		assertNull(LauncherWindow.grown(1024, 700, 1024, 700));
		assertArrayEquals(new int[] { 1024, 720 }, LauncherWindow.grown(800, 600, 1024, 768));
	}
}
