package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.CampaignResult;
import com.etheller.warsmash.launcher.FileFolders;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMenuData;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * A custom campaign keeps its own progress apart from the game's campaigns, by its file: its scripts show its mission
 * buttons, and the launcher lists its missions as those buttons and goes on to the map a won mission named.
 */
class CustomCampaignProgressTest {
	@TempDir
	File temp;

	@BeforeEach
	void profile() {
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(CustomCampaignProgressTest.class.getClassLoader(),
				new Class[] { com.badlogic.gdx.Files.class }, (proxy, method, arguments) -> {
					if ("absolute".equals(method.getName()) || "local".equals(method.getName())) {
						return new FileHandle((String) arguments[0]);
					}
					throw new UnsupportedOperationException(method.getName());
				});
		StorageRoot.set(new File(this.temp, "root"));
		CCampaignProgress.forgetLoaded();
	}

	@AfterEach
	void restore() {
		CSaveStorage.finishSmallWrites();
		CCampaignProgress.setCustomCampaign(null);
		CCampaignProgress.forgetLoaded();
		CCampaignProgress.setCampaignList(CCampaignProgress.CampaignList.COMBINED);
		StorageRoot.set(null);
		Gdx.files = null;
	}

	private File profileFile(final String name) {
		CSaveStorage.finishSmallWrites();
		return new File(this.temp, "root/Save/Player/" + name);
	}

	private CCampaignProgress.Snapshot launcherView(final String key) throws IOException {
		try (DataInputStream in = new DataInputStream(
				new FileInputStream(profileFile(CCampaignProgress.CUSTOM_STORE_FILE)))) {
			return CCampaignProgress.readCustomSnapshot(in, key);
		}
	}

	@Test
	void eachCustomCampaignKeepsItsOwnProgressApartFromTheGames() throws IOException {
		CCampaignProgress.setCustomCampaign("first.w3n");
		CCampaignProgress.setCustomCampaignButtonVisible(2, true);
		CCampaignProgress.setMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 0, 1);
		CCampaignProgress.setCustomCampaign("second.w3n");
		assertFalse(CCampaignProgress.isCustomCampaignButtonVisible(2));
		CCampaignProgress.setCustomCampaignButtonVisible(1, true);
		CCampaignProgress.setCustomCampaign(null);
		assertFalse(CCampaignProgress.isCustomCampaignButtonVisible(2));
		assertFalse(profileFile("Campaigns.w3v").exists(), "the game's progress is not written by custom campaigns");

		final CCampaignProgress.Snapshot first = launcherView("first.w3n");
		assertTrue(first.isCustomCampaignButtonVisible(2));
		assertFalse(first.isCustomCampaignButtonVisible(1));
		assertTrue(first.isMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 0));
		assertTrue(launcherView("second.w3n").isCustomCampaignButtonVisible(1));
		assertFalse(launcherView("third.w3n").isCustomCampaignButtonVisible(0));

		// Another start of the program reads the file again.
		CCampaignProgress.forgetLoaded();
		CCampaignProgress.setCustomCampaign("first.w3n");
		assertTrue(CCampaignProgress.isCustomCampaignButtonVisible(2));
	}

	@Test
	void theLauncherReadsEveryCampaignsProgressFromOneReadOfTheFile() throws IOException {
		CCampaignProgress.setCustomCampaign("first.w3n");
		CCampaignProgress.setCustomCampaignButtonVisible(2, true);
		CCampaignProgress.setCustomCampaign("second.w3n");
		CCampaignProgress.setCustomCampaignButtonVisible(1, true);
		CCampaignProgress.setCustomCampaign(null);

		final java.util.Map<String, CCampaignProgress.Snapshot> all;
		try (DataInputStream in = new DataInputStream(
				new FileInputStream(profileFile(CCampaignProgress.CUSTOM_STORE_FILE)))) {
			all = CCampaignProgress.readCustomSnapshots(in);
		}
		assertEquals(2, all.size());
		assertTrue(all.get("first.w3n").isCustomCampaignButtonVisible(2));
		assertFalse(all.get("first.w3n").isCustomCampaignButtonVisible(1));
		assertTrue(all.get("second.w3n").isCustomCampaignButtonVisible(1));
	}

	private static String openMissions(final CCampaignProgress.Snapshot progress) {
		final List<CampaignMission> missions = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			missions.add(new CampaignMission("Chapter " + i, "Mission " + i, "Chapter" + i + ".w3x"));
		}
		final CampaignCatalog.Entry entry = CampaignCatalog.customEntry(new CampaignMenuData("", "Test", null, missions),
				"", new File("test.w3n"), new boolean[] { true, false, false, true, false }, progress);
		final StringBuilder open = new StringBuilder();
		for (int i = 0; i < 5; i++) {
			if (CampaignCatalog.isMissionOpen(entry, i, CCampaignProgress.emptySnapshot())) {
				open.append(i);
			}
		}
		return open.toString();
	}

	@Test
	void lockedMissionsStayHiddenInATestBuildTooAndWonOnesStayInReach() throws IOException {
		CCampaignProgress.setAllMissionsOpen(true);
		try {
			assertEquals("03", openMissions(CCampaignProgress.emptySnapshot()));
			CCampaignProgress.setCustomCampaign("test.w3n");
			CCampaignProgress.setCustomCampaignButtonVisible(1, true);
			CCampaignProgress.setCustomCampaign(null);
			assertEquals("013", openMissions(launcherView("test.w3n")));
			CCampaignProgress.setCustomCampaign("test.w3n");
			CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 4, "Chapter4.w3x", 1);
			CCampaignProgress.setCustomCampaign(null);
			assertEquals("0134", openMissions(launcherView("test.w3n")));
			assertTrue(CCampaignProgress.emptySnapshot().isMissionAvailable(0, 7), "the game's own campaigns stay open");
		}
		finally {
			CCampaignProgress.setAllMissionsOpen(false);
		}
	}

	private CampaignCatalog catalog() throws IOException {
		final File listFile = new File(this.temp, "data/UI/CampaignInfo.txt");
		listFile.getParentFile().mkdirs();
		Files.write(listFile.toPath(), ("[Index]\r\nCampaignList=\"Undead\"\r\n[Undead]\r\nHeader=\"U\"\r\nName=\"U\"\r\n"
				+ "DefaultOpen=1\r\nBackground=\"UndeadBackdrop\"\r\nMission0=\"C\",\"M\",\"Campaign/Undead0.w3x\"\r\n")
						.getBytes(StandardCharsets.UTF_8));
		return CampaignCatalog.load(new FolderDataSource(new File(this.temp, "data").toPath()), "UI\\CampaignInfo.txt");
	}

	@Test
	void theLauncherListsTheButtonsTheScriptsShowedAndGoesOnToTheNamedMap() throws IOException {
		final CampaignCatalog catalog = catalog();
		CCampaignProgress.setCustomCampaign("test.w3n");
		CCampaignProgress.setCustomCampaignButtonVisible(2, true);
		CCampaignProgress.setMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 0, 1);
		CCampaignProgress.setCustomCampaign(null);
		final CCampaignProgress.Snapshot progress = launcherView("test.w3n");

		final List<CampaignMission> missions = Arrays.asList(new CampaignMission("Prologue", "Start", "Chapter0.w3x"),
				new CampaignMission("Chapter One", "Hidden", "Chapter1.w3x"),
				new CampaignMission("Chapter Two", "Shown", "Chapter2.w3x"));
		final CampaignMenuData data = new CampaignMenuData("Someone", "Test", catalog.entryOfSection("Undead").getData(),
				missions);
		assertEquals("UndeadBackdrop", data.getBackground());
		final CampaignCatalog.Entry entry = CampaignCatalog.customEntry(data, "Undead", new File("test.w3n"),
				new boolean[] { true, false, false }, progress);
		assertTrue(entry.isCustom());
		assertTrue(CampaignCatalog.isOpen(entry, CCampaignProgress.emptySnapshot()));
		assertTrue(CampaignCatalog.isMissionOpen(entry, 0, CCampaignProgress.emptySnapshot()));
		assertFalse(CampaignCatalog.isMissionOpen(entry, 1, CCampaignProgress.emptySnapshot()));
		assertTrue(CampaignCatalog.isMissionOpen(entry, 2, CCampaignProgress.emptySnapshot()));
		assertTrue(CampaignCatalog.isMissionWon(entry, 0, CCampaignProgress.emptySnapshot(), false));
		assertFalse(CampaignCatalog.isMissionWon(entry, 2, CCampaignProgress.emptySnapshot(), false));

		final List<CampaignChoice.ListLine> lines = CampaignChoice.customCampaignList(
				new FileFolders<>(Arrays.asList(entry), custom -> ""), "");
		assertEquals(2, lines.size());
		assertEquals(CampaignChoice.SECTION_CUSTOM, lines.get(0).index);
		assertSame(entry, lines.get(1).entry);
		for (final CampaignChoice.ListLine line : CampaignChoice.campaignList(catalog, CCampaignProgress.emptySnapshot())) {
			assertTrue(line.entry == null || !line.entry.isCustom());
		}

		final GameResult won = new GameResult();
		won.result = "victory";
		won.map = "Chapter0.w3x";
		won.nextLevel = "Chapter2.w3x";
		assertEquals(2, CampaignResult.continueMission(catalog, entry, CCampaignProgress.emptySnapshot(), won, false));
		won.nextLevel = null;
		// Without a level named, the next button goes on only once it is shown.
		assertEquals(-1, CampaignResult.continueMission(catalog, entry, CCampaignProgress.emptySnapshot(), won, false));
		final GameResult lost = new GameResult();
		lost.result = "defeat";
		lost.map = "Chapter2.w3x";
		lost.nextLevel = "Chapter1.w3x";
		assertEquals(2, CampaignResult.continueMission(catalog, entry, CCampaignProgress.emptySnapshot(), lost, false));
	}

	private CampaignCatalog.Entry entryOf(final CCampaignProgress.Snapshot progress, final String... maps)
			throws IOException {
		final List<CampaignMission> missions = new ArrayList<>();
		for (final String map : maps) {
			missions.add(new CampaignMission("Chapter", map, map));
		}
		return CampaignCatalog.customEntry(
				new CampaignMenuData("Someone", "Test", catalog().entryOfSection("Undead").getData(), missions), "Undead",
				new File("test.w3n"), new boolean[maps.length], progress);
	}

	/** Only the game's own campaigns name the maps a chapter's hub travels to so; Act1_02 here is the next part. */
	@Test
	void aMapACustomCampaignGoesOnToIsNotTheChapterItsNameBeginsWith() throws IOException {
		final CampaignCatalog catalog = catalog();
		final CampaignCatalog.Entry entry = entryOf(CCampaignProgress.emptySnapshot(), "Act1.w3x", "Act2.w3x");
		assertEquals(-1, CampaignResult.playedMission(catalog, entry, "Act1_02.w3x"));
		assertEquals(0, CampaignResult.playedMission(catalog, entry, "Act1.w3x"));
	}

	private static String wins(final CampaignCatalog.Entry entry) {
		final StringBuilder wins = new StringBuilder();
		final CCampaignProgress.Snapshot progress = entry.progress(CCampaignProgress.emptySnapshot());
		for (int i = 0; i < entry.getMissions(false).size(); i++) {
			wins.append(CampaignCatalog.isMissionWon(entry, i, progress)
					? Integer.toString(progress.getMissionWonDifficulty(entry.getNumber(), i))
					: "-");
		}
		return wins.toString();
	}

	@Test
	void aMissionWonStaysWonWithItsMapInANewerVersionOfTheFile() throws IOException {
		final int campaign = CampaignCatalog.CUSTOM_CAMPAIGN;
		CCampaignProgress.setCustomCampaign("test.w3n");
		CCampaignProgress.setCustomMissionWon(campaign, 0, "Maps\\One.w3x", 2);
		CCampaignProgress.setCustomMissionWon(campaign, 1, "Maps\\Two.w3x", 1);
		assertEquals("21-", wins(entryOf(launcherView("test.w3n"), "maps/one.w3x", "Maps\\Two.w3x", "Maps\\Three.w3x")));

		final String[] newer = { "Maps\\Prologue.w3x", "Maps\\One.w3x", "Maps\\Two.w3x" };
		assertEquals("-21", wins(entryOf(launcherView("test.w3n"), newer)));
		CCampaignProgress.forgetLoaded();
		CCampaignProgress.setCustomMissionWon(campaign, 0, "Maps\\Prologue.w3x", 0);
		CCampaignProgress.setCustomMissionWon(campaign, 1, "Maps\\One.w3x", 1);
		assertEquals("021", wins(entryOf(launcherView("test.w3n"), newer)));
		assertEquals("021", wins(entryOf(CCampaignProgress.currentSnapshot(), newer)));
	}

	@Test
	void aMissionWonStaysWonWhenANewerVersionRenamesItsMap() throws IOException {
		final int campaign = CampaignCatalog.CUSTOM_CAMPAIGN;
		CCampaignProgress.setCustomCampaign("test.w3n");
		CCampaignProgress.setCustomMissionWon(campaign, 0, "One_v1.w3x", 2);
		CCampaignProgress.setCustomMissionWon(campaign, 1, "Two.w3x", 1);
		assertEquals("21-", wins(entryOf(launcherView("test.w3n"), "One_v2.w3x", "Two.w3x", "Three.w3x")));
	}

	@Test
	void winsFromBeforeTheMapsWereKeptStayWithTheirButtons() throws IOException {
		final int campaign = CampaignCatalog.CUSTOM_CAMPAIGN;
		CCampaignProgress.setCustomCampaign("test.w3n");
		CCampaignProgress.setMissionWon(campaign, 0, 2);
		CCampaignProgress.setMissionWon(campaign, 1, 1);
		final File file = profileFile(CCampaignProgress.CUSTOM_STORE_FILE);
		// The file of an older build ends after the campaigns: here the mark, one campaign, its name and no maps, and the
		// seal of the file.
		final byte[] bytes = Files.readAllBytes(file.toPath());
		Files.write(file.toPath(), Arrays.copyOf(bytes, bytes.length - (4 + 4 + 2 + "test.w3n".length() + 4 + 8)));
		Files.delete(profileFile(CCampaignProgress.CUSTOM_STORE_FILE + ".bak").toPath());
		CCampaignProgress.forgetLoaded();
		assertEquals("21-", wins(entryOf(launcherView("test.w3n"), "One.w3x", "Two.w3x", "Three.w3x")));
		CCampaignProgress.setCustomMissionWon(campaign, 0, "One.w3x", 0);
		assertEquals("21-", wins(entryOf(launcherView("test.w3n"), "One.w3x", "Two.w3x", "Three.w3x")));
	}
}
