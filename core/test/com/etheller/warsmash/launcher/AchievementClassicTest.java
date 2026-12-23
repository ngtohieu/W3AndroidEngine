package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The list of achievements the engine carries for game data that has none. */
class AchievementClassicTest {
	@Test
	void everyIdOfTheGamesListIsDefined() {
		final AchievementDefs defs = AchievementDefs.classic();
		assertNotNull(defs);
		assertEquals(165, defs.size());
		for (int id = 1; id <= 165; id++) {
			assertNotNull(defs.get(id), "id " + id);
		}
		assertEquals(115, defs.visibleCount());
	}

	@Test
	void campaignsAndChaptersAreTheGamesOwn() {
		final AchievementDefs defs = AchievementDefs.classic();
		assertEquals(5, defs.chaptersOf("ROC").size());
		assertEquals(4, defs.chaptersOf("TFTFull").size());
		assertEquals(1, defs.chaptersOf("FOD").size());
		assertEquals("Tutorial", defs.chaptersOf("ROC").get(0));
		assertTrue(defs.chapterMaps("Human").isEmpty());
		assertEquals(0, defs.missionCount("Human"));
		assertEquals(AchievementDefs.TYPE_MELEE, defs.get(75).type);
		assertEquals(5, defs.get(75).requiredWins);
		assertTrue(ProfileLogic.hardOnly(defs.get(2)));
		assertFalse(ProfileLogic.hardOnly(defs.get(1)));
	}

	@Test
	void theFirstGameKeepsNoExpansionAchievement() {
		final AchievementDefs first = AchievementDefs.classic().withoutExpansion();
		assertNull(first.get(3));
		assertNull(first.get(5));
		assertNull(first.get(65));
		assertNull(first.get(73));
		assertNull(first.get(140));
		assertNotNull(first.get(63));
		assertNotNull(first.get(55));
		assertNotNull(first.get(125));
		assertNotNull(first.get(165));
		assertTrue(first.chaptersOf("TFT").isEmpty());
		assertEquals(5, first.chaptersOf("ROC").size());
	}

	@Test
	void everyRuleHasADescriptionExceptTheWins() {
		final AchievementDefs defs = AchievementDefs.classic();
		assertEquals("profile_ach_desc_campaign_hard", AchievementRules.descriptionName(defs.get(64)));
		assertEquals("profile_ach_desc_chapter", AchievementRules.descriptionName(defs.get(55)));
		assertEquals("profile_ach_desc_lan_one", AchievementRules.descriptionName(defs.get(156)));
		assertEquals("profile_ach_desc_lan", AchievementRules.descriptionName(defs.get(161)));
		assertNull(AchievementRules.descriptionName(defs.get(75)));
	}

	private static final int MISSIONS = 3;

	private static ProfileProgress.Inputs inputs(final AchievementDefs defs) {
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.achievements = defs;
		inputs.missionCounts = new TreeMap<>();
		for (final String campaign : new String[] { "ROC", "TFTFull" }) {
			for (final String chapter : defs.chaptersOf(campaign)) {
				inputs.missionCounts.put("classic:" + chapter, MISSIONS);
			}
		}
		return inputs;
	}

	/** Exactly the games an achievement asks for, none of them more than once. */
	private static List<ProfileGame> gamesFor(final AchievementDefs defs, final AchievementDefs.Def def) {
		final List<ProfileGame> games = new ArrayList<>();
		if (AchievementDefs.TYPE_CAMPAIGN.equals(def.type) || AchievementDefs.TYPE_CHAPTER.equals(def.type)) {
			final List<String> chapters = AchievementDefs.TYPE_CHAPTER.equals(def.type)
					? Collections.singletonList(def.subtype) : defs.chaptersOf(def.subtype);
			for (final String chapter : chapters) {
				for (int mission = 0; mission < MISSIONS; mission++) {
					final ProfileGame game = won(games.size(), ProfileGame.SOURCE_CAMPAIGN);
					game.mapKey = AchievementRules.missionKey("classic", chapter, mission);
					game.difficulty = ProfileLogic.hardOnly(def) ? "hard" : "easy";
					games.add(game);
				}
			}
			return games;
		}
		final boolean melee = AchievementDefs.TYPE_MELEE.equals(def.type);
		for (int i = 0; i < def.requiredWins; i++) {
			final ProfileGame game = won(i, melee ? ProfileGame.SOURCE_CUSTOM : ProfileGame.SOURCE_LAN);
			game.race = 1;
			game.chosenRace = melee ? AchievementRules.seriesOf(def.subtype) : 1;
			// An insane computer and a person count as a whole win.
			game.opponents = melee ? Collections.singletonList("ai:insane")
					: AchievementRules.lanOf(def) == AchievementRules.Lan.SEVERAL_OPPONENTS
							? Arrays.asList("human", "ai:easy") : Collections.singletonList("human");
			games.add(game);
		}
		return games;
	}

	private static ProfileGame won(final int index, final String source) {
		final ProfileGame game = new ProfileGame();
		game.time = 1000L + index;
		game.source = source;
		game.result = "victory";
		game.seconds = 900;
		game.totalScore = 1000;
		return game;
	}

	@Test
	void everyAchievementIsReachedOnceAtItsNumberAndKept(@TempDir final Path folder) {
		final AchievementDefs defs = AchievementDefs.classic();
		final ProfileProgress.Inputs inputs = inputs(defs);
		for (final AchievementDefs.Def def : defs.all()) {
			final String which = "id " + def.id;
			final List<ProfileGame> games = gamesFor(defs, def);
			final int last = games.size() - 1;
			assertTrue(last >= 0, which);
			final File file = folder.resolve(def.id + ".json").toFile();
			assertFalse(ProfileProgress.load(file, games.subList(0, last), inputs).isUnlocked(def.id), which);
			final ProfileProgress reached = ProfileProgress.load(file, games, inputs);
			assertTrue(reached.isUnlocked(def.id), which);
			assertEquals(1000L + last, reached.unlockTime(def.id), which);
			assertEquals(last, reached.unlockGame(def.id), which);
			assertEquals(defs.isHidden(def.id) ? 0 : 1, Collections.frequency(reached.newAchievements, def.id), which);
			// A new start reads the file; a game more works it out again: the achievement is neither lost nor new.
			assertEquals(1000L + last, ProfileProgress.load(file, games, inputs).unlockTime(def.id), which);
			final List<ProfileGame> more = new ArrayList<>(games);
			more.add(games.get(last));
			final ProfileProgress later = ProfileProgress.load(file, more, inputs);
			assertEquals(1000L + last, later.unlockTime(def.id), which);
			assertFalse(later.newAchievements.contains(def.id), which);
			assertTrue(ProfileProgress.load(file, new ArrayList<>(), inputs).isUnlocked(def.id), which);
		}
	}

	@Test
	void noAchievementCountsAGameLostWatchedOrWonWithACheat() {
		final AchievementDefs defs = AchievementDefs.classic();
		final ProfileProgress.Inputs inputs = inputs(defs);
		for (final AchievementDefs.Def def : defs.all()) {
			for (int kind = 0; kind < 4; kind++) {
				final List<ProfileGame> games = gamesFor(defs, def);
				final ProfileGame last = games.get(games.size() - 1);
				last.result = kind == 0 ? "defeat" : "victory";
				last.cheat = kind == 1;
				last.replay = kind == 2;
				if (kind == 3) {
					// The last win is the one before it, continued from a save.
					final ProfileGame before = games.get(games.size() - 2);
					before.game = "1a2b";
					last.game = "1a2b";
					last.mapKey = before.mapKey;
				}
				assertFalse(ProfileProgress.rebuild(games, inputs, null).isUnlocked(def.id), def.id + " kind " + kind);
			}
		}
	}

	static String describe(final AchievementDefs defs) {
		final StringBuilder out = new StringBuilder();
		for (final AchievementDefs.Def def : defs.all()) {
			out.append(def.id).append(' ').append(def.type).append(' ').append(def.subtype).append(' ')
					.append(def.difficulties).append(' ').append(def.requiredWins).append(' ')
					.append(defs.rewardPortrait(def.id)).append('\n');
		}
		for (final String chapter : new String[] { "Tutorial", "Human", "Undead", "Orc", "NightElf", "NightElfEx",
				"HumanEx", "UndeadEx", "OrcEx" }) {
			out.append(chapter).append(' ').append(defs.chapterText(chapter)).append(' ')
					.append(defs.missionCount(chapter)).append(' ').append(defs.chapterMaps(chapter)).append('\n');
		}
		for (final String campaign : new String[] { "ROC", "TFT", "FOD", "TFTFull" }) {
			out.append(campaign).append(' ').append(defs.chaptersOf(campaign)).append('\n');
		}
		out.append(defs.size()).append(' ').append(defs.visibleCount()).append('\n');
		return out.toString();
	}

	/** The SHA-256 of the whole list as {@link #describe} writes it; the list was a JSON file before it was code. */
	private static String digest(final String text) {
		try {
			final byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
					.digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
			final StringBuilder hex = new StringBuilder();
			for (final byte b : hash) {
				hex.append(String.format("%02x", b));
			}
			return hex.toString();
		}
		catch (final java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void generatedListIsTheOneTheJsonFileHeld() {
		assertEquals("d923d2f984778a5689a65a617f372133a4465a32f1af7c011d2780b325fa718b", digest(describe(AchievementDefs.classic())));
	}
}
