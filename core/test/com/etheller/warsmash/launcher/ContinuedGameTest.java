package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A game that is saved, left and played on is one game of the profile: its result is neither lost nor counted twice. */
class ContinuedGameTest {
	@TempDir
	File temp;

	private long time = 1_000_000;

	private GameResult skirmish(final String result, final String game) {
		final GameResult ended = new GameResult();
		ended.profile = "P";
		ended.result = result;
		ended.campaign = -1;
		ended.kind = GameResult.KIND_MELEE;
		ended.mapKey = "(2)Map.w3x";
		ended.map = "Maps\\(2)Map.w3x";
		ended.race = 2;
		ended.seconds = 1200;
		ended.actions = 1000;
		ended.score = new GameResult.Score();
		ended.game = game;
		ended.source = LaunchRequest.SOURCE_CUSTOM;
		ended.finished = this.time += 1000;
		return ended;
	}

	private GameResult continued(final String result, final String game) {
		final GameResult ended = skirmish(result, game);
		ended.saveLoaded = true;
		ended.source = LaunchRequest.SOURCE_LOAD;
		return ended;
	}

	private ProfileData play(final GameResult... results) {
		final MatchLog log = new MatchLog(new File(this.temp, String.valueOf(this.time)));
		for (final GameResult result : results) {
			assertTrue(Profiles.logs(result));
			log.append(Profiles.matchOf(GameResult.fromJson(result.toJson()), result.race, null));
		}
		final List<ProfileGame> games = ProfileGame.of(log.read(), null);
		final ProfileProgress progress = ProfileProgress.rebuild(games, new ProfileProgress.Inputs(), null);
		final ProfileData data = new ProfileData("P", 0, games, progress);
		data.count();
		return data;
	}

	@Test
	void aSkirmishFinishedFromASaveCounts() {
		final ProfileData data = play(continued("victory", "a"));
		assertEquals(1, data.wins);
		assertEquals("custom", data.games.get(0).source);
		assertTrue(data.progress.xp > 0);
	}

	@Test
	void otherLoadedGamesAndReplaysAreNotLogged() {
		final GameResult mission = continued("victory", "a");
		mission.kind = GameResult.KIND_CAMPAIGN;
		assertFalse(Profiles.logs(mission));
		final GameResult replay = skirmish("victory", "a");
		replay.source = LaunchRequest.SOURCE_REPLAY;
		assertFalse(Profiles.logs(replay));
		for (final String none : new String[] { "exit", "crash", "error" }) {
			assertFalse(Profiles.logs(continued(none, "a")));
		}
	}

	@Test
	void leavingASavedGameIsNoLossOnceItIsWon() {
		final ProfileData data = play(skirmish("quit", "a"), continued("victory", "a"));
		assertEquals(1, data.wins);
		assertEquals(0, data.losses);
		assertEquals(1200, data.seconds);
		assertArrayEquals(new int[] { 1, 1, 0 }, ProfileLogic.count(data.games, null, 0));
		assertEquals(0, data.games.get(0).xp);
		assertTrue(data.games.get(1).xp > 0);
	}

	@Test
	void aWonGameLoadedAgainKeepsItsOneWin() {
		final long once = play(skirmish("victory", "a")).progress.xp;
		final ProfileData data = play(skirmish("victory", "a"), continued("victory", "a"), continued("quit", "a"));
		assertEquals(1, data.wins);
		assertEquals(0, data.losses);
		assertEquals(once, data.progress.xp);
	}

	@Test
	void aWinWithoutACheatStandsForOneWithIt() {
		final GameResult cheated = skirmish("victory", "a");
		cheated.cheat = true;
		assertEquals(1, play(cheated, continued("victory", "a")).wins);
	}

	@Test
	void otherGamesAndGamesOfOlderLogsCountEach() {
		assertEquals(4, play(skirmish("victory", "a"), skirmish("victory", "b"), skirmish("victory", ""),
				skirmish("victory", "")).wins);
	}

	@Test
	void aGameAnotherOneFollowsCountsWhenItIsDecidedOrBegunAgain() {
		final String map = "Maps/(2)map.w3x";
		for (final String decided : new String[] { "victory", "defeat", "tie" }) {
			assertTrue(skirmish(decided, "a").leftFor("Maps\\Other.w3x"));
			assertTrue(skirmish(decided, "a").leftForSave(true, true));
		}
		final GameResult quit = skirmish("quit", "a");
		assertTrue(quit.leftFor(map));
		assertFalse(quit.leftFor("Maps\\Other.w3x"));
		assertTrue(quit.leftForSave(false, false));
		assertFalse(quit.leftForSave(true, false));
		assertFalse(quit.leftForSave(false, true));
	}

	@Test
	void everyGameOfASessionIsLoggedOnceWithItsOwnResult() {
		final Profiles profiles = new Profiles(null, null, this.temp);
		final GameResult first = skirmish("victory", "a");
		profiles.recordGame(first, 0, null);
		profiles.recordGame(skirmish("quit", "b"), 0, null);
		final GameResult mission = skirmish("victory", "c");
		mission.source = LaunchRequest.SOURCE_CAMPAIGN;
		mission.kind = GameResult.KIND_CAMPAIGN;
		profiles.recordGame(mission, 0, null);
		profiles.recordGame(skirmish("exit", "d"), 0, null);
		final List<MatchLog.Match> log = profiles.matches("P");
		assertEquals(3, log.size());
		assertEquals("victory", log.get(0).result);
		assertEquals(0, log.get(0).chosenRace);
		assertEquals(2, log.get(0).race);
		assertEquals("quit", log.get(1).result);
		assertEquals("campaign", log.get(2).source);
		assertArrayEquals(new int[] { 2, 1 }, profiles.statistics("P", 5)[2]);
	}

	@Test
	void theLobbyOfALoadedGameIsTheOneItWasStartedIn() {
		final Profiles profiles = new Profiles(null, null, this.temp);
		final GameResult loaded = skirmish("victory", "a");
		loaded.saveLoaded = true;
		loaded.chosenRace = 2;
		profiles.recordGame(loaded, 0, null);
		assertEquals(2, profiles.matches("P").get(0).chosenRace);
	}

	@Test
	void aLoadChangesNoNameTheListAndTheProfileShow() {
		final GameResult before = skirmish("quit", "a");
		final GameResult after = continued("victory", "a");
		for (final GameResult game : new GameResult[] { before, after }) {
			game.mapName = "Echo Isles";
			game.opponents.add(new GameResult.Opponent(GameResult.Opponent.AI, "normal", 2, 1, 3));
			game.opponents.add(new GameResult.Opponent(GameResult.Opponent.HUMAN, "", 4, 2, 5));
		}
		final ProfileGame first = play(before).games.get(0);
		final ProfileData loaded = play(before, after);
		ProfileGame second = null;
		for (final ProfileGame game : loaded.games) {
			if (!game.continued) {
				second = game;
			}
		}
		assertEquals("victory", second.result);
		assertEquals(first.mapName, second.mapName);
		assertEquals(2, second.others.size());
		for (int i = 0; i < second.others.size(); i++) {
			assertEquals(first.others.get(i).token(), second.others.get(i).token());
		}
		assertEquals("P", loaded.name);
	}

	@Test
	void theActionsSinceTheLoadAreNotSetAgainstTheWholeTime() {
		final GameResult late = continued("victory", "a");
		late.seconds = 3600;
		late.actions = 100;
		assertTrue(play(late).progress.xp > 0);
		final GameResult away = skirmish("victory", "b");
		away.seconds = 3600;
		away.actions = 100;
		assertEquals(0, play(away).progress.xp);
	}
}
