package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;

class MeleeAllianceDialogTest {
	/** Every machine of a network game needs the state, so the dialog sends it and does not set it itself. */
	@Test
	void alliedVictoryGoesOutAsACommandAndOnlyWhenChanged() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		final CheckBoxFrame box = TestObjects.allocate(CheckBoxFrame.class);
		final CPlayerCommandCodec.Encoder sent = new CPlayerCommandCodec.Encoder();
		final MeleeAllianceDialog dialog = TestObjects.allocate(MeleeAllianceDialog.class);
		TestObjects.set(dialog, "rows", new ArrayList<>());
		TestObjects.set(dialog, "simulation", game);
		TestObjects.set(dialog, "localPlayer", player);
		TestObjects.set(dialog, "alliedVictory", box);
		TestObjects.set(dialog, "commandListener", sent);
		TestObjects.call(dialog, "applyHeld", new Class<?>[0]);
		assertArrayEquals(new byte[0], sent.take());
		TestObjects.set(box, "checked", true);
		TestObjects.call(dialog, "applyHeld", new Class<?>[0]);
		assertArrayEquals(new byte[] { CPlayerCommandCodec.SET_ALLIED_VICTORY, 1 }, sent.take());
		assertEquals(0, player.getPlayerState(game, CPlayerState.ALLIED_VICTORY));
	}
}
