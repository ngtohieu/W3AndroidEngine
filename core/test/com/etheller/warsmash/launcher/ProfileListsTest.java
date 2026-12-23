package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The lists the desktop pages ask for in every frame are made once and are those of the games. */
class ProfileListsTest {
	@Test
	void theListsAreMadeOnceForEachFilter() {
		final List<ProfileGame> games = new ArrayList<>();
		for (int i = 0; i < 60; i++) {
			final ProfileGame game = new ProfileGame();
			game.time = (i * 7) % 60;
			game.source = i % 3 == 0 ? ProfileGame.SOURCE_LAN : i % 5 == 0 ? ProfileGame.SOURCE_CAMPAIGN
					: ProfileGame.SOURCE_CUSTOM;
			game.kind = i % 4 == 0 ? ProfileGame.KIND_CUSTOM : ProfileGame.KIND_MELEE;
			game.result = i % 7 == 0 ? "tie" : i % 2 == 0 ? "victory" : "defeat";
			game.race = i % 5;
			games.add(game);
		}
		final ProfileData data = new ProfileData("Anna", 0, games,
				ProfileProgress.rebuild(games, new ProfileProgress.Inputs(), null));
		for (int filter = 0; filter < 5; filter++) {
			assertEquals(ProfileLogic.filtered(games, filter), data.listed(filter));
			assertSame(data.listed(filter), data.listed(filter));
			assertArrayEquals(ProfileLogic.count(games, null, filter), data.counted(null, filter));
			for (int race = 0; race < 5; race++) {
				assertArrayEquals(ProfileLogic.count(games, race, filter), data.counted(race, filter));
				assertSame(data.counted(race, filter), data.counted(race, filter));
			}
		}
	}
}
