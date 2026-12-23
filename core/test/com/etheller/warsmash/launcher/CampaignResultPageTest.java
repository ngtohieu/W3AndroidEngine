package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** How the launcher moves to and from the page of a mission's result. */
class CampaignResultPageTest {
	private static GameResult mission() {
		final GameResult result = new GameResult();
		result.source = LaunchRequest.SOURCE_CAMPAIGN;
		result.result = "victory";
		result.score = new GameResult.Score();
		return result;
	}

	@Test
	void campaignOpensTheCampaignsFromAMissionsResultWithOneTap() {
		assertFalse(CampaignResult.railCloses(true, mission()));
		// The entry of a page that is open itself still closes it, and another page's entry opens that page.
		assertTrue(CampaignResult.railCloses(true, null));
		assertFalse(CampaignResult.railCloses(false, null));
		assertFalse(CampaignResult.railCloses(false, mission()));
	}

	@Test
	void noPageShowsBetweenAMissionAndItsResult() {
		assertTrue(CampaignResult.waitsInBlack(mission()));
		final GameResult lost = mission();
		lost.result = "defeat";
		assertTrue(CampaignResult.waitsInBlack(lost));
		final GameResult cinematic = mission();
		cinematic.score = null;
		cinematic.straightOn = true;
		assertTrue(CampaignResult.waitsInBlack(cinematic));
		// The campaign pages opened from the rail, and a mission left without a result, still tell that they load.
		assertFalse(CampaignResult.waitsInBlack(null));
		final GameResult left = mission();
		left.result = "exit";
		assertFalse(CampaignResult.waitsInBlack(left));
	}
}
