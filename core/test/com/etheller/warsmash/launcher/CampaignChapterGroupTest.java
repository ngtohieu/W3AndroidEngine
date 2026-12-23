package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMenuData;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

class CampaignChapterGroupTest {
	private static CampaignCatalog.Entry custom() {
		final CampaignMenuData data = new CampaignMenuData("Author", "Name", null, "Models\\Own.mdx",
				Arrays.asList(new CampaignMission("Prologue", "A", "a.w3x"), new CampaignMission("Prologue", "B", "b.w3x"),
						new CampaignMission("Chapter One", "C", "c.w3x")));
		return CampaignCatalog.customEntry(data, "", new File("x.w3n"), new boolean[3],
				CCampaignProgress.emptySnapshot());
	}

	@Test
	void aGroupStartsWhereTheChapterChanges() {
		final CampaignCatalog.Entry entry = custom();
		final CampaignMission a = entry.getMissions(false).get(0);
		final CampaignMission b = entry.getMissions(false).get(1);
		final CampaignMission c = entry.getMissions(false).get(2);
		assertTrue(CampaignChoice.startsChapter(entry, null, a));
		assertFalse(CampaignChoice.startsChapter(entry, a, b));
		assertTrue(CampaignChoice.startsChapter(entry, b, c));
	}

	@Test
	void aChapterWithoutALookKeepsTheCampaignsOwn() {
		final CampaignCatalog.Entry entry = custom();
		assertSame(entry, CampaignChoice.lookOfMission(entry, 2));
		assertSame(entry, entry.lookOfChapter("Chapter One"));
	}
}
