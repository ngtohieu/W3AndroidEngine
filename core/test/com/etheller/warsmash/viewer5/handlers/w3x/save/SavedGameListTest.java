package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.SharedDataSource;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;

/** The launcher's list of saves tells which of them can be played on, and why another cannot. */
class SavedGameListTest {
	@TempDir
	File temp;
	private String profile = "Player";
	private GameCatalog catalog;

	@BeforeEach
	void open() throws IOException {
		final File data = new File(this.temp, "data");
		write(new File(data, "Maps/Here.w3x"), new byte[] { 1 });
		open(configuration(data), new FolderDataSource(data.toPath()));
	}

	private DataTable configuration(final File data) throws IOException {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nCount=1\nType00=Folder\nPath00=" + data.getPath()
				+ "\n[CustomContent]\nFolder=" + new File(this.temp, "content").getPath() + "\n")
						.getBytes(StandardCharsets.UTF_8)),
				true);
		return ini;
	}

	private void open(final DataTable ini, final DataSource data) {
		this.catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"), () -> this.profile,
				new File(this.temp, "maps.txt"), Runnable::run, data);
	}

	@AfterEach
	void close() {
		this.catalog.close();
		SavedGame.clearCheckedCache();
	}

	private static void write(final File file, final byte[] bytes) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), bytes);
	}

	private File save(final String name, final String map, final String campaign, final long time, final int positions)
			throws IOException {
		final SavedGame.Header header = new SavedGame.Header();
		header.mapFile = map;
		header.customCampaign = campaign;
		header.positions = new SavedScriptPositions.Table();
		final Map<String, SavedScriptPositions.Entry> scope = new LinkedHashMap<>();
		for (int i = 0; i < positions; i++) {
			scope.put("Trig_Some_Function_" + i, new SavedScriptPositions.Entry("Trig_Some_Function_" + i,
					"war3map.j", i * 7, 7, i, false));
		}
		header.positions.scopes.add(scope);
		header.positions.globalTypes.add(new LinkedHashMap<>());
		final File file = new File(this.temp, "Save/" + name + ".w3z");
		SaveFile.write(file, header);
		file.setLastModified(time);
		return file;
	}

	private List<GameCatalog.SaveEntry> list() throws InterruptedException {
		final AtomicReference<List<GameCatalog.SaveEntry>> answer = new AtomicReference<>();
		final CountDownLatch done = new CountDownLatch(1);
		this.catalog.saves(found -> {
			answer.set(found);
			done.countDown();
		});
		done.await();
		assertNotNull(answer.get());
		return answer.get();
	}

	private static GameCatalog.SaveEntry named(final List<GameCatalog.SaveEntry> saves, final String name) {
		return saves.stream().filter(entry -> entry.name.equals(name)).findFirst().get();
	}

	private static byte[] campaign() throws IOException {
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write("Tale".getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4 + 8 + 2 + 4 + 1 + 16 + 4 + 4]);
		info.write("\1\0\0\0\1\0\0\0One\0Start\0One.w3x\0".getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4]);
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3campaign.w3f", info.toByteArray());
		files.put("One.w3x", new byte[] { 1 });
		return TestArchive.archive(files);
	}

	/** The data on Android, and shared with the game as on the desktop. */
	@Test
	void aSaveGoesOnOnceItsMapIsBack() throws Exception {
		for (final boolean shared : new boolean[] { false, true }) {
			final File content = new File(this.temp, "content");
			final File map = new File(content, "Maps/Custom/Back.w3x");
			content.mkdirs();
			this.catalog.close();
			final DataTable ini = configuration(new File(this.temp, "data"));
			CustomContent.apply(ini);
			final DataSource data = WarsmashGdxMapScreen.parseDataSources(ini);
			open(ini, shared ? new SharedDataSource(data) : data);
			save("Player/back", "Maps\\Custom\\Back.w3x", null, 1_000_000, 0);
			assertFalse(named(list(), "back").loadable());
			write(map, new byte[] { 1 });
			assertTrue(named(list(), "back").loadable(), "shared: " + shared);
			assertTrue(map.delete());
		}
	}

	/** A file of the player's own is named, a map of the game itself is told as such. */
	@Test
	void theReasonNamesTheFileThatIsGone() throws Exception {
		final File tale = new File(this.temp, "content/Campaigns/Tale.w3n");
		write(tale, campaign());
		save("Player/data", "Maps\\FrozenThrone\\(2)Gone.w3x", null, 1_000_000, 0);
		save("Player/human", "Maps\\Campaign\\Human99.w3m", null, 1_000_000, 0);
		save("Player/custom", "Maps\\Custom\\Mine.w3x", null, 1_000_000, 0);
		save("Player/numbered", "maps/melee/sub/(4)Mine too.w3x", null, 1_000_000, 0);
		save("Player/received", "Maps/Download/(4)Received.w3x", null, 1_000_000, 0);
		save("Player/loose", "Maps\\Loose.w3x", null, 1_000_000, 0);
		save("Player/mine", new File(this.temp, "elsewhere/My map.w3x").getPath(), null, 1_000_000, 0);
		save("Player/windows", "D:\\Maps\\Theirs.w3m", null, 1_000_000, 0);
		save("Player/mission", "Two.w3x", tale.getPath(), 1_000_000, 0);
		save("Player/campaign", "One.w3x", "/before/Other.w3n", 1_000_000, 0);
		write(new File(this.temp, "Save/Player/cut.w3z"), new byte[20]);
		final List<GameCatalog.SaveEntry> saves = list();
		final LauncherText.Source words = (name, values) -> name + Arrays.toString(values);
		assertEquals("map_issue_missing[]", named(saves, "data").reasonText(words));
		assertEquals("map_issue_missing[]", named(saves, "human").reasonText(words));
		assertEquals("game_save_map_missing[Mine.w3x]", named(saves, "custom").reasonText(words));
		assertEquals("game_save_map_missing[(4)Mine too.w3x]", named(saves, "numbered").reasonText(words));
		assertEquals("game_save_map_missing[(4)Received.w3x]", named(saves, "received").reasonText(words));
		assertEquals("game_save_map_missing[Loose.w3x]", named(saves, "loose").reasonText(words));
		assertEquals("game_save_map_missing[My map.w3x]", named(saves, "mine").reasonText(words));
		assertEquals("game_save_map_missing[Theirs.w3m]", named(saves, "windows").reasonText(words));
		assertEquals("map_issue_missing[]", named(saves, "mission").reasonText(words));
		assertEquals("game_save_map_missing[Other.w3n]", named(saves, "campaign").reasonText(words));
		assertEquals("game_save_damaged[]", named(saves, "cut").reasonText(words));
	}

	@Test
	void theNewestOfTheProfileIsFirst() throws Exception {
		save("Player/old", "Maps\\Here.w3x", null, 1_000_000, 0);
		save("Player/new", "Maps\\Here.w3x", null, 3_000_000, 0);
		save("Ann/newer", "Maps\\Here.w3x", null, 5_000_000, 0);
		List<GameCatalog.SaveEntry> saves = list();
		assertEquals(2, saves.size());
		assertEquals("new", saves.get(0).name);
		this.profile = "Ann";
		saves = list();
		assertEquals(1, saves.size());
		assertEquals("newer", saves.get(0).name);
	}

	@Test
	void aSaveWhoseMapOrCampaignIsGoneCannotBeLoaded() throws Exception {
		final File tale = new File(this.temp, "content/Campaigns/Tale.w3n");
		write(tale, campaign());
		write(new File(this.temp, "content/Campaigns/Broken.w3n"), new byte[2000]);
		final File mine = new File(this.temp, "elsewhere/Mine.w3x");
		write(mine, new byte[] { 1 });
		save("Player/here", "Maps\\Here.w3x", null, 1_000_000, 0);
		save("Player/gone", "Maps\\Gone.w3x", null, 1_000_000, 0);
		save("Player/file", mine.getPath(), null, 1_000_000, 0);
		save("Player/tale", "One.w3x", tale.getPath(), 1_000_000, 0);
		save("Player/moved", "One.w3x", "/before/Tale.w3n", 1_000_000, 0);
		save("Player/mission", "Two.w3x", tale.getPath(), 1_000_000, 0);
		save("Player/campaign", "One.w3x", "/before/Other.w3n", 1_000_000, 0);
		save("Player/broken", "One.w3x", "/before/Broken.w3n", 1_000_000, 0);
		write(new File(this.temp, "Save/Player/cut.w3z"), new byte[20]);
		List<GameCatalog.SaveEntry> saves = list();
		for (final String name : new String[] { "here", "file", "tale", "moved" }) {
			assertTrue(named(saves, name).loadable(), name);
			assertNull(named(saves, name).reason(), name);
		}
		for (final String name : new String[] { "gone", "mission", "campaign", "broken" }) {
			assertFalse(named(saves, name).loadable(), name);
			assertEquals(MapIssue.MISSING.message, named(saves, name).reason(), name);
		}
		assertEquals("game_save_damaged", named(saves, "cut").reason());

		assertTrue(tale.delete());
		assertTrue(mine.delete());
		saves = list();
		assertFalse(named(saves, "tale").loadable());
		assertFalse(named(saves, "file").loadable());
		write(tale, campaign());
		assertTrue(named(list(), "tale").loadable());
	}

	@Test
	void aSaveWrittenOverIsReadAgain() throws Exception {
		save("Player/quick", "Maps\\Here.w3x", null, 1_000_000, 0);
		assertTrue(list().get(0).loadable());
		save("Player/quick", "Maps\\Gone.w3x", null, 2_000_000, 0);
		assertEquals("Maps\\Gone.w3x", list().get(0).mapFile);
		assertFalse(list().get(0).loadable());
	}

	@Test
	void fiveHundredSavesAreListedNewestFirstEachTime() throws Exception {
		for (int i = 0; i < 500; i++) {
			save("Player/" + i, "Maps\\Here.w3x", null, 1_000_000 + (i * 1000L), 10);
		}
		for (int read = 0; read < 2; read++) {
			final List<GameCatalog.SaveEntry> saves = list();
			assertEquals(500, saves.size());
			for (int i = 0; i < 500; i++) {
				assertEquals(Integer.toString(499 - i), saves.get(i).name);
				assertEquals("Maps\\Here.w3x", saves.get(i).mapFile);
				assertTrue(saves.get(i).loadable());
			}
		}
	}
}
