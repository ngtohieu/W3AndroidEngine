package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** Records a story and plays the recording in a second game, which gets the players' commands from it alone. */
final class ReplayedStory {
	private ReplayedStory() {
	}

	/**
	 * @param played   the story with the players' commands
	 * @param unplayed the same without them
	 * @param commands how many commands the players give
	 */
	static void assertGoesTheSameWay(final ContinuedGame.Story played, final ContinuedGame.Story unplayed, final int end,
			final int commands) throws IOException {
		final ContinuedGame game = new ContinuedGame(played);
		game.playTo(0);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final CReplayRecorder recorder = new CReplayRecorder(game.game,
				new CReplayWriter(bytes, new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f,
						CMapDifficulty.NORMAL, 10, Collections.emptyList(), CGameCache.snapshot())),
				SimulationChecksum.sliced(10));
		final int[] checksums = new int[end + 1];
		for (int step = 1; step <= end; step++) {
			game.playTo(step);
			recorder.afterStep();
			checksums[step] = game.checksum();
		}
		recorder.finish();
		final CReplay replay = CReplay.read(new ByteArrayInputStream(bytes.toByteArray()));
		assertEquals(commands, replay.getCommands().size());
		final ContinuedGame again = new ContinuedGame(unplayed);
		again.playTo(0);
		final CReplayPlayer playback = new CReplayPlayer(replay, again.game, SimulationChecksum.sliced(10));
		for (int step = 1; step <= end; step++) {
			playback.beforeStep();
			again.playTo(step);
			playback.afterStep();
			assertEquals(checksums[step], again.checksum(), "step " + step);
		}
		assertEquals(-1, playback.getDesyncTick(), playback.report());
		assertTrue(playback.getChecksumsCompared() > 10, "" + playback.getChecksumsCompared());
		assertEquals(game.said, again.said);
		game.close();
		again.close();
	}
}
