package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;
import java.util.HashMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.desktop.KeptPreferences;
import com.etheller.warsmash.testing.TestObjects;

/** The player chooses another look while the pages keep pictures that were made with the old one. */
class LookChangeTest {
	@TempDir
	Path folder;

	private LauncherArt art() {
		return new LauncherArt(new FolderDataSource(this.folder), false);
	}

	/** The old look's textures are gone; their numbers go to pictures of the new one, which would show in their place. */
	@Test
	void theMinimapOfAReplayIsReadAgain() {
		final LauncherScreen screen = TestObjects.allocate(LauncherScreen.class);
		final LauncherArt chosen = art();
		TestObjects.set(screen, "art", art());
		TestObjects.set(screen, "nextArt", chosen);
		TestObjects.set(screen, "preferences",
				new DesktopStore(new KeptPreferences(this.folder.resolve("launcher.prefs").toFile())));
		TestObjects.set(screen, "savePictures", new HashMap<>());
		TestObjects.set(screen, "replayMinimapMap", "Maps\\Forest.w3x");
		TestObjects.set(screen, "replayMinimap", new TextureRegion());
		TestObjects.call(screen, "changeSkin", new Class<?>[0]);
		assertSame(chosen, TestObjects.get(screen, "art"));
		assertNull(TestObjects.get(screen, "replayMinimap"));
		assertNull(TestObjects.get(screen, "replayMinimapMap"));
	}
}
