package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.MapListContainer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/** What the launcher's lists make of files that are named like the player's and are none, or only half of one. */
class BrokenFilesListTest {
	/** Android's half-copied and deleted files, and what macOS writes beside a file on a foreign disk. */
	private static final String[] HIDDEN = { ".pending-1700000000-", ".trashed-1700000000-", "._" };
	@TempDir
	File temp;
	private File content;
	private GameCatalog catalog;
	private com.badlogic.gdx.Files filesBefore;

	@BeforeEach
	void open() throws IOException {
		this.content = new File(this.temp, "content");
		final File data = new File(this.temp, "data");
		write(new File(data, "UI/war3skins.txt"), "[Main]\r\nSkins=Human\r\n[Default]\r\nCampaignFile=UI\\List.txt\r\n[Human]\r\n"
				.getBytes(StandardCharsets.UTF_8));
		write(new File(data, "UI/List.txt"), ("[Index]\r\nCampaignList=\"Human\"\r\n[Human]\r\nHeader=\"One\"\r\n"
				+ "Name=\"One\"\r\nDefaultOpen=1\r\nMission0=\"One\",\"One\",\"One.w3m\"\r\n")
						.getBytes(StandardCharsets.UTF_8));
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nCount=1\nType00=Folder\nPath00=" + data.getPath()
				+ "\n[CustomContent]\nFolder=" + this.content.getPath() + "\n").getBytes(StandardCharsets.UTF_8)),
				true);
		this.filesBefore = Gdx.files;
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(BrokenFilesListTest.class.getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class }, (proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(this.temp);
		this.catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "maps.txt"), Runnable::run, new FolderDataSource(data.toPath()));
	}

	@AfterEach
	void close() {
		this.catalog.close();
		StorageRoot.set(null);
		Gdx.files = this.filesBefore;
	}

	private static <T> T answer(final Consumer<Consumer<T>> question) throws InterruptedException {
		final AtomicReference<T> answer = new AtomicReference<>();
		question.accept(answer::set);
		Waiting.until(() -> answer.get() != null);
		assertNotNull(answer.get());
		return answer.get();
	}

	private void write(final File file, final byte[] bytes) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), bytes);
	}

	@Test
	void hiddenFilesAreNoSaves() throws Exception {
		final File folder = new File(this.temp, "Save/Player");
		write(new File(folder, "Mine.w3z"), new byte[20]);
		for (final String hidden : HIDDEN) {
			write(new File(folder, hidden + "Mine.w3z"), new byte[20]);
		}
		final List<GameCatalog.SaveEntry> saves = answer(this.catalog::saves);
		assertEquals(1, saves.size());
		assertEquals("Mine", saves.get(0).name);
		CSaveStorage.setProfile("Player");
		assertEquals(Arrays.asList("Mine"), CSaveStorage.savedGameNames());
	}

	/** A dot in front of a name does not make a file somebody else's. */
	@Test
	void thePlayersOwnFilesWithADotInFrontAreListed() throws Exception {
		write(new File(this.temp, "Save/Player/.Mine.w3z"), new byte[20]);
		write(new File(this.temp, GameReplays.FOLDER + "/.Mine" + GameReplays.EXTENSION), new byte[20]);
		write(new File(this.content, "Maps/Custom/.x.w3x"), new byte[20]);
		write(new File(this.content, "Campaigns/.c.w3n"), new byte[20]);
		assertEquals(1, answer(this.catalog::saves).size());
		assertEquals(1, answer(this.catalog::replays).size());
		assertEquals(1, MapListContainer.listedMaps(new FolderDataSource(this.content.toPath())).size());
		assertEquals(1, CustomCampaigns.list(this.content).size());
	}

	@Test
	void hiddenFilesAreNoReplays() throws Exception {
		final File folder = new File(this.temp, GameReplays.FOLDER);
		for (final String extension : new String[] { GameReplays.EXTENSION, ".w3g" }) {
			write(new File(folder, "Mine" + extension), new byte[20]);
			for (final String hidden : HIDDEN) {
				write(new File(folder, hidden + "Mine" + extension), new byte[20]);
			}
		}
		final List<GameCatalog.ReplayEntry> replays = answer(this.catalog::replays);
		assertEquals(2, replays.size());
		for (final GameCatalog.ReplayEntry entry : replays) {
			assertEquals("Mine", entry.name);
		}
	}

	@Test
	void hiddenFilesAreNoMapsAndNoCampaigns() throws Exception {
		for (final String name : new String[] { "", HIDDEN[0], HIDDEN[1], HIDDEN[2] }) {
			write(new File(this.content, "Maps/Custom/" + name + "a.w3x"), new byte[20]);
			write(new File(this.content, "Maps/Custom/" + name + "b.w3x/war3map.w3i"), new byte[20]);
			write(new File(this.content, "Campaigns/" + name + "c.w3n"), new byte[20]);
		}
		assertEquals(2, MapListContainer.listedMaps(new FolderDataSource(this.content.toPath())).size());
		assertEquals(1, CustomCampaigns.list(this.content).size());
	}

	private static byte[] campaign(final String name, final boolean mission) throws IOException {
		return campaign(name, mission, "", null);
	}

	private static byte[] campaign(final String name, final boolean mission, final String pictureName,
			final byte[] picture) throws IOException {
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write(name.getBytes(StandardCharsets.UTF_8));
		// the end of the name, no difficulty, author and description, the picture, then all the fields up to the lists
		info.write(new byte[4 + 8 + 1]);
		info.write(pictureName.getBytes(StandardCharsets.UTF_8));
		info.write(new byte[1 + 4 + 1 + 16 + 4 + 4]);
		info.write(new byte[] { (byte) (mission ? 1 : 0), 0, 0, 0 });
		if (mission) {
			info.write("\1\0\0\0One\0Start\0One.w3x\0".getBytes(StandardCharsets.UTF_8));
		}
		info.write(new byte[4]);
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3campaign.w3f", info.toByteArray());
		if (picture != null) {
			files.put(pictureName, picture);
		}
		return TestArchive.archive(files);
	}

	@Test
	void aFullFolderOfCampaignsKeepsItsOrder() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		final List<String> names = new ArrayList<>();
		for (int i = 0; i < 100; i++) {
			final String name = "Campaign " + (100 + i);
			names.add(name);
			write(new File(folder, name + ".w3n"), campaign(name, true));
		}
		write(new File(folder, "Damaged.w3n"), campaign("Unread picture", true, "own.blp", new byte[40]));
		write(new File(folder, "Plain.w3n"), campaign("Plain", true));
		names.add("Unread picture");
		names.add("Plain");
		assertEquals(names, campaignNames());
	}

	private List<String> campaignNames() throws Exception {
		final GameCatalog.Campaigns campaigns = answer(this.catalog::campaigns);
		final List<String> names = new ArrayList<>();
		for (final CampaignCatalog.Entry entry : campaigns.custom) {
			names.add(entry.getData().getName());
		}
		return names;
	}

	@Test
	void aCampaignWithoutMissionsIsLeftOutAndOneWithoutANameShowsItsFile() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		write(new File(folder, "a.w3n"), campaign("Named", true));
		write(new File(folder, "b.w3n"), campaign("Nothing to play", false));
		write(new File(folder, "c.w3n"), campaign("", true));
		write(new File(folder, "d.w3n"), campaign("TRIGSTR_001", true));
		write(new File(folder, "e.w3n"), new byte[2000]);
		assertEquals(Arrays.asList("Named", "c.w3n", "d.w3n"), campaignNames());
	}

	private GameCatalog.LaunchCheck check(final LaunchRequest request) throws Exception {
		return answer(done -> this.catalog.launchCheck(request, done));
	}

	private void assertChecks(final LaunchRequest request, final boolean gone, final boolean changed) throws Exception {
		final GameCatalog.LaunchCheck check = check(request);
		assertEquals(gone, check.gone);
		assertEquals(changed, check.changed);
		assertEquals(!gone && !changed, check.ready());
	}

	/** Another launcher, the running game or a file manager may have touched a file since its list was read. */
	@Test
	void whatIsStartedIsLookedAtAsItIsNow() throws Exception {
		final File save = new File(this.temp, "Save/Player/Mine.w3z");
		write(save, new byte[20]);
		final GameCatalog.SaveEntry saveEntry = answer(this.catalog::saves).get(0);
		final LaunchRequest load = LaunchRequest.load(saveEntry, null);
		assertChecks(load, false, false);
		write(save, new byte[21]);
		assertChecks(load, false, true);
		assertChecks(LaunchRequest.load(GameCatalog.saveNamed(answer(this.catalog::saves), "Mine"), null), false, false);
		assertTrue(save.delete());
		assertChecks(load, true, false);
		assertEquals(null, GameCatalog.saveNamed(answer(this.catalog::saves), "Mine"));

		final File replay = new File(this.temp, GameReplays.FOLDER + "/Game" + GameReplays.EXTENSION);
		write(replay, new byte[20]);
		final List<GameCatalog.ReplayEntry> replays = answer(this.catalog::replays);
		final LaunchRequest play = LaunchRequest.replay(replays.get(0));
		assertChecks(play, false, false);
		assertEquals(replays.get(0), GameCatalog.replayOf(replays, play.replayFile));
		assertTrue(replay.setLastModified(1_000_000_000_000L));
		assertChecks(play, false, true);
		assertTrue(replay.delete());
		assertChecks(play, true, false);
	}

	/** As some versions of Android have it, whose File tells whole seconds and whose attributes tell more. */
	private static final class CoarseFile extends File {
		private static final long serialVersionUID = 1L;

		CoarseFile(final File file) {
			super(file.getPath());
		}

		@Override
		public long lastModified() {
			return (super.lastModified() / 1000) * 1000;
		}
	}

	@Test
	void theTimeOfAFileIsAskedInOneWayOnly() throws Exception {
		final File save = new File(this.temp, "Save/Player/Mine.w3z");
		write(save, new byte[20]);
		assertTrue(save.setLastModified(1_000_000_000_123L));
		final LaunchRequest load = LaunchRequest.load(answer(this.catalog::saves).get(0), null);
		load.chosen = new CoarseFile(save);
		assertChecks(load, false, false);

		final DataSource data = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> method.getName().equals("fileOnDisk") ? load.chosen : true);
		assertEquals(save.getPath() + "|20:1000000000123", MapListCache.fileStamp(data, "Mine.w3x", ""));
	}

	/** A file that is another one at every look, as one being written: its list is read again once for a start. */
	@Test
	void aStartIsSentBackToItsListOnlyOnce() throws Exception {
		final File save = new File(this.temp, "Save/Player/Mine.w3z");
		write(save, new byte[20]);
		final LaunchRequest load = LaunchRequest.load(answer(this.catalog::saves).get(0), null);
		write(save, new byte[21]);
		assertChecks(load, false, true);
		final LaunchRequest anew = LaunchRequest.load(answer(this.catalog::saves).get(0), null);
		write(save, new byte[22]);
		assertChecks(anew, false, false);
		assertChecks(anew, false, true);
	}

	@Test
	void aMapOrACampaignThatIsGoneOrAnotherOneIsNotStarted() throws Exception {
		final File map = new File(this.content, "Maps/Custom/A.w3x");
		final Map<String, byte[]> files = DamagedMapTest.files();
		files.put("war3map.w3e", new byte[] { 1 });
		write(map, TestArchive.archive(files));
		final GameCatalog.MapDetails details = answer(
				done -> this.catalog.mapDetails(map.getAbsolutePath(), done));
		final CustomGame lobby = new CustomGame();
		lobby.chooseSlots(details);
		final LaunchRequest custom = lobby.request(details);
		assertChecks(custom, false, false);
		assertTrue(map.setLastModified(1_000_000_000_000L));
		assertChecks(custom, false, true);
		assertTrue(map.delete());
		assertChecks(custom, true, false);

		final File campaign = new File(this.content, "Campaigns/a.w3n");
		write(campaign, campaign("Named", true, "One.w3x", new byte[40]));
		final CampaignCatalog.Entry entry = answer(this.catalog::campaigns).custom.get(0);
		final LaunchRequest mission = LaunchRequest.customMission(entry, 0, "normal");
		assertChecks(mission, false, false);
		write(campaign, campaign("Named", true));
		assertChecks(mission, false, true);
		assertTrue(campaign.delete());
		assertChecks(mission, true, false);
	}

	/** The bytes are other ones of the same size and time, which only reading the file again would notice. */
	private void spoil(final File file) throws IOException {
		final long time = file.lastModified();
		write(file, new byte[(int) file.length()]);
		assertTrue(file.setLastModified(time));
	}

	/** A page that is opened or comes back asks again; what is as it was is neither read nor drawn again. */
	@Test
	void whatAnotherLauncherAddsIsFoundWithoutReadingTheRestAgain() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		final File first = new File(folder, "a.w3n");
		write(first, campaign("First", true));
		write(new File(folder, "broken.w3n"), new byte[2000]);
		final GameCatalog.Campaigns read = answer(this.catalog::campaigns);
		assertSame(read, answer(this.catalog::campaigns));
		spoil(first);
		write(new File(folder, "b.w3n"), campaign("Second", true));
		final GameCatalog.Campaigns added = answer(this.catalog::campaigns);
		assertEquals(2, added.custom.size());
		assertSame(read.custom.get(0), added.custom.get(0));
		assertEquals("Second", added.custom.get(1).getData().getName());
		assertTrue(new File(folder, "b.w3n").delete());
		assertEquals(1, answer(this.catalog::campaigns).custom.size());
		// The progress of the profile is part of what the page shows.
		com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CampaignUnlock
				.set(new File(this.temp, "Save/Player"), "Human", true);
		assertNotSame(added, answer(this.catalog::campaigns));

		final File save = new File(this.temp, "Save/Player/Mine.w3z");
		write(save, new byte[20]);
		final List<GameCatalog.SaveEntry> saves = answer(this.catalog::saves);
		assertTrue(GameCatalog.sameSaves(saves, answer(this.catalog::saves)));
		write(new File(this.temp, "Save/Player/Other.w3z"), new byte[20]);
		assertFalse(GameCatalog.sameSaves(saves, answer(this.catalog::saves)));
		final List<GameCatalog.ReplayEntry> replays = answer(this.catalog::replays);
		assertTrue(GameCatalog.sameReplays(replays, answer(this.catalog::replays)));
		write(new File(this.temp, GameReplays.FOLDER + "/Game" + GameReplays.EXTENSION), new byte[20]);
		assertFalse(GameCatalog.sameReplays(replays, answer(this.catalog::replays)));

		final File map = new File(this.content, "Maps/Custom/A.w3x");
		write(map, TestArchive.archive(DamagedMapTest.files()));
		final GameCatalog.MapDetails details = answer(
				done -> this.catalog.mapDetails(map.getAbsolutePath(), done));
		assertTrue(answer((Consumer<Boolean> done) -> this.catalog.holds(details, done)));
		assertTrue(map.setLastModified(1_000_000_000_000L));
		assertFalse(answer((Consumer<Boolean> done) -> this.catalog.holds(details, done)));
	}
}
