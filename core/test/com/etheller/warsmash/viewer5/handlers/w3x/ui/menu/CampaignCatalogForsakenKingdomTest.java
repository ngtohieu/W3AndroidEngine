package com.etheller.warsmash.viewer5.handlers.w3x.ui.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.w3f.War3CampaignW3f;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** A campaign file of Forsaken Kingdom's missions, shown as the two campaigns of the game's own list of them. */
class CampaignCatalogForsakenKingdomTest {
	private static final String FOLDER = "Campaign\\forsakenkingdom\\";
	/** The files of the game. */
	@TempDir
	Path game;

	private void file(final String path, final String text) throws IOException {
		final Path file = this.game.resolve(path.replace('\\', '/'));
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}

	private CampaignCatalog load(final boolean forsakenKingdom) throws IOException {
		file("UI\\CampaignInfo.txt", "[Index]\nCampaignList=Undead\n[Undead]\nBackground=UndeadBackdrop\n");
		if (forsakenKingdom) {
			file("Campaign\\ForsakenKingdom\\HumanRe01.w3xd", "x");
			file("UI\\CampaignInfoDLC01.txt", "[HumanRE]\nHeader=HEAD_H\nName=NAME_H\nBackground=HumanREBackdrop\n"
					+ "OpenCinematic=\"C\",\"Ship\",\"IntroRE\"\n"
					+ "Mission0=\"ONE\",\"H1\",\"Campaign/ForsakenKingdom/HumanRE01.w3xd\"\n"
					+ "[UndeadRE]\nHeader=HEAD_U\nName=NAME_U\nBackground=UndeadREBackdrop\n"
					+ "Mission0=\"ONE\",\"U1\",\"Campaign/ForsakenKingdom/UndeadRE01.w3xd\"\n"
					+ "Mission1=\"TWO\",\"U2\",\"Campaign/ForsakenKingdom/UndeadRE02.w3xd\"\n");
		}
		return CampaignCatalog.load(new FolderDataSource(this.game), "UI\\CampaignInfo.txt");
	}

	private static CampaignCatalog.Entry entry(final CampaignCatalog catalog, final String folder,
			final CCampaignProgress.Snapshot progress) {
		final War3CampaignW3f info = TestObjects.allocate(War3CampaignW3f.class);
		for (final String text : new String[] { "name", "difficulty", "author", "description", "previewImage",
				"backgroundModel" }) {
			TestObjects.set(info, text, "");
		}
		TestObjects.set(info, "backgroundIndex", 3);
		final List<War3CampaignW3f.Button> buttons = new ArrayList<>();
		for (final String map : new String[] { "humanre01", "undeadre01", "undeadre01_02", "undeadre02" }) {
			final War3CampaignW3f.Button button = TestObjects.allocate(War3CampaignW3f.Button.class);
			TestObjects.set(button, "chapter", map.startsWith("human") ? "Prologue" : "Chapter One");
			TestObjects.set(button, "title", map);
			TestObjects.set(button, "mapPath", folder + map + ".w3x");
			TestObjects.set(button, "flags", 1);
			buttons.add(button);
		}
		TestObjects.set(info, "buttons", buttons);
		final War3Campaign campaign = TestObjects.allocate(War3Campaign.class);
		TestObjects.set(campaign, "info", info);
		TestObjects.set(campaign, "file", new File("Tale.w3n"));
		TestObjects.set(campaign, "contents", Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("has")) {
						return CampaignCatalog.CHAPTER_LOOKS_FILE.equals(arguments[0]);
					}
					return method.getReturnType() == InputStream.class
							? new ByteArrayInputStream("Prologue=HumanRE\n".getBytes(StandardCharsets.UTF_8))
							: null;
				}));
		return catalog.customEntry(campaign, progress);
	}

	@Test
	void theFileIsShownAsTheTwoCampaignsOfTheGamesList() throws IOException {
		final CampaignCatalog.Entry entry = entry(load(true), FOLDER, CCampaignProgress.emptySnapshot());
		assertTrue(entry.isForsakenKingdom());
		assertEquals(2, entry.getParts().size());
		final CampaignCatalog.Part human = entry.getParts().get(0);
		final CampaignCatalog.Part undead = entry.getParts().get(1);
		assertEquals("HEAD_H", human.getData().getHeader());
		assertEquals("NAME_U", undead.getData().getName());
		assertEquals("HumanREBackdrop", human.getData().getBackground());
		assertEquals("Ship", human.getData().getOpenCinematic().getMissionName());
		assertTrue(human.getLook().hasOwnBackground());
		// The zone map is part of the mission before it, not a row of its own.
		assertEquals(2, undead.getMissions().size());
		assertEquals("U2", undead.getMissions().get(1).getMissionName());
		assertEquals(FOLDER + "undeadre02.w3x", undead.getMissions().get(1).getMapFilename());
		assertEquals(3, undead.getButton(1));
		assertEquals(0, undead.listedOf(2));
		assertEquals(-1, undead.listedOf(0));
		assertEquals(human, entry.partOfButton(0));
		assertEquals(undead, entry.partOfButton(2));
		assertNull(entry.partOfButton(-1));
		assertEquals("Human", human.getBannerSection());
		assertEquals("Undead", undead.getBannerSection());
	}

	@Test
	void theLooksOfTheChaptersAndPartsAreTheGamesBackgrounds() throws IOException {
		final CampaignCatalog.Entry entry = entry(load(true), FOLDER, CCampaignProgress.emptySnapshot());
		assertEquals("HumanREBackdrop", entry.lookOfChapter("Prologue").getData().getBackground());
		assertEquals("UndeadREBackdrop", CampaignChoice.lookOfMission(entry, 3).getData().getBackground());
		assertEquals("HumanREBackdrop", CampaignChoice.lookOfCampaign(entry).getData().getBackground());
		assertEquals("fk_human", CampaignChoice.campaignScene(CampaignChoice.lookOfCampaign(entry)));
		assertEquals("fk_undead", CampaignChoice.campaignScene(CampaignChoice.lookOfMission(entry, 1)));
		assertNull(CampaignChoice.shownPart(entry, -1));
		assertEquals(entry.getParts().get(1), CampaignChoice.shownPart(entry, 1));
	}

	/** A save may be of the other part than the one whose missions were shown last. */
	@Test
	void theMissionsShownAfterAGameAreThoseOfThePartPlayed() throws IOException {
		final CampaignCatalog.Entry entry = entry(load(true), FOLDER, CCampaignProgress.emptySnapshot());
		assertEquals(1, CampaignChoice.partPlayed(entry, 2, 0));
		assertEquals(0, CampaignChoice.partPlayed(entry, 0, -1));
		assertEquals(1, CampaignChoice.partPlayed(entry, -1, 1), "a map of no part");
	}

	@Test
	void aMissionWonOnALaterMapOfItsIsWon() throws IOException {
		final CCampaignProgress.Snapshot progress = CCampaignProgress.emptySnapshot();
		final CampaignCatalog.Entry entry = entry(load(true), FOLDER, progress);
		final CampaignCatalog.Part undead = entry.getParts().get(1);
		assertEquals(-1, undead.wonButton(entry, 0, progress));
		assertEquals(0, CampaignChoice.chosenOfPart(entry, undead, -1, progress));
		assertEquals(0, CampaignChoice.chosenOfPart(entry, undead, 2, progress));
		assertEquals(1, CampaignChoice.chosenOfPart(entry, undead, 3, progress));
	}

	@Test
	void aPartsMissionsOpenAsTheyAreReached() throws IOException {
		final com.badlogic.gdx.Files files = Gdx.files;
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class },
				(proxy, method, arguments) -> new FileHandle((String) arguments[0]));
		StorageRoot.set(this.game.resolve("storage").toFile());
		CCampaignProgress.setCustomCampaign("Tale.w3n");
		try {
			opensAsReached();
		}
		finally {
			CSaveStorage.finishSmallWrites();
			CCampaignProgress.setCustomCampaign(null);
			StorageRoot.set(null);
			Gdx.files = files;
		}
	}

	private void opensAsReached() throws IOException {
		final CampaignCatalog.Entry entry = entry(load(true), FOLDER, CCampaignProgress.currentSnapshot());
		// Each part starts with its first mission, its later maps with it; the file's own buttons open no more.
		assertTrue(CampaignCatalog.isMissionOpen(entry, 0, null));
		assertTrue(CampaignCatalog.isMissionOpen(entry, 1, null));
		assertTrue(CampaignCatalog.isMissionOpen(entry, 2, null));
		assertFalse(CampaignCatalog.isMissionOpen(entry, 3, null));
		// The maps number the second campaign 1, as the game's list does.
		CCampaignProgress.setMissionAvailable(0, 1, true);
		assertFalse(CampaignCatalog.isMissionOpen(entry, 3, null));
		CCampaignProgress.setMissionAvailable(1, 1, true);
		assertTrue(CampaignCatalog.isMissionOpen(entry, 3, null));
		CCampaignProgress.setMissionAvailable(0, 1, false);
		CCampaignProgress.setMissionAvailable(1, 1, false);
		// A first map alone does not finish a mission of two; its last one opens the next.
		CCampaignProgress.setMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 1, 1);
		assertFalse(CampaignCatalog.isMissionOpen(entry, 3, null));
		CCampaignProgress.setMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 2, 1);
		assertTrue(CampaignCatalog.isMissionOpen(entry, 3, null));
	}

	@Test
	void anotherCampaignAndDataWithoutForsakenKingdomHaveNoParts() throws IOException {
		final CampaignCatalog without = load(false);
		final CampaignCatalog.Entry entry = entry(without, FOLDER, CCampaignProgress.emptySnapshot());
		assertFalse(without.hasForsakenKingdom());
		assertTrue(entry.isForsakenKingdom());
		assertTrue(entry.getParts().isEmpty());
		assertTrue(without.getForsakenKingdomData().isEmpty());
		final CampaignCatalog.Entry other = entry(load(true), "Campaign\\", CCampaignProgress.emptySnapshot());
		assertFalse(other.isForsakenKingdom());
		assertTrue(other.getParts().isEmpty());
	}
}
