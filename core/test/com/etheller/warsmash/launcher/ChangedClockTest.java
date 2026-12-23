package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The profile when the player's clock is set back or forward, or the player travels. */
class ChangedClockTest {
	private static final long HOUR = 3_600_000L;
	/** An evening in Kyiv: the games after it go past midnight there, and not in New York. */
	private static final long EVENING = 1_767_214_800_000L;

	@TempDir
	File temp;
	private final TimeZone here = TimeZone.getDefault();

	@AfterEach
	void home() {
		TimeZone.setDefault(this.here);
	}

	private Profiles profiles() {
		return new Profiles(new ProfileStorageTest.MemoryStore(), new ProfileStorageTest.MemoryStore(), this.temp);
	}

	private static GameResult won(final long finished, final int minutes) {
		final GameResult result = new GameResult();
		result.result = "victory";
		result.source = LaunchRequest.SOURCE_CUSTOM;
		result.kind = GameResult.KIND_MELEE;
		result.profile = "Anna";
		result.map = "Maps/One.w3x";
		result.seconds = minutes * 60;
		result.actions = 100 * minutes;
		result.score = new GameResult.Score();
		result.opponents.add(new GameResult.Opponent(GameResult.Opponent.AI, "normal", 2, 1));
		result.finished = finished;
		return result;
	}

	private static List<Long> experience(final ProfileData data) {
		final Long[] all = new Long[data.games.size()];
		for (int i = 0; i < all.length; i++) {
			all[i] = data.games.get(i).xp;
		}
		return Arrays.asList(all);
	}

	private static ProfileData load(final Profiles profiles) {
		return ProfileData.load(profiles, "Anna", null, null);
	}

	@Test
	void theExperienceStaysWhereverThePlayerTravels() {
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Kyiv"));
		final Profiles profiles = profiles();
		for (int i = 0; i < 60; i++) {
			profiles.recordMatch(won(EVENING + (i * HOUR / 4), 30), 1);
		}
		final ProfileData home = load(profiles);
		for (final String zone : new String[] { "America/New_York", "Asia/Tokyo", "UTC" }) {
			TimeZone.setDefault(TimeZone.getTimeZone(zone));
			assertEquals(experience(home), experience(load(profiles)), zone);
			// The progress is worked out again with the next game, or when its file is lost.
			assertTrue(new File(profiles.folder("Anna"), ProfileProgress.FILE).delete());
			assertEquals(home.progress.xp, load(profiles).progress.xp, zone);
		}
	}

	/** The games of older versions do not say where they were played: they stay in the zone they were first counted in. */
	@Test
	void olderGamesKeepTheZoneTheyWereCountedIn() throws IOException {
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Kyiv"));
		final StringBuilder text = new StringBuilder(
				"#v4\n#columns\t" + String.join("\t", Arrays.copyOf(MatchLog.COLUMNS, 29)) + "\n");
		for (int i = 0; i < 60; i++) {
			final MatchLog.Match match = MatchLog.Match.of(won(EVENING + (i * HOUR / 4), 30), 1, EVENING + (i * HOUR / 4));
			text.append(String.join("\t", Arrays.copyOf(MatchLog.format(match).split("\t", -1), 29))).append('\n');
		}
		final Profiles profiles = profiles();
		final File log = new File(profiles.folder("Anna"), MatchLog.FILE);
		assertTrue(log.getParentFile().mkdirs());
		Files.write(log.toPath(), text.toString().getBytes(StandardCharsets.UTF_8));
		final List<Long> home = experience(load(profiles));
		TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
		assertEquals(home, experience(load(profiles)));
		profiles.recordMatch(won(EVENING + (100 * HOUR), 30), 1);
		assertEquals(home, experience(load(profiles)).subList(0, 60));
	}

	@Test
	void aZoneThisDeviceDoesNotKnowCostsNothingOfTheProgress() {
		final ProfileProgress progress = ProfileProgress.rebuild(java.util.Collections.emptyList(),
				new ProfileProgress.Inputs(), null);
		progress.achievements.put("7", 5L);
		final String text = progress.toJson();
		assertTrue(text.contains("\"zone\":\"Z\""), text);
		assertEquals(5, ProfileProgress.fromJson(text.replace("\"zone\":\"Z\"", "\"zone\":\"Mars/Olympus\""), true).unlockTime(7));
	}

	@Test
	void theLastGameIsToldAlsoWhenTheClockWasSetBack() {
		final Profiles profiles = profiles();
		profiles.recordMatch(won(EVENING + (1000 * HOUR), 5), 1);
		profiles.recordMatch(won(EVENING, 60), 1);
		final ProfileData data = load(profiles);
		assertNotEquals(data.games.get(0).xp, data.games.get(1).xp);
		assertEquals(data.games.get(1).xp, data.lastGameDelta().xpGain);
	}

	@Test
	void gamesThatEndInTheSameMomentAreAllCounted() {
		final Profiles profiles = profiles();
		final GameResult other = won(EVENING, 31);
		profiles.recordMatch(won(EVENING, 30), 1);
		profiles.recordMatch(other, 1);
		assertEquals(2, load(profiles).wins);
	}
}
