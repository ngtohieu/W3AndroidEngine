package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/** The campaign lists mark a campaign won to its end, with the lowest difficulty of its chapters' wins. */
class CampaignMarkTest {
	@TempDir
	File temp;

	private void write(final String path, final String text) throws IOException {
		final File file = new File(this.temp, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private static String section(final String name, final String... maps) {
		final StringBuilder text = new StringBuilder("[" + name + "]\r\nHeader=\"H\"\r\nName=\"N\"\r\nDefaultOpen=1\r\n");
		for (int i = 0; i < maps.length; i++) {
			text.append("Mission").append(i).append("=\"C\",\"M\",\"").append(maps[i]).append("\"\r\n");
		}
		return text.toString();
	}

	private CampaignCatalog catalog() throws IOException {
		write("UI/CampaignInfoClassic.txt", "[Index]\r\nCampaignList=\"\",\"Human\"\r\n"
				+ section("Human", "a.w3x", "b.w3x", "c.w3x"));
		write("UI/CampaignInfoDLC01.txt",
				section("HumanRE", fk("HumanRE01"), fk("HumanRE02")) + section("UndeadRE", fk("UndeadRE01")));
		for (final String map : new String[] { "HumanRE01", "HumanRE02", "UndeadRE01" }) {
			write(fk(map).replace('\\', '/'), "map");
		}
		return CampaignCatalog.load(new FolderDataSource(this.temp.toPath()), "UI\\CampaignInfo.txt");
	}

	private static String fk(final String name) {
		return "Campaign\\ForsakenKingdom\\" + name + ".w3xd";
	}

	private static long key(final int campaign, final int mission) {
		return (((long) campaign) << 32) | (mission & 0xFFFFFFFFL);
	}

	/** Version 6: the missions of one campaign number won, each with a difficulty, -1 for none recorded. */
	private static void won(final DataOutputStream out, final int campaign, final int... difficulties)
			throws IOException {
		out.writeInt(0);
		for (int flags = 0; flags < 3; flags++) {
			out.writeInt(0);
		}
		out.writeBoolean(false);
		out.writeInt(-1);
		out.writeInt(-1);
		int count = 0;
		int told = 0;
		for (final int difficulty : difficulties) {
			count += difficulty == NOT_WON ? 0 : 1;
			told += difficulty >= 0 ? 1 : 0;
		}
		out.writeInt(count);
		for (int i = 0; i < difficulties.length; i++) {
			if (difficulties[i] != NOT_WON) {
				out.writeLong(key(campaign, i));
			}
		}
		out.writeInt(-1);
		out.writeInt(0);
		out.writeInt(told);
		for (int i = 0; i < difficulties.length; i++) {
			if (difficulties[i] >= 0) {
				out.writeLong(key(campaign, i));
				out.writeInt(difficulties[i]);
			}
		}
	}

	private static final int NOT_WON = -2;

	private static CCampaignProgress.Snapshot list(final int... difficulties) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(6);
		out.writeInt(1);
		out.writeUTF(CCampaignProgress.CampaignList.COMBINED.name());
		won(out, 0, difficulties);
		return CCampaignProgress.readSnapshot(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())),
				CCampaignProgress.CampaignList.COMBINED);
	}

	@Test
	void theMarkTellsTheLowestDifficultyOfAllChapters() throws IOException {
		final CampaignCatalog catalog = catalog();
		final CampaignCatalog.Entry human = catalog.getEntry(0);
		assertEquals(SkinArt.DIFFICULTY_HARD, CampaignResult.campaignIcon(human, list(2, 2, 3), false));
		assertEquals(SkinArt.DIFFICULTY_EASY, CampaignResult.campaignIcon(human, list(2, 0, 2), false));
		// A chapter passed without a recorded win or difficulty leaves the plain mark.
		assertEquals(SkinArt.CHAPTER_WON, CampaignResult.campaignIcon(human, list(2, -1, 2), false));
		assertEquals(SkinArt.CHAPTER_WON, CampaignResult.campaignIcon(human, list(NOT_WON, NOT_WON, 2), false));
		assertNull(CampaignResult.campaignIcon(human, list(2, 2, NOT_WON), false));
	}

	@Test
	void aTestBuildThatOpensEveryMissionMarksOnlyWhatWasWon() throws IOException {
		final CampaignCatalog.Entry human = catalog().getEntry(0);
		final CCampaignProgress.Snapshot progress = list(2, NOT_WON, NOT_WON);
		CCampaignProgress.setAllMissionsOpen(true);
		try {
			assertFalse(CampaignCatalog.isMissionWon(human, 1, progress));
			assertNull(CampaignResult.campaignIcon(human, progress, false));
		}
		finally {
			CCampaignProgress.setAllMissionsOpen(false);
		}
	}

	private CampaignCatalog.Entry twoCampaigns(final CampaignCatalog catalog, final int... difficulties)
			throws IOException {
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write("Two".getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4 + 8 + 2 + 4 + 1 + 16 + 4 + 4]);
		info.write(new byte[] { 3, 0, 0, 0 });
		for (final String map : new String[] { "HumanRE01", "HumanRE02", "UndeadRE01" }) {
			info.write(new byte[] { 1, 0, 0, 0 });
			info.write(("C\0T\0" + fk(map) + "\0").getBytes(StandardCharsets.UTF_8));
		}
		info.write(new byte[4]);
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3campaign.w3f", info.toByteArray());
		final File file = new File(this.temp, "two.w3n");
		Files.write(file.toPath(), TestArchive.archive(files));

		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(6);
		out.writeInt(1);
		out.writeUTF(War3Campaign.keyOf(file));
		won(out, CampaignCatalog.CUSTOM_CAMPAIGN, difficulties);
		try (War3Campaign campaign = War3Campaign.open(file)) {
			return catalog.customEntry(campaign, CCampaignProgress.readCustomSnapshot(
					new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())), War3Campaign.keyOf(file)));
		}
	}

	@Test
	void aFileOfTwoCampaignsIsCompletedOnlyWhenBothAre() throws IOException {
		final CampaignCatalog catalog = catalog();
		final CampaignCatalog.Entry secondOnly = twoCampaigns(catalog, NOT_WON, NOT_WON, 2);
		assertEquals(2, secondOnly.getParts().size());
		assertFalse(CampaignCatalog.isCompleted(secondOnly, null));
		assertNull(CampaignResult.campaignIcon(secondOnly, null, false));
		assertNull(CampaignResult.partIcon(secondOnly, secondOnly.getParts().get(0), null));
		assertEquals(SkinArt.DIFFICULTY_HARD,
				CampaignResult.partIcon(secondOnly, secondOnly.getParts().get(1), null));

		final CampaignCatalog.Entry both = twoCampaigns(catalog, 0, 2, 2);
		assertEquals(SkinArt.DIFFICULTY_EASY, CampaignResult.campaignIcon(both, null, false));
		assertEquals(SkinArt.DIFFICULTY_EASY, CampaignResult.partIcon(both, both.getParts().get(0), null));
	}

	@Test
	void theClassicLookMarksAWonCampaignWithTheCheckMark() {
		final String won = SkinArt.DIFFICULTY_HARD;
		assertEquals(won, CampaignResult.rowMark(won, true, name -> true));
		assertEquals(SkinArt.CHECKBOX_CHECK, CampaignResult.rowMark(won, false, name -> !name.startsWith("chapter")));
		assertNull(CampaignResult.rowMark(null, false, name -> true));
		assertNull(CampaignResult.rowMark(won, false, name -> false));
		assertNull(CampaignResult.rowMark(won, true, name -> !name.startsWith("chapter")));
	}
}
