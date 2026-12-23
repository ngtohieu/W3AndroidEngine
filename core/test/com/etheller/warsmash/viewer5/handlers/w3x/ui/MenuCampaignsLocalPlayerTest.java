package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;

/** Which player of a mission's map the person at the screen plays. */
class MenuCampaignsLocalPlayerTest {
	private static War3MapConfig config() {
		final War3MapConfig config = new War3MapConfig(WarsmashConstants.MAX_PLAYERS);
		for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++) {
			config.getPlayer(i).setController(CMapControl.COMPUTER);
		}
		return config;
	}

	@Test
	void theFirstUserSlotIsPlayed() {
		final War3MapConfig config = config();
		config.getPlayer(3).setController(CMapControl.USER);
		config.getPlayer(5).setController(CMapControl.USER);
		assertEquals(3, MenuCampaigns.localPlayerIndex(config));
	}

	@Test
	void aMapWithoutAUserSlotIsPlayedAsTheFirstPlayer() {
		assertEquals(0, MenuCampaigns.localPlayerIndex(config()));
	}
}
