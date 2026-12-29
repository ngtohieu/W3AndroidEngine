package com.etheller.warsmash.viewer5.handlers.w3x.simulation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

public class CBasePlayerCopyTest {
	@Test
	public void copyKeepsTheSlotSettings() {
		final War3MapConfigPlayer original = new War3MapConfigPlayer(3, 28);
		original.setName("Copy me");
		original.setController(CMapControl.COMPUTER);
		original.setSlotState(CPlayerSlotState.PLAYING);
		original.setAIDifficulty(AIDifficulty.INSANE);
		original.setHandicap(0.75f);
		original.setUnknownColor(30);

		final War3MapConfigPlayer copy = new War3MapConfigPlayer(original);

		assertEquals(original.getId(), copy.getId());
		assertEquals("Copy me", copy.getName());
		assertEquals(CMapControl.COMPUTER, copy.getController());
		assertEquals(CPlayerSlotState.PLAYING, copy.getSlotState());
		assertEquals(AIDifficulty.INSANE, copy.getAIDifficulty());
		assertEquals(0.75f, copy.getHandicap());
		assertEquals(30, copy.getUnknownColor());
	}
}
