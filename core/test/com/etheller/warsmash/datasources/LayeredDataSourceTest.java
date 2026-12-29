package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.StringBundle;

/**
 * The graphics packages are laid over the Classic data by path, the in-game interface with the models, and data
 * without the packages is read as it is.
 */
class LayeredDataSourceTest {
	private static final String FOOTMAN = "units\\human\\footman\\footman.mdx";
	private static final String BUTTON = "replaceabletextures\\commandbuttons\\btnfootman.blp";
	private static final String CINEMATIC_BORDER = "ui\\widgets\\escmenu\\human\\human-cinematic-border.blp";

	@Test
	void classicChoicesReadTheDataItself() {
		final DataSource data = installed();
		assertSame(data, LayeredDataSource.wrap(data, GraphicsSet.CLASSIC, "enus"));
	}

	@Test
	void dataWithoutThePackagesStaysClassic() {
		final DataSource data = new Files("units\\human\\footman\\footman.mdx");
		assertSame(data, LayeredDataSource.wrap(data, GraphicsSet.REFORGED, "enus"));
		assertFalse(GraphicsSet.REFORGED.isAvailable(data));
		assertTrue(GraphicsSet.CLASSIC.isAvailable(data));
	}

	@Test
	void reforgedGraphicsReadTheHdPackageFirst() throws Exception {
		final DataSource layered = LayeredDataSource.wrap(installed(), GraphicsSet.REFORGED, "enus");
		assertEquals("_hd.w3mod\\" + FOOTMAN, text(layered, FOOTMAN));
		// Only the DE package has it.
		assertEquals("_de.w3mod\\doodads\\tree.mdx", text(layered, "doodads\\tree.mdx"));
		// Neither package has it.
		assertEquals("units\\orc\\grunt\\grunt.mdx", text(layered, "units\\orc\\grunt\\grunt.mdx"));
		assertEquals(GraphicsSet.REFORGED, LayeredDataSource.graphicsOf(layered));
	}

	@Test
	void deGraphicsReadTheDePackageFirst() throws Exception {
		final DataSource layered = LayeredDataSource.wrap(installed(), GraphicsSet.DE, "enus");
		assertEquals("_de.w3mod\\" + FOOTMAN, text(layered, FOOTMAN));
	}

	@Test
	void interfaceAndIconsFollowTheGraphics() throws Exception {
		final DataSource classic = installed();
		assertEquals("ui\\console\\human\\humanuitile01.blp", text(classic, "UI\\Console\\Human\\HumanUITile01.blp"));
		assertEquals(BUTTON, text(classic, BUTTON));
		final DataSource hd = LayeredDataSource.wrap(installed(), GraphicsSet.REFORGED, "enus");
		assertEquals("_hd.w3mod\\ui\\console\\human\\humanuitile01.blp",
				text(hd, "UI\\Console\\Human\\HumanUITile01.blp"));
		assertEquals("_hd.w3mod\\" + BUTTON, text(hd, BUTTON));
		// The package's cinematic border is the portrait's frame, not the letterbox edge of the same name.
		assertEquals(CINEMATIC_BORDER, text(hd, CINEMATIC_BORDER));
	}

	@Test
	void diffuseTexturesAndLocalesAreFound() throws Exception {
		final DataSource layered = LayeredDataSource.wrap(installed(), GraphicsSet.REFORGED, "enus");
		assertEquals("_hd.w3mod\\terrainart\\lordaeron\\grass_diffuse.dds",
				text(layered, "TerrainArt\\Lordaeron\\Grass.dds"));
		assertEquals("_hd.w3mod\\_locales\\enus.w3mod\\sound\\footman.flac",
				text(layered, "sound\\footman.flac"));
		assertTrue(layered.has("TerrainArt/Lordaeron/Grass.dds"));
		assertEquals("doodads\\tree.mdx", layered.findFirst("units\\none.mdx", "doodads\\tree.mdx"));
		assertEquals(FOOTMAN, layered.findFirst("units\\orc\\grunt\\grunt.mdx", FOOTMAN));
	}

	@Test
	void aChosenLanguagesClassicSpeechWinsOverThePackagesSpeechOfTheDataLanguage() throws Exception {
		final DataSource data = new Files(FOOTMAN, "_hd.w3mod\\" + FOOTMAN, "sound\\footman.ogg",
				"_locales\\eses.w3mod\\sound\\footman.ogg", "_hd.w3mod\\_locales\\enus.w3mod\\sound\\footman.ogg",
				"_hd.w3mod\\_locales\\enus.w3mod\\sound\\grunt.ogg");
		final DataSource spanish = LayeredDataSource.wrap(data, GraphicsSet.REFORGED, "eses", "enus");
		// The Classic data (Spanish over English) answers for the voice it has, not the package's English one; the one it lacks stays English.
		assertEquals("sound\\footman.ogg", text(spanish, "sound\\footman.ogg"));
		assertEquals("_hd.w3mod\\_locales\\enus.w3mod\\sound\\grunt.ogg", text(spanish, "sound\\grunt.ogg"));
		assertEquals("_hd.w3mod\\" + FOOTMAN, text(spanish, FOOTMAN));
		final DataSource english = LayeredDataSource.wrap(data, GraphicsSet.REFORGED, "enus");
		assertEquals("_hd.w3mod\\_locales\\enus.w3mod\\sound\\footman.ogg", text(english, "sound\\footman.ogg"));
	}

	@Test
	void aMapsOwnPackagesWinInTheirGraphicsOnly() throws Exception {
		final String icon = "replaceabletextures\\commandbuttons\\btnward.blp";
		final String hdIcon = "replaceabletextures\\commandbuttons\\btnward.dds";
		final DataSource map = new Files("war3map.j", icon, "_hd.w3mod\\" + hdIcon,
				"_hd.w3mod\\_locales\\dede.w3mod\\sound\\ward.flac", "sound\\ward.flac");
		assertSame(map, LayeredDataSource.overMap(map, GraphicsSet.CLASSIC, "deDE"));
		final DataSource hd = LayeredDataSource.overMap(map, GraphicsSet.REFORGED, "deDE");
		assertEquals("_hd.w3mod\\" + hdIcon, text(hd, hdIcon));
		// The texture loader asks for both names; the package's .dds wins over the map's Classic .blp.
		assertEquals(hdIcon, hd.findFirst(icon, hdIcon));
		assertEquals("_hd.w3mod\\_locales\\dede.w3mod\\sound\\ward.flac", text(hd, "Sound\\Ward.flac"));
		assertEquals("war3map.j", text(hd, "war3map.j"));
		assertEquals(GraphicsSet.REFORGED, LayeredDataSource.graphicsOf(hd));
	}

	@Test
	void thePackageOnTopWinsWithAnySoundFormat() {
		final String flac = "sound\\footman.flac";
		final String ogg = "sound\\footman.ogg";
		final DataSource data = new Files(FOOTMAN, "_hd.w3mod\\" + FOOTMAN, "_de.w3mod\\" + FOOTMAN, "_hd.w3mod\\" + ogg,
				"_de.w3mod\\" + flac, "_hd.w3mod\\sound\\grunt.ogg", "_hd.w3mod\\sound\\grunt.flac");
		final DataSource hd = LayeredDataSource.wrap(data, GraphicsSet.REFORGED, "enus");
		final DataSource de = LayeredDataSource.wrap(data, GraphicsSet.DE, "enus");
		assertEquals(ogg, DataSourceFileHandle.resolveSoundPath(hd, flac));
		assertEquals(ogg, DataSourceFileHandle.resolveSoundPath(hd, ogg));
		assertEquals(flac, DataSourceFileHandle.resolveSoundPath(de, ogg));
		// The name the tables give decides within one package.
		assertEquals("sound\\grunt.flac", DataSourceFileHandle.resolveSoundPath(hd, "sound\\grunt.flac"));
	}

	@Test
	void settingsNameTheGraphicsAndTheLimit() {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		assertEquals(GraphicsSet.CLASSIC, GraphicsSettings.graphicsSet(ini));
		assertEquals(-1, GraphicsSettings.configuredTextureSize(ini));
		assertEquals(0, GraphicsSettings.textureSize(ini));
		GraphicsSettings.applyDefaultTextureSize(ini, 512);
		assertEquals(512, GraphicsSettings.textureSize(ini));
		GraphicsSettings.applyDefaultTextureSize(ini, 1024);
		assertEquals(512, GraphicsSettings.textureSize(ini));
		GraphicsSettings.apply(ini, GraphicsSet.DE, 0);
		assertEquals(GraphicsSet.DE, GraphicsSettings.graphicsSet(ini));
		assertEquals(0, GraphicsSettings.configuredTextureSize(ini));
		assertEquals(GraphicsSet.REFORGED, GraphicsSet.fromIniName(" reforged "));
		assertEquals(GraphicsSet.CLASSIC, GraphicsSet.fromIniName("Ultra"));
		assertEquals(512, GraphicsSettings.defaultTextureSize(true, false, 12 * 1024));
		assertEquals(512, GraphicsSettings.defaultTextureSize(true, true, 4 * 1024));
		assertEquals(1024, GraphicsSettings.defaultTextureSize(true, true, 8 * 1024));
		assertEquals(0, GraphicsSettings.defaultTextureSize(false, false, 16 * 1024));
	}

	/** A panel of so many pixels and inches from corner to corner. */
	private static boolean tablet(final int width, final int height, final double inches, final int madeDensity) {
		final float dpi = (float) (Math.hypot(width, height) / inches);
		// How the device is held does not matter.
		final boolean tablet = GraphicsSettings.isTablet(width, height, dpi, dpi, madeDensity);
		assertEquals(tablet, GraphicsSettings.isTablet(height, width, dpi, dpi, madeDensity));
		return tablet;
	}

	@Test
	void aTabletIsToldByItsSizeInInches() {
		// Tablets: 7 inches at 16:9 and 16:10, 8, 8.7, 11 and 14.6 inches, and an opened foldable.
		assertTrue(tablet(720, 1280, 7.0, 160));
		assertTrue(tablet(1200, 1920, 7.0, 320));
		assertTrue(tablet(800, 1280, 8.0, 213));
		assertTrue(tablet(800, 1340, 8.7, 213));
		assertTrue(tablet(1600, 2560, 11.0, 320));
		assertTrue(tablet(1848, 2960, 14.6, 340));
		assertTrue(tablet(1812, 2176, 7.6, 420));
		// Phones, up to the widest, a handheld console and the cover of a foldable.
		assertFalse(tablet(1080, 2400, 6.5, 420));
		assertFalse(tablet(1440, 3120, 6.8, 560));
		assertFalse(tablet(1080, 2244, 7.2, 420));
		assertFalse(tablet(1080, 1920, 6.0, 240));
		assertFalse(tablet(904, 2316, 6.2, 420));
	}

	@Test
	void aScreenThatDoesNotTellItsInchesIsToldByTheDensityItWasMadeWith() {
		for (final float dpi : new float[] { 0, 1, 25.4f, 2000, Float.NaN, Float.POSITIVE_INFINITY }) {
			assertTrue(GraphicsSettings.isTablet(800, 1280, dpi, dpi, 213));
			assertFalse(GraphicsSettings.isTablet(1080, 2400, dpi, dpi, 420));
		}
		assertFalse(GraphicsSettings.isTablet(1080, 2400, 420, 210.1f, 420));
	}

	/** Classic files with both packages over them, as an installed game has them. */
	private static DataSource installed() {
		return new Files(FOOTMAN, "units\\orc\\grunt\\grunt.mdx", "doodads\\tree.mdx",
				"ui\\console\\human\\humanuitile01.blp", "terrainart\\lordaeron\\grass.blp", "sound\\footman.flac",
				"_hd.w3mod\\" + FOOTMAN, "_hd.w3mod\\ui\\console\\human\\humanuitile01.blp",
				"_hd.w3mod\\terrainart\\lordaeron\\grass_diffuse.dds",
				"_hd.w3mod\\_locales\\enus.w3mod\\sound\\footman.flac", "_de.w3mod\\" + FOOTMAN,
				"_de.w3mod\\doodads\\tree.mdx", BUTTON, "_hd.w3mod\\" + BUTTON, CINEMATIC_BORDER,
				"_hd.w3mod\\" + CINEMATIC_BORDER);
	}

	private static String text(final DataSource data, final String path) throws Exception {
		try (InputStream in = data.getResourceAsStream(path)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	/** Files whose content is their own lower case path; names are found in any case, as in the game data. */
	private static final class Files implements DataSource {
		private final Map<String, String> files = new HashMap<>();

		Files(final String... paths) {
			for (final String path : paths) {
				this.files.put(path.toLowerCase(Locale.US), path.toLowerCase(Locale.US));
			}
		}

		private String find(final String path) {
			return path == null ? null : this.files.get(path.replace('/', '\\').toLowerCase(Locale.US));
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			final String content = find(filepath);
			return content == null ? null : new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			final String content = find(path);
			return content == null ? null : ByteBuffer.wrap(content.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public boolean has(final String filepath) {
			return find(filepath) != null;
		}

		@Override
		public Collection<String> getListfile() {
			return this.files.keySet();
		}

		@Override
		public void close() {
		}
	}
}
