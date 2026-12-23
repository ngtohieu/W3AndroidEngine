package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Music;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;

/** Which games the launcher shows the result of, and which end on the score screen. */
class MeleeUIScoreFlowTest {
	@Test
	void campaignMissionResultIsTheLaunchers() {
		assertTrue(MeleeUI.resultShownByLauncher(true, 0));
		assertTrue(MeleeUI.resultShownByLauncher(true, 7));
	}

	@Test
	void customAndLoadedGamesEndOnTheScoreScreen() {
		assertFalse(MeleeUI.resultShownByLauncher(true, -1));
		assertFalse(MeleeUI.resultShownByLauncher(false, -1));
	}

	@Test
	void withoutLauncherNothingIsShownOutside() {
		assertFalse(MeleeUI.resultShownByLauncher(false, 3));
	}

	private static final class Player implements MusicPlayer {
		private String list;
		private boolean random;
		private int index;

		@Override
		public Music playMusicEx(final String musicField, final boolean random, final int index, final int fromMSecs,
				final int fadeInMSecs) {
			this.list = musicField;
			this.random = random;
			this.index = index;
			return null;
		}

		@Override
		public void update() {
		}

		@Override
		public void setMusicPosition(final int positionMSecs) {
		}

		@Override
		public void stopMusic() {
		}

		@Override
		public Music setDefaultMusic(final String musicField, final boolean random, final int index) {
			return null;
		}

		@Override
		public Music playDefaultMusic() {
			return null;
		}

		@Override
		public void resumeMusic() {
		}

		@Override
		public void setVolume(final int volume) {
		}

		@Override
		public void optionsChanged() {
		}
	}

	private static Player played(final Map<String, String> skin, final CPlayerGameResult result, final int version) {
		final Player player = new Player();
		MeleeUI.playScoreMusic(player, skin::containsKey, skin::get, result, version);
		return player;
	}

	@Test
	void theScoreScreenPlaysTheSkinsVictoryOrDefeatMusic() {
		final Map<String, String> skin = new HashMap<>();
		skin.put("VictoryMusic", "won.mp3");
		skin.put("DefeatMusic", "lost.mp3");
		assertEquals("won.mp3", played(skin, CPlayerGameResult.VICTORY, 1).list);
		assertEquals("lost.mp3", played(skin, CPlayerGameResult.DEFEAT, 1).list);
		assertEquals("lost.mp3", played(skin, CPlayerGameResult.TIE, 1).list);
		assertEquals("lost.mp3", played(skin, null, 1).list);
		skin.put("VictoryMusic_V1", "expansion.mp3");
		assertEquals("expansion.mp3", played(skin, CPlayerGameResult.VICTORY, 1).list);
		assertEquals("won.mp3", played(skin, CPlayerGameResult.VICTORY, 0).list);
		assertNull(played(new HashMap<>(), CPlayerGameResult.VICTORY, 1).list);
	}

	@Test
	void theListGoesOnInItsOrderFromAnyPiece() {
		final Map<String, String> skin = Collections.singletonMap("VictoryMusic", "a.mp3;b.mp3;c.mp3");
		final Set<Integer> starts = new HashSet<>();
		for (int i = 0; i < 300; i++) {
			final Player player = played(skin, CPlayerGameResult.VICTORY, 1);
			assertFalse(player.random);
			starts.add(player.index);
		}
		assertEquals(new HashSet<>(Arrays.asList(0, 1, 2)), starts);
	}
}
