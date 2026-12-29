package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.launcher.ProfileProgress;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.testing.OwnTime;
import com.etheller.warsmash.util.ProgramLockTest;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/**
 * Two programs play and look after one profile at once: neither takes back what the other has written, and a file
 * that the other does not let go of neither holds up a game nor changes it.
 */
public class TwoProgramsProfileTest {
	private static final int CHANGES = 25;
	private static final String[] FILES = { "Campaigns.w3v", CCampaignProgress.CUSTOM_STORE_FILE, "GameCaches.w3v" };

	@TempDir
	File temp;

	private static void open(final File root) {
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(TwoProgramsProfileTest.class.getClassLoader(),
				new Class[] { com.badlogic.gdx.Files.class },
				(proxy, method, arguments) -> new FileHandle((String) arguments[0]));
		StorageRoot.set(root);
	}

	/** One of the programs: reads everything, and once the other has too, makes changes of its own. */
	public static void main(final String[] arguments) throws Exception {
		final File root = new File(arguments[0]);
		final int own = Integer.parseInt(arguments[1]);
		open(root);
		final File profile = new File(root, "Save/Player");
		final File keysFile = new File(root, CustomKeys.FILE);
		final File progressFile = new File(profile, ProfileProgress.FILE);
		CCampaignProgress.isMissionAvailable(0, 0);
		final CGameCache cache = new CGameCache("Campaigns.w3v");
		final CustomKeys keys = CustomKeys.read(keysFile, false);
		final ProfileProgress progress = ProfileProgress.load(progressFile, Collections.emptyList(),
				new ProfileProgress.Inputs());
		System.out.println("read");
		System.in.read();
		for (int i = 0; i < CHANGES; i++) {
			CCampaignProgress.setCustomCampaign(null);
			CCampaignProgress.setMissionAvailable(own, i, true);
			CCampaignProgress.setCustomCampaign("campaign" + own);
			CCampaignProgress.setCustomCampaignButtonVisible(i, true);
			cache.storeInteger("shared", own + "-" + i, i + 1);
			cache.save();
			keys.set("A" + own + i, CustomKeys.HOTKEY, "G");
			keys.write(keysFile);
			progress.pending.add("level:" + own + i);
			progress.unseen.add((own * 1000) + i);
			progress.write(progressFile);
			CampaignUnlock.set(profile, own + "-" + i, true);
			Thread.sleep(2);
		}
		CSaveStorage.finishSmallWrites();
		System.out.println("done");
	}

	@BeforeEach
	void profile() {
		open(new File(this.temp, "root"));
		CCampaignProgress.setCustomCampaign(null);
		CCampaignProgress.forgetLoaded();
		CGameCache.forgetLoaded();
	}

	@AfterEach
	void restore() {
		CSaveStorage.finishSmallWrites();
		CCampaignProgress.setCustomCampaign(null);
		CCampaignProgress.forgetLoaded();
		CGameCache.forgetLoaded();
		CSaveStorage.finishSmallWrites();
		StorageRoot.set(null);
		Gdx.files = null;
	}

	private File folder() {
		return new File(this.temp, "root/Save/Player");
	}

	@Test
	void neitherTakesBackWhatTheOtherWrote() throws Exception {
		final List<Process> programs = new ArrayList<>();
		try {
			for (final String own : new String[] { "1", "2" }) {
				programs.add(ProgramLockTest.start(TwoProgramsProfileTest.class,
						new File(this.temp, "root").getPath(), own));
			}
			for (final Process program : programs) {
				assertEquals("read", ProgramLockTest.firstLine(program));
			}
			for (final Process program : programs) {
				program.getOutputStream().write('\n');
				program.getOutputStream().flush();
			}
			for (final Process program : programs) {
				assertEquals("done", ProgramLockTest.firstLine(program));
				program.waitFor();
			}
		}
		finally {
			for (final Process program : programs) {
				program.destroyForcibly();
			}
		}
		final CustomKeys keys = CustomKeys.read(new File(this.temp, "root/" + CustomKeys.FILE), false);
		final ProfileProgress progress = ProfileProgress.fromJson(new String(
				Files.readAllBytes(new File(folder(), ProfileProgress.FILE).toPath()), StandardCharsets.UTF_8), false);
		final CGameCache cache = new CGameCache("Campaigns.w3v");
		final List<String> lost = new ArrayList<>();
		for (int own = 1; own <= 2; own++) {
			for (int i = 0; i < CHANGES; i++) {
				CCampaignProgress.setCustomCampaign(null);
				check(CCampaignProgress.isMissionAvailable(own, i), "mission", own, i, lost);
				CCampaignProgress.setCustomCampaign("campaign" + own);
				check(CCampaignProgress.isCustomCampaignButtonVisible(i), "button", own, i, lost);
				check(cache.getInteger("shared", own + "-" + i) != null, "cache", own, i, lost);
				check(keys.isOwn("A" + own + i, CustomKeys.HOTKEY), "key", own, i, lost);
				check(progress.pending.contains("level:" + own + i), "notice", own, i, lost);
				check(progress.unseen.contains((own * 1000) + i), "unseen", own, i, lost);
				check(CampaignUnlock.read(folder()).contains(own + "-" + i), "opened", own, i, lost);
			}
		}
		assertEquals(Collections.emptyList(), lost);
		assertTrue(new File(folder(), "Campaigns.w3v.bak").isFile());
		assertTrue(new File(folder(), "GameCaches.w3v.bak").isFile());
	}

	private static void check(final boolean there, final String what, final int own, final int i,
			final List<String> lost) {
		if (!there) {
			lost.add(what + " " + own + "-" + i);
		}
	}

	private List<Object> game() {
		final List<Object> seen = new ArrayList<>();
		final CGameCache cache = new CGameCache("Campaigns.w3v");
		seen.add(cache.getInteger("m", "gold"));
		cache.storeInteger("m", "gold", 100);
		cache.storeInteger("m", "gone", 1);
		seen.add(cache.save());
		cache.storeInteger("m", "gold", 200);
		CGameCache.reloadAllFromDisk();
		seen.add(cache.getInteger("m", "gold"));
		cache.flushInteger("m", "gone");
		seen.add(cache.save());
		CCampaignProgress.setMissionAvailable(1, 2, true);
		CCampaignProgress.setDefaultDifficulty(2);
		// The next map starts from what was saved.
		CGameCache.dropUnsaved();
		seen.add(new CGameCache("campaigns.w3v").getInteger("m", "gold"));
		seen.add(new CGameCache("campaigns.w3v").getInteger("m", "gone"));
		seen.add(CCampaignProgress.isMissionAvailable(1, 2));
		seen.add(CCampaignProgress.getDefaultDifficulty());
		return seen;
	}

	@Test
	void aFileTheOtherDoesNotLetGoOfNeitherHoldsUpAGameNorChangesIt() throws Exception {
		final List<Object> free = game();
		CSaveStorage.finishSmallWrites();
		for (final File file : folder().listFiles()) {
			assertTrue(file.delete());
		}
		CGameCache.forgetLoaded();
		CCampaignProgress.forgetLoaded();
		final List<Process> holders = new ArrayList<>();
		try {
			for (final String name : FILES) {
				holders.add(ProgramLockTest.start(ProgramLockTest.class, "hold", new File(folder(), name).getPath()));
				assertEquals("held", ProgramLockTest.firstLine(holders.get(holders.size() - 1)));
			}
			final long before = OwnTime.waits();
			assertEquals(free, game());
			final long waits = OwnTime.waits() - before;
			assertTrue(waits < 10, "the game waited " + waits + " times");
			CSaveStorage.finishSmallWrites();
			assertFalse(new File(folder(), "GameCaches.w3v").exists());
			// Also after the write was given up the game goes on with what it saved.
			assertEquals(100, new CGameCache("campaigns.w3v").getInteger("m", "gold"));
		}
		finally {
			for (final Process holder : holders) {
				holder.destroyForcibly().waitFor();
			}
		}
		CGameCache.dropUnsaved();
		CCampaignProgress.setMissionAvailable(1, 3, true);
		CSaveStorage.finishSmallWrites();
		final CCampaignProgress.Snapshot progress = CCampaignProgress.readSnapshot(folder(),
				CCampaignProgress.CampaignList.COMBINED);
		assertTrue(progress.isMissionAvailable(1, 2) && progress.isMissionAvailable(1, 3));
		assertTrue(new File(folder(), "GameCaches.w3v").isFile(), "written with the next map");
	}

	/** What one takes away stays away, and what it never knew of stays. */
	@Test
	void aChangeOfOneGoesOverTheFileOfTheOther() throws IOException {
		final CGameCache cache = new CGameCache("One.w3v");
		cache.storeInteger("m", "mine", 1);
		cache.storeInteger("m", "kept", 1);
		cache.save();
		CCampaignProgress.setMissionAvailable(1, 1, true);
		CCampaignProgress.setDefaultDifficulty(1);
		CSaveStorage.finishSmallWrites();

		final Process other = ProgramLockTest.start(Other.class, new File(this.temp, "root").getPath());
		assertEquals("done", ProgramLockTest.firstLine(other));

		cache.flushInteger("m", "mine");
		cache.storeInteger("m", "new", 1);
		cache.save();
		CCampaignProgress.setMissionAvailable(1, 1, false);
		CCampaignProgress.setCampaignAvailable(4, true);
		CSaveStorage.finishSmallWrites();
		CGameCache.forgetLoaded();
		CCampaignProgress.forgetLoaded();
		final CGameCache read = new CGameCache("One.w3v");
		assertNull(read.getInteger("m", "mine"));
		assertEquals(5, read.getInteger("m", "kept"));
		assertEquals(1, read.getInteger("m", "new"));
		assertEquals("other", new CGameCache("Two.w3v").getString("m", "name"));
		assertFalse(CCampaignProgress.isMissionAvailable(1, 1));
		assertTrue(CCampaignProgress.isMissionAvailable(9, 9));
		assertTrue(CCampaignProgress.isCampaignAvailable(4));
		assertEquals(2, CCampaignProgress.getDefaultDifficulty());
	}

	/** The missions of a custom campaign are known by their maps, beside the buttons they had. */
	@Test
	void aCustomCampaignKeepsTheMapsThatBothWon() throws Exception {
		CCampaignProgress.setCustomCampaign("both.w3n");
		CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 0, "One.w3x", 1);
		CSaveStorage.finishSmallWrites();

		final Process other = ProgramLockTest.start(OtherCampaign.class, new File(this.temp, "root").getPath());
		assertEquals("done", ProgramLockTest.firstLine(other));

		CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 2, "Three.w3x", 0);
		assertEquals("One.w3x 2, Two.w3x 1, Three.w3x 0", wonMaps("both.w3n"));
		assertEquals("Else.w3x 1", wonMaps("other.w3n"));
	}

	/** The maps won with their difficulties, read from the file at places where no button tells of them. */
	private String wonMaps(final String campaign) {
		final CCampaignProgress.Snapshot written = CCampaignProgress.readCustomSnapshots(folder()).get(campaign);
		final String[] maps = { "One.w3x", "Two.w3x", "Three.w3x", "Else.w3x" };
		final List<String> moved = new ArrayList<>(Collections.nCopies(20, "Other.w3x"));
		Collections.addAll(moved, maps);
		final CCampaignProgress.Snapshot progress = written.ofMaps(moved);
		final List<String> won = new ArrayList<>();
		for (int i = 0; i < maps.length; i++) {
			if (progress.isMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 20 + i)) {
				won.add(maps[i] + " " + progress.getMissionWonDifficulty(CampaignCatalog.CUSTOM_CAMPAIGN, 20 + i));
			}
		}
		return String.join(", ", won);
	}

	public static final class OtherCampaign {
		public static void main(final String[] arguments) {
			open(new File(arguments[0]));
			CCampaignProgress.setCustomCampaign("both.w3n");
			CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 0, "One.w3x", 2);
			CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 1, "Two.w3x", 1);
			CCampaignProgress.setCustomCampaign("other.w3n");
			CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 0, "Else.w3x", 1);
			CSaveStorage.finishSmallWrites();
			System.out.println("done");
		}
	}

	public static final class Other {
		public static void main(final String[] arguments) {
			open(new File(arguments[0]));
			final CGameCache one = new CGameCache("One.w3v");
			one.storeInteger("m", "kept", 5);
			new CGameCache("Two.w3v").storeString("m", "name", "other");
			one.save();
			CCampaignProgress.setMissionAvailable(9, 9, true);
			CCampaignProgress.setDefaultDifficulty(2);
			CSaveStorage.finishSmallWrites();
			System.out.println("done");
		}
	}

	/** Other game data have campaign lists of their own; what is reached in one is neither lowered nor dropped. */
	@Test
	void theProgressOfEachListOutlivesTheOthers() {
		final CCampaignProgress.CampaignList[] lists = { CCampaignProgress.CampaignList.COMBINED,
				CCampaignProgress.CampaignList.FROZEN_THRONE, CCampaignProgress.CampaignList.REIGN_OF_CHAOS };
		try {
			CCampaignProgress.setMissionWon(1, 4, 2);
			CCampaignProgress.setMissionAvailable(1, 5, true);
			CampaignUnlock.set(folder(), "OrcEx", true);
			CCampaignProgress.setCustomCampaign("own.w3n");
			CCampaignProgress.setCustomMissionWon(1000, 3, "own04.w3x", 1);
			CCampaignProgress.setCustomCampaign(null);
			for (int i = 1; i <= lists.length; i++) {
				CSaveStorage.finishSmallWrites();
				CCampaignProgress.forgetLoaded();
				CCampaignProgress.setCampaignList(lists[i % lists.length]);
				if (i < lists.length) {
					assertFalse(CCampaignProgress.isMissionAvailable(1, 5));
					CCampaignProgress.setMissionWon(1, 4, 0);
					CCampaignProgress.setCustomCampaign("own.w3n");
					CCampaignProgress.setCustomMissionWon(1000, 3, "own04.w3x", 0);
					CCampaignProgress.setCustomCampaign(null);
					CampaignUnlock.set(folder(), "Human", true);
				}
			}
			assertTrue(CCampaignProgress.isMissionAvailable(1, 5));
			final CCampaignProgress.Snapshot first = CCampaignProgress.readSnapshot(folder(), lists[0]);
			assertEquals(2, first.getMissionWonDifficulty(1, 4));
			assertEquals(1, CCampaignProgress.readCustomSnapshots(folder()).get("own.w3n").getMissionWonDifficulty(1000, 3));
			assertEquals("[Human, OrcEx]", CampaignUnlock.read(folder()).toString());
		}
		finally {
			CCampaignProgress.setCampaignList(lists[0]);
		}
	}
}
