package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;

public class LaunchRequestCampaignTest {
	@AfterEach
	public void leaveNoCampaignChosen() {
		CCampaignProgress.setCustomCampaign(null);
	}

	@Test
	public void aGameOfNoCustomCampaignKeepsNothingInTheOnePlayedBefore() {
		CCampaignProgress.setCustomCampaign("some campaign.w3n");
		new LaunchRequest().playCustomCampaign();
		assertNull(CCampaignProgress.getCustomCampaign());
	}
}
