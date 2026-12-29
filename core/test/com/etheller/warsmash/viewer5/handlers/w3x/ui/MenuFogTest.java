package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxViewer;

/** The engine's menu reads its data plainly, and its fog follows the graphics the player has set. */
class MenuFogTest {
	@TempDir
	Path game;

	@BeforeEach
	void write() throws IOException {
		file("UI/MiscData.txt", "[MenuZFog]\nStyle=0\nStart=1000\nEnd=5000\n"
				+ "[ReforgedMenuZFog]\nStyle=0\nStart=2000\nEnd=6000\nLinearStart=300\nLinearEnd=7000\nMaxLinearDensity=0.8\n");
	}

	private void file(final String path, final String text) throws IOException {
		final Path file = this.game.resolve(path);
		Files.createDirectories(file.getParent());
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	/** The fog the menu's scene is given for the graphics of the configuration. */
	private FogSettings menuFog(final String graphics) throws IOException {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[Graphics]\nSet=" + graphics + "\n").getBytes(StandardCharsets.UTF_8)),
				true);
		final FolderDataSource data = new FolderDataSource(this.game);
		final MdxViewer viewer = TestObjects.allocate(MdxViewer.class);
		TestObjects.set(viewer, "dataSource", data);
		final SimpleScene scene = TestObjects.allocate(SimpleScene.class);
		TestObjects.set(scene, "fogSettings", new FogSettings());
		final WarsmashGdxMenuScreen screen = TestObjects.allocate(WarsmashGdxMenuScreen.class);
		TestObjects.set(screen, "viewer", viewer);
		TestObjects.set(screen, "scene", scene);
		TestObjects.set(screen, "warsmashIni", ini);
		screen.setModel(null, MenuUI.readMenuFog(data, StringBundle.EMPTY, ini));
		return scene.fogSettings;
	}

	private static void assertFog(final FogSettings fog, final float start, final float end, final float cap,
			final boolean reforged) {
		assertEquals(start, fog.start);
		assertEquals(end, fog.end);
		assertEquals(cap, fog.maxOpacity);
		assertEquals(reforged, fog.squaredFalloff);
	}

	@Test
	void theReforgedGraphicsBringTheirFog() throws IOException {
		file("_hd.w3mod/units/human/footman/footman.mdx", "");
		assertFog(menuFog("Reforged"), 300, 7000, 0.8f, true);
		assertFog(menuFog("Classic"), 1000, 5000, 1, false);
		assertFog(menuFog("DE"), 1000, 5000, 1, false);
	}

	@Test
	void dataWithoutTheReforgedGraphicsKeepsTheClassicFog() throws IOException {
		assertFog(menuFog("Reforged"), 1000, 5000, 1, false);
	}
}
