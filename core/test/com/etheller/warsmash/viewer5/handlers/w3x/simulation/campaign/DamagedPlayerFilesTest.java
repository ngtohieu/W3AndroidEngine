package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.launcher.EngineSettings;
import com.etheller.warsmash.launcher.StorageRoot;

/**
 * What the game and the launcher keep of a player, with each file cut off or filled with zeros from any byte, written
 * by another build or by both programs at once: the last good state is read, and nothing unread is written over.
 */
class DamagedPlayerFilesTest {
	@TempDir
	File temp;

	private interface Step {
		void run() throws Exception;
	}

	@BeforeEach
	void profile() {
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(DamagedPlayerFilesTest.class.getClassLoader(),
				new Class[] { com.badlogic.gdx.Files.class }, (proxy, method, arguments) -> {
					if ("absolute".equals(method.getName()) || "local".equals(method.getName())) {
						return new FileHandle((String) arguments[0]);
					}
					throw new UnsupportedOperationException(method.getName());
				});
		StorageRoot.set(new File(this.temp, "root"));
		start();
	}

	@AfterEach
	void restore() {
		CCampaignProgress.setCustomCampaign(null);
		start();
		CCampaignProgress.setCampaignList(CCampaignProgress.CampaignList.COMBINED);
		StorageRoot.set(null);
		Gdx.files = null;
	}

	/** Another start of the program reads the files again. */
	private static void start() {
		CSaveStorage.finishSmallWrites();
		CCampaignProgress.forgetLoaded();
		CGameCache.forgetLoaded();
	}

	private File folder() {
		return new File(this.temp, "root/Save/Player");
	}

	private File file(final String name) {
		return new File(folder(), name);
	}

	/** Damages the file from each of its bytes on, and after that has the program write over it. */
	private static void damageEverywhere(final File file, final Object state, final Callable<?> read, final Step change)
			throws Exception {
		CSaveStorage.finishSmallWrites();
		final byte[] whole = Files.readAllBytes(file.toPath());
		for (final boolean zeros : new boolean[] { false, true }) {
			for (int at = 0; at < whole.length; at++) {
				final byte[] damaged = Arrays.copyOf(whole, at);
				Files.write(file.toPath(), zeros ? Arrays.copyOf(damaged, whole.length) : damaged);
				start();
				assertEquals(state, read.call(), (zeros ? "zeros from " : "cut at ") + at);
			}
		}
		final byte[] damaged = Arrays.copyOf(whole, whole.length / 2);
		Files.write(file.toPath(), damaged);
		start();
		read.call();
		change.run();
		CSaveStorage.finishSmallWrites();
		assertArrayEquals(damaged, Files.readAllBytes(new File(file.getPath() + ".unread").toPath()));
	}

	/** A later version's file is not understood, but it is there again when the player goes back to that version. */
	private static void newerVersion(final File file, final int newer, final Step change) throws Exception {
		final byte[] later = Files.readAllBytes(file.toPath());
		later[3] = (byte) newer;
		Files.write(file.toPath(), later);
		start();
		change.run();
		CSaveStorage.finishSmallWrites();
		boolean kept = false;
		for (final File other : file.getParentFile().listFiles()) {
			kept |= other.getName().startsWith(file.getName() + ".unread")
					&& Arrays.equals(later, Files.readAllBytes(other.toPath()));
		}
		assertTrue(kept, file.getName());
	}

	private static Object caches() {
		return new CGameCache("One.w3v").getInteger("m", "gold") + " " + new CGameCache("Two.w3v").getString("m", "name");
	}

	private static void storeGold(final int gold) {
		final CGameCache cache = new CGameCache("One.w3v");
		cache.storeInteger("m", "gold", gold);
		assertTrue(cache.save());
	}

	@Test
	void theGameCaches() throws Exception {
		new CGameCache("Two.w3v").storeString("m", "name", "Arthas");
		storeGold(100);
		storeGold(250);
		final File file = file("GameCaches.w3v");
		damageEverywhere(file, "250 Arthas", DamagedPlayerFilesTest::caches, () -> storeGold(300));
		start();
		assertEquals("300 Arthas", caches());
		newerVersion(file, 2, () -> storeGold(1));
	}

	private static Object progress() {
		return CCampaignProgress.isMissionAvailable(1, 2) + " " + CCampaignProgress.isMissionAvailable(1, 3) + " "
				+ CCampaignProgress.getDefaultDifficulty();
	}

	@Test
	void theCampaignProgress() throws Exception {
		CCampaignProgress.setMissionAvailable(1, 2, true);
		CCampaignProgress.setDefaultDifficulty(2);
		final Object state = progress();
		final File file = file("Campaigns.w3v");
		damageEverywhere(file, state, DamagedPlayerFilesTest::progress, () -> {
			// The launcher's own reading of the file, too.
			assertTrue(CCampaignProgress.readSnapshot(folder(), CCampaignProgress.CampaignList.COMBINED)
					.isMissionAvailable(1, 2));
			CCampaignProgress.setMissionAvailable(1, 3, true);
		});
		start();
		assertEquals("true true 2", progress());
		newerVersion(file, 7, () -> CCampaignProgress.setMissionAvailable(1, 4, true));
	}

	@Test
	void theProgressOfCustomCampaigns() throws Exception {
		CCampaignProgress.setCustomCampaign("first.w3n");
		CCampaignProgress.setCustomCampaignButtonVisible(2, true);
		CCampaignProgress.setCustomCampaign("second.w3n");
		CCampaignProgress.setCustomCampaignButtonVisible(1, true);
		final Callable<Object> read = () -> {
			final StringBuilder seen = new StringBuilder();
			for (final String key : new String[] { "first.w3n", "second.w3n" }) {
				CCampaignProgress.setCustomCampaign(key);
				seen.append(CCampaignProgress.isCustomCampaignButtonVisible(1))
						.append(CCampaignProgress.isCustomCampaignButtonVisible(2));
			}
			return seen.toString();
		};
		final File file = file(CCampaignProgress.CUSTOM_STORE_FILE);
		damageEverywhere(file, read.call(), read, () -> {
			assertEquals(2, CCampaignProgress.readCustomSnapshots(folder()).size());
			CCampaignProgress.setCustomCampaignButtonVisible(3, true);
		});
		newerVersion(file, 7, () -> CCampaignProgress.setCustomCampaignButtonVisible(4, true));
	}

	@Test
	void theCampaignsOpenedByHand() throws Exception {
		final HashSet<String> opened = new HashSet<>(Arrays.asList("Human", "Orc"));
		CampaignUnlock.write(folder(), opened);
		final File file = file(CampaignUnlock.FILE);
		damageEverywhere(file, opened, () -> CampaignUnlock.read(folder()),
				() -> CampaignUnlock.write(folder(), Collections.singleton("Human")));
		assertEquals(Collections.singleton("Human"), CampaignUnlock.read(folder()));
		newerVersion(file, 2, () -> CampaignUnlock.write(folder(), Collections.emptySet()));
		assertTrue(CampaignUnlock.read(folder()).isEmpty(), "taken back, they stay closed");
	}

	private EngineSettings settings() {
		return new EngineSettings(new File(this.temp, "root/Save"), "Player", new File(this.temp, "warsmash.ini"));
	}

	@Test
	void theOptions() throws Exception {
		settings().setNumber("musicVolume", 30);
		settings().setNumber("sound", 0);
		damageEverywhere(file("Options.dat"), "30 0",
				() -> settings().number("musicVolume", 40) + " " + settings().number("sound", 1),
				() -> settings().setNumber("sound", 1));
		assertEquals(30, settings().number("musicVolume", 40));
	}

	/** The game and the launcher each hold the settings while the other changes some. */
	@Test
	void oneProgramsOptionsDoNotUndoTheOthers() {
		settings().setNumber("musicVolume", 30);
		final EngineSettings game = settings();
		final EngineSettings launcher = settings();
		launcher.setNumber("musicVolume", 70);
		launcher.setNumber("frameCap", 60);
		game.setNumber("sound", 0);
		launcher.setNumber("frameCap", 90);
		assertEquals("70 90 0", settings().number("musicVolume", 0) + " " + settings().number("frameCap", 0) + " "
				+ settings().number("sound", 1));
	}

	private void released(final String name, final String base64) throws IOException {
		folder().mkdirs();
		Files.write(file(name).toPath(), Base64.getDecoder().decode(base64));
	}

	/** The bytes the released versions 0.5.67 to 0.6.29 wrote, which kept no copy and no checksum. */
	@Test
	void theFilesOfReleasedVersions() throws Exception {
		released("Campaigns.w3v",
				"AAAABgAAAAEACENPTUJJTkVEAAAAAQAAAAEAAAACAAAAAAAAAAAAAAAAAP//////////AAAAAAAAAAIA"
					+ "AAAAAAAAAE1FTlUAAAABAAhDT01CSU5FRAAAAAA=");
		released("CustomCampaigns.w3v",
				"AAAABgAAAAEACWZpcnN0LnczbgAAAAAAAAAAAAAAAAAAAAAA//////////8AAAAA/////wAAAAEAAAAC"
					+ "AAAAAA==");
		released("GameCaches.w3v",
				"AAAAAQAAAAEAB29uZS53M3YAAAABAAFtAAAAAQAEZ29sZAAAAAcAAAABAAFtAAAAAQABcj/AAAAAAAAB"
					+ "AAFtAAAAAQABYgEAAAABAAFtAAAAAQAEbmFtZQAGQXJ0aGFzAAAAAA==");
		released(CampaignUnlock.FILE, "AAAAAQAAAAIABUh1bWFuAANPcmM=");
		start();
		for (int round = 0; round < 2; round++) {
			assertTrue(CCampaignProgress.isMissionAvailable(1, 2));
			assertEquals(2, CCampaignProgress.getDefaultDifficulty());
			CCampaignProgress.setCustomCampaign("first.w3n");
			assertTrue(CCampaignProgress.isCustomCampaignButtonVisible(2));
			assertEquals(new HashSet<>(Arrays.asList("Human", "Orc")), CampaignUnlock.read(folder()));
			final CGameCache cache = new CGameCache("One.w3v");
			assertEquals(7, cache.getInteger("m", "gold"));
			assertEquals("Arthas", cache.getString("m", "name"));
			assertEquals(1.5f, cache.getReal("m", "r"));
			assertTrue(cache.getBoolean("m", "b"));
			// What this version writes over them holds the same.
			CCampaignProgress.setCustomCampaignButtonVisible(3, true);
			CCampaignProgress.setCustomCampaign(null);
			CCampaignProgress.setMissionAvailable(1, 3, true);
			cache.storeInteger("m", "lumber", 1);
			assertTrue(cache.save());
			CampaignUnlock.set(folder(), "Orc", true);
			start();
		}
		assertEquals(0, folder().list((folder, name) -> name.contains(".unread")).length);
	}

	/** A file of any build before the checksum, with nothing after its content. */
	@Test
	void theOptionsOfAnOlderBuild() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(1);
		out.writeUTF("sound");
		out.writeInt(0);
		folder().mkdirs();
		Files.write(file("Options.dat").toPath(), bytes.toByteArray());
		final EngineSettings settings = settings();
		assertEquals(0, settings.number("sound", 1));
		settings.setNumber("music", 0);
		assertEquals(0, settings().number("sound", 1));
		assertFalse(file("Options.dat.unread").exists());
	}

	@Test
	void theEngineConfiguration() throws IOException {
		final File ini = new File(this.temp, "warsmash.ini");
		// A folder's name in another character set than the file's.
		final byte[] before = "[DataSources]\nPath00=/games/\u00e9t\u00e9\n[Touch]\nA=1\n"
				.getBytes(StandardCharsets.ISO_8859_1);
		Files.write(ini.toPath(), before);
		settings().setTouch("B", "\u00fc");
		assertEquals("1", settings().touch("A", ""));
		assertEquals("\u00fc", settings().touch("B", ""));
		assertArrayEquals(before, Arrays.copyOf(Files.readAllBytes(ini.toPath()), before.length));
		assertEquals("[Touch]\nA=1\nB=\u00fc\n", EngineSettings.ownSections(ini));
	}

	@Test
	void theKeys() throws Exception {
		final File file = new File(this.temp, "root/CustomKeys.txt");
		file.getParentFile().mkdirs();
		final CustomKeys keys = new CustomKeys(false);
		keys.set("CmdMove", CustomKeys.HOTKEY, "G");
		keys.set("Ahea", CustomKeys.HOTKEY, "J");
		keys.write(file);
		damageEverywhere(file, "G J", () -> {
			final CustomKeys read = CustomKeys.read(file, false);
			return read.own("CmdMove", CustomKeys.HOTKEY) + " " + read.own("Ahea", CustomKeys.HOTKEY);
		}, () -> {
			final CustomKeys all = CustomKeys.read(file, false);
			all.clear();
			all.write(file);
		});
		assertTrue(CustomKeys.read(file, false).isEmpty(), "given back, the game's keys stay");
	}

	/** The keys' file is the player's to edit: what they take out at its end is no damage. */
	@Test
	void keysTakenOutByHandStayOut() throws IOException {
		final File file = new File(this.temp, "root/CustomKeys.txt");
		file.getParentFile().mkdirs();
		final CustomKeys keys = new CustomKeys(false);
		keys.set("Ahea", CustomKeys.HOTKEY, "J");
		keys.set("CmdMove", CustomKeys.HOTKEY, "G");
		keys.write(file);
		final String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
		Files.write(file.toPath(),
				text.replace("[CmdMove]\r\nHotkey=G\r\n\r\n", "").getBytes(StandardCharsets.UTF_8));
		assertEquals("J", CustomKeys.read(file, false).own("Ahea", CustomKeys.HOTKEY));
		assertEquals(null, CustomKeys.read(file, false).own("CmdMove", CustomKeys.HOTKEY));
	}

	@Test
	void theKeyLayout() throws IOException {
		final File keys = new File(this.temp, "CustomKeys.txt");
		assertTrue(CustomKeys.writeLayout(keys, true));
		for (final String damaged : new String[] { "", "gr", "\0\0\0\0" }) {
			Files.write(CustomKeys.layoutFile(keys).toPath(), damaged.getBytes(StandardCharsets.UTF_8));
			assertTrue(CustomKeys.gridLayout(keys, "grid"), "the engine's preference still knows it");
		}
	}
}
