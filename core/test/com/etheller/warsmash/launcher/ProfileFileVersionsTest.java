package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The profile's files as an older or a newer launcher left them, with counters missing or very large. */
class ProfileFileVersionsTest {
	private static final String KEPT = "\"achievements\":{\"75\":5000,\"900\":6000},\"achievementGames\":{\"75\":4},"
			+ "\"campaigns\":{\"classic:Human\":{\"highestTier\":6,\"missions\":9}},\"unseen\":[75],\"pending\":[\"n\"]";

	@TempDir
	File temp;

	private static ProfileProgress.Inputs inputs() {
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.achievements = AchievementDefs.classic();
		return inputs;
	}

	private ProfileProgress load(final String text) throws IOException {
		final File file = new File(this.temp, ProfileProgress.FILE);
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return ProfileProgress.load(file, new ArrayList<>(), inputs());
	}

	private static void assertKept(final ProfileProgress progress) {
		assertEquals(5000, progress.unlockTime(75));
		assertEquals(4, progress.unlockGame(75));
		assertEquals(6, progress.campaigns.get("classic:Human").highestTier);
		assertTrue(progress.unseen.contains(75));
		assertTrue(progress.pending.contains("n"));
	}

	@Test
	void whatANewerFileKeepsIsNotLostButItsNumbersAreWorkedOutAgain() throws IOException {
		final ProfileProgress progress = load("{\"format\":2,\"formula\":99,\"xp\":777,\"rebuiltFrom\":0,"
				+ "\"achievementsCounted\":true,\"achievementProgress\":{\"new\":[1,2]},\"mastery\":7," + KEPT + "}");
		assertKept(progress);
		assertEquals(0, progress.xp);
	}

	@Test
	void anOlderFileWithoutCountersKeepsWhatItHas() throws IOException {
		assertKept(load("{\"format\":1,\"formula\":1," + KEPT + "}"));
		assertEquals(0, load("{\"format\":1,\"formula\":" + ProfileProgress.FORMULA + "}").xp);
	}

	@Test
	void aCounterOutOfRangeDoesNotTakeTheAchievementsWithIt() throws IOException {
		final String large = "99999999999999999999999";
		final ProfileProgress progress = load("{\"format\":1,\"formula\":1,\"xp\":" + large + ",\"rebuiltFrom\":" + large
				+ ",\"mastery\":{\"classic:Human:01\":{\"points\":1,\"firstScore\":" + large + ",\"hard\":{\"wins\":" + large
				+ "}}}," + KEPT + "}");
		assertKept(progress);
		final ProfileProgress read = ProfileProgress.fromJson("{\"format\":1,\"xp\":" + large
				+ ",\"rebuiltFrom\":4294967296,\"mastery\":{\"a\":{\"firstScore\":4294967297}}}", true);
		assertEquals(Long.MAX_VALUE, read.xp);
		assertEquals(Integer.MAX_VALUE, read.rebuiltFrom);
		assertEquals(Integer.MAX_VALUE, read.missions.get("a").firstScore);
		assertEquals(AccountXp.MAX_LEVEL, read.level.level);
	}

	@Test
	void aFileThatIsNoProgressIsNone() {
		assertNull(ProfileProgress.fromJson("{\"xp\":1}", true));
		assertNull(ProfileProgress.fromJson("{\"format\":2}", false));
		assertNull(ProfileProgress.fromJson("{\"format\":1,\"xp\"", true));
		assertNull(ProfileProgress.fromJson("[1]", true));
	}

	private static MatchLog.Match row(final String score, final String time) {
		final List<MatchLog.Match> read = MatchLog.parseText("#v9\n#columns\ttime\tnew\tsource\tresult\trace\ttotalScore\n"
				+ time + "\tx\tcustom\tvictory\t1\t" + score + "\n");
		return read.isEmpty() ? null : read.get(0);
	}

	@Test
	void aGameWithANumberTooLargeIsStillAGame() {
		assertEquals(Integer.MAX_VALUE, row("4294967296", "5").totalScore);
		assertEquals(Integer.MAX_VALUE, row("99999999999999999999999", "5").totalScore);
		assertEquals(Integer.MIN_VALUE, row("-4294967296", "5").totalScore);
		assertEquals(Integer.MAX_VALUE, row("2147483647", "5").totalScore);
		assertEquals(Long.MAX_VALUE, row("1", "99999999999999999999999").time);
		assertNull(row("12x", "5"));
		assertNull(row("1", ""));
	}

	@Test
	void theLargestNumbersAddUpWithoutTurningNegative() {
		final List<ProfileGame> games = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			final ProfileGame game = new ProfileGame();
			game.time = i;
			game.source = ProfileGame.SOURCE_CUSTOM;
			game.result = "victory";
			game.race = 1;
			game.seconds = Integer.MAX_VALUE;
			game.totalScore = Integer.MAX_VALUE;
			game.actions = Integer.MAX_VALUE;
			games.add(game);
		}
		final ProfileProgress progress = ProfileProgress.rebuild(games, inputs(), null);
		final ProfileData data = new ProfileData("P", 0, games, progress);
		data.count();
		assertEquals(5L * Integer.MAX_VALUE, data.seconds);
		assertTrue(progress.xp > 0);
		final ProfileProgress read = ProfileProgress.fromJson(progress.toJson(), false);
		assertEquals(progress.toJson(), read.toJson());
		assertFalse(progress.isUnlocked(900));
	}
}
