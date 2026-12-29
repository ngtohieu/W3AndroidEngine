package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Summary tab's totals are of the same games as the statistics beside the match list. */
class SummaryTotalsTest {
	@TempDir
	File temp;

	private long time = 1_000_000;

	private GameResult game(final String result, final String customCampaign, final boolean cheat) {
		final GameResult ended = new GameResult();
		ended.profile = "P";
		ended.result = result;
		ended.campaign = customCampaign == null ? -1 : 1000;
		ended.customCampaign = customCampaign;
		ended.kind = customCampaign == null ? GameResult.KIND_MELEE : GameResult.KIND_CAMPAIGN;
		ended.mapKey = customCampaign == null ? "(2)Map.w3x" : "Intro.w3x";
		ended.map = customCampaign == null ? "Maps\\(2)Map.w3x" : "Intro.w3x";
		ended.race = 1;
		ended.seconds = 1200;
		ended.actions = 1000;
		ended.cheat = cheat;
		ended.score = new GameResult.Score();
		ended.source = customCampaign == null ? LaunchRequest.SOURCE_CUSTOM : ProfileGame.SOURCE_CAMPAIGN;
		ended.finished = this.time += 1000;
		return ended;
	}

	@Test
	void customCampaignGamesAndTiesCountAsInTheStatistics() {
		final MatchLog log = new MatchLog(new File(this.temp, "profile"));
		for (final GameResult result : new GameResult[] { game("victory", null, false), game("tie", null, false),
				game("victory", "Tale.w3n", false), game("defeat", "Tale.w3n", false), game("defeat", null, true),
				game("victory", "Tale.w3n", true) }) {
			log.append(Profiles.matchOf(GameResult.fromJson(result.toJson()), result.race, null));
		}
		final List<ProfileGame> games = ProfileGame.of(log.read(), null);
		final ProfileData data = new ProfileData("P", 0, games,
				ProfileProgress.rebuild(games, new ProfileProgress.Inputs(), null));
		data.count();

		final int[] listed = ProfileLogic.count(games, null, ProfileLogic.ALL);
		// The cheated defeat counts nowhere; the cheated campaign victory completed its mission.
		assertArrayEquals(new int[] { 5, 3, 1 }, listed);
		assertEquals(3, data.wins);
		assertEquals(1, data.losses);
		assertArrayEquals(new int[] { listed[0], listed[1] }, data.races[1]);
		assertEquals(listed[2], data.raceTies[1]);
		assertEquals(6000, data.seconds);
	}
}
