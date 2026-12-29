package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMenuData;

/** The custom campaigns that lie in folders of the content folder's Campaigns. */
class CustomCampaignsTest {
	@TempDir
	File content;

	private File campaign(final String path) throws IOException {
		final File file = new File(this.content, CustomCampaigns.FOLDER + "/" + path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), new byte[] { 1 });
		return file;
	}

	private DataTable ini() throws IOException {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[CustomContent]\nFolder=" + this.content.getPath() + "\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		return ini;
	}

	@Test
	void theCampaignsAreListedByNameTheFoldersAfterTheTop() throws IOException {
		final File late = campaign("z.w3n");
		final File deep = campaign("Tales/More/a.w3n");
		final File second = campaign("Tales/C.w3n");
		final File first = campaign("Tales/b.w3n");
		final File early = campaign("B.w3n");
		campaign("Tales/map.w3x");
		assertEquals(Arrays.asList(early, late, first, second, deep), CustomCampaigns.list(this.content));
		assertTrue(CustomCampaigns.list(null).isEmpty());
	}

	@Test
	void aCampaignThatIsNotAtTheTopIsFoundInTheFolders() throws IOException {
		final File deep = campaign("A/B/Tale.w3n");
		final String saved = new File(this.content, "before/Tale.w3n").getPath();
		assertEquals(deep, CustomCampaigns.find(ini(), saved));
		final File far = campaign("Z/Tale.w3n");
		assertEquals(far, CustomCampaigns.find(ini(), saved), "nearer to the top");
		final File near = campaign("C/Tale.w3n");
		assertEquals(near, CustomCampaigns.find(ini(), saved), "of two as near, the first by its folder");
		assertEquals(far, CustomCampaigns.find(ini(), far.getPath()), "the file itself while it is there");
		final File top = campaign("Tale.w3n");
		assertEquals(top, CustomCampaigns.find(ini(), saved));
		assertNull(CustomCampaigns.find(ini(), "Other.w3n"));
	}

	@Test
	void onlyACampaignTheLauncherBroughtInIsDeleted() throws IOException {
		final File imported = campaign("Tale.w3n");
		final File sorted = campaign("Mine/Tale.w3n");
		final File other = campaign("notes.txt");
		final File elsewhere = new File(this.content, "Tale.w3n");
		Files.write(elsewhere.toPath(), new byte[] { 1 });
		final GameCatalog.Campaigns campaigns = new GameCatalog.Campaigns(null, CCampaignProgress.emptySnapshot(), null,
				null, Arrays.asList(entry(imported), entry(sorted)), null,
				java.util.Collections.singletonMap(sorted, "Mine"));
		assertTrue(campaigns.isImported(campaigns.custom.get(0)));
		assertFalse(campaigns.isImported(campaigns.custom.get(1)), "the player's own folder");
		for (final File kept : new File[] { sorted, other, elsewhere,
			new File(this.content, CustomCampaigns.FOLDER + "/../Tale.w3n") }) {
			assertFalse(CustomCampaigns.delete(this.content, kept), kept.getPath());
			assertTrue(kept.isFile(), kept.getPath());
		}
		assertFalse(CustomCampaigns.delete(null, imported));
		assertTrue(CustomCampaigns.delete(this.content, imported));
		assertFalse(imported.exists());
	}

	private static CampaignCatalog.Entry entry(final File file) {
		return CampaignCatalog.customEntry(new CampaignMenuData("", file.getName(), null, new ArrayList<>()), "", file,
				new boolean[0], CCampaignProgress.emptySnapshot());
	}

	@Test
	void theCampaignChosenIsTheOneOfItsFolder() throws IOException {
		final CampaignCatalog.Entry top = entry(campaign("Tale.w3n"));
		final CampaignCatalog.Entry below = entry(campaign("Old/Tale.w3n"));
		final GameCatalog.Campaigns campaigns = new GameCatalog.Campaigns(null, CCampaignProgress.emptySnapshot(), null,
				null, Arrays.asList(top, below), null,
				java.util.Collections.singletonMap(below.getCustomFile(), "Old"));
		assertSame(below, campaigns.customCampaign(CampaignChoice.customChoice(below)));
		assertSame(top, campaigns.customCampaign(CampaignChoice.customChoice(top)));
		assertSame(top, campaigns.customCampaign("tale.w3n"), "kept by its name alone");
		assertSame(top, campaigns.customCampaign("/before/Tale.w3n"), "the content folder was moved");
		final int number = CampaignCatalog.CUSTOM_CAMPAIGN;
		assertFalse(CampaignChoice.choosesAnother(campaigns, top, number, "Tale.w3n"));
		assertTrue(CampaignChoice.choosesAnother(campaigns, below, number, "Tale.w3n"));
		assertTrue(CampaignChoice.choosesAnother(campaigns, top, 0, "Tale.w3n"));

		assertEquals("Old", campaigns.customFolder(below));
		final List<CampaignChoice.ListLine> lines = CampaignChoice.customCampaignList(campaigns.customFolders, "");
		assertEquals(3, lines.size());
		assertEquals(CampaignChoice.ListLine.SECTION, lines.get(0).kind);
		assertEquals("Old", lines.get(1).folder.title);
		assertSame(top, lines.get(2).entry);
		final List<CampaignChoice.ListLine> old = CampaignChoice.customCampaignList(campaigns.customFolders, "old");
		assertSame(below, old.get(old.size() - 1).entry);
	}
}
