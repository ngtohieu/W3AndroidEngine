package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.parsers.w3x.MadeUpMapFiles;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StreamBytes;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/** A custom campaign looks as the options say, like any other custom game; only the game's own have their versions. */
class CustomCampaignGraphicsTest {
	private static final String FOOTMAN = "units\\human\\footman\\footman.mdx";

	@TempDir
	Path folder;

	@AfterEach
	void stop() {
		War3Campaign.stopPlaying();
	}

	private static MenuMapStart start(final GraphicsSet chosen) {
		final DataTable ini = new DataTable(null);
		GraphicsSettings.apply(ini, chosen, 0);
		final MenuUI menu = TestObjects.allocate(MenuUI.class);
		TestObjects.set(menu, "warsmashIni", ini);
		TestObjects.set(menu, "campaigns", new MenuCampaigns(menu));
		final MenuMapStart start = new MenuMapStart(menu);
		TestObjects.set(menu, "mapStart", start);
		return start;
	}

	private static GraphicsSet graphics(final MenuMapStart start, final String map) {
		return (GraphicsSet) TestObjects.call(start, "gameGraphics", new Class<?>[] { String.class }, map);
	}

	@Test
	void aMissionOfACustomCampaignHasTheGraphicsOfTheOptions() {
		for (final GraphicsSet chosen : GraphicsSet.values()) {
			final MenuMapStart start = start(chosen);
			start.setCampaign(-1, false);
			assertEquals(chosen, graphics(start, "Maps\\Plain.w3x"));
			start.setCampaign(CampaignCatalog.CUSTOM_CAMPAIGN, false);
			assertEquals(chosen, graphics(start, "Chapter1.w3x"));
			// the level a script changes to, and back to a visited one
			assertEquals(chosen, graphics(start, "Chapter2.w3x"));
			assertEquals(chosen, graphics(start, "Chapter1.w3x"));
		}
	}

	@Test
	void theGamesOwnCampaignsKeepTheGraphicsOfTheirVersion() {
		for (final GraphicsSet chosen : GraphicsSet.values()) {
			final MenuMapStart start = start(chosen);
			start.setCampaign(1, false);
			assertEquals(GraphicsSet.CLASSIC, graphics(start, "Maps\\Campaign\\Human01.w3m"));
			start.setCampaign(1, true);
			assertEquals(GraphicsSet.REFORGED, graphics(start, "Maps\\Campaign\\Human01.w3m"));
		}
	}

	private FileHandle save(final int campaign) throws Exception {
		final SavedGame.Header header = new SavedGame.Header();
		header.mapFile = "Chapter1.w3x";
		header.campaign = campaign;
		header.campaignGame = true;
		final Constructor<?> table = Class.forName(SavedGame.class.getPackage().getName() + ".SavedScriptPositions$Table")
				.getDeclaredConstructor();
		table.setAccessible(true);
		TestObjects.set(header, "positions", table.newInstance());
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		TestObjects.call(header, "write", new Class<?>[] { DataOutputStream.class }, new DataOutputStream(bytes));
		final Path file = this.folder.resolve("save" + campaign);
		Files.write(file, bytes.toByteArray());
		return new FileHandle(file.toFile());
	}

	/** Loaded from the list, or by the script of a map that goes back to one visited before. */
	@Test
	void aSavedMissionGoesOnInTheGraphicsOfTheOptions() throws Exception {
		for (final GraphicsSet chosen : GraphicsSet.values()) {
			for (final boolean byScript : new boolean[] { false, true }) {
				final MenuMapStart start = start(chosen);
				TestObjects.call(start, "continueSavedCampaign", new Class<?>[] { FileHandle.class, boolean.class },
						save(CampaignCatalog.CUSTOM_CAMPAIGN), byScript);
				assertEquals(chosen, graphics(start, "Chapter1.w3x"));
				TestObjects.call(start, "continueSavedCampaign", new Class<?>[] { FileHandle.class, boolean.class },
						save(1), byScript);
				assertEquals(GraphicsSet.CLASSIC, graphics(start, "Chapter1.w3x"));
			}
		}
	}

	private static String text(final DataSource data, final String path) throws Exception {
		try (InputStream in = data.getResourceAsStream(path)) {
			return new String(StreamBytes.readAll(in), StandardCharsets.UTF_8);
		}
	}

	private static byte[] bytes(final String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static void put(final Path folder, final String path, final String text) throws Exception {
		final Path file = folder.resolve(path.replace('\\', '/'));
		Files.createDirectories(file.getParent());
		Files.write(file, bytes(text));
	}

	/** A campaign file can hold graphics packages of its own, as a map can. */
	@Test
	void theCampaignsOwnFilesLeaveTheLookOn() throws Exception {
		final String hero = "war3campImported\\Hero.mdx";
		final Path game = this.folder.resolve("game");
		put(game, FOOTMAN, "classic");
		put(game, "_hd.w3mod\\" + FOOTMAN, "hd");
		put(game, "_de.w3mod\\" + FOOTMAN, "de");
		final Path map = this.folder.resolve("map.w3x");
		put(map, "war3map.j", "// script");
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3campaign.w3f",
				new MadeUpMapFiles.Out().i(1, 3, 6059).s("Own").s("").s("").s("").i(0, -1).s("").s("").i(-1).s("").i(0)
						.f(0, 0, 0).b(0, 0, 0, 0).i(0, 0).i(0).build());
		files.put(hero, bytes("classic hero"));
		files.put("_hd.w3mod\\" + hero, bytes("hd hero"));
		files.put("_de.w3mod\\" + hero, bytes("de hero"));
		final Path campaign = this.folder.resolve("own.w3n");
		Files.write(campaign, TestArchive.archive(files));
		War3Campaign.play(campaign.toFile());
		final String[] looks = { "classic", "hd", "de" };
		for (final GraphicsSet chosen : GraphicsSet.values()) {
			final DataTable ini = new DataTable(null);
			final DataSource data = GraphicsSettings.gameData(new FolderDataSource(game), ini, chosen);
			final War3Map mission = new War3Map(data, map.toFile());
			assertEquals(chosen, mission.getGraphics());
			assertEquals(looks[chosen.ordinal()], text(mission, FOOTMAN));
			assertEquals(looks[chosen.ordinal()] + " hero", text(mission, hero));
			assertEquals(looks[chosen.ordinal()] + " hero", text(mission.getCampaignContentsDataSource(), hero));
			// what every machine of a game has to have alike does not follow the look
			assertEquals("classic hero", text(mission.graphicsIndependent(), hero));
		}
	}
}
