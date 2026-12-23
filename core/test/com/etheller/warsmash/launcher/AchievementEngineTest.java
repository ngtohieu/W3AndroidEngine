package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The rules over a made-up list of achievements: no data of the game is in the tests. */
class AchievementEngineTest {
	private static final String LIST = "{\n"
			+ "\t// a comment, as the game's own file has\n"
			+ "\t\"chapterList\" : [\n"
			+ "\t\t{ \"id\": \"C1\", \"text\": \"X\", \"missionList\" : [ { \"map\": \"a\" }, { \"map\": \"b\" }, { \"map\": \"c\" } ] },\n"
			+ "\t\t{ \"id\": \"C2\", \"text\": \"Y\", \"missionList\" : [ { \"map\": \"d\" }, { \"map\": \"e\" } ] }\n"
			+ "\t],\n"
			+ "\t\"campaignList\" : [ { \"id\": \"K1\", \"text\": \"\", \"chapterList\": [\"C1\", \"C2\"] } ],\n"
			+ "\t\"achievementList\" : [\n"
			+ "\t\t{ \"id\":9001, \"type\":\"campaign\", \"subtype\":\"K1\", \"difficulty\": [\"any\"], \"portrait\": 7 },\n"
			+ "\t\t{ \"id\":9002, \"type\":\"campaign\", \"subtype\":\"K1\", \"difficulty\": [\"hard\"] },\n"
			+ "\t\t{ \"id\":9003, \"type\":\"chapter\", \"subtype\":\"C1\", \"difficulty\": [\"any\"] },\n"
			+ "\t\t{ \"id\":9004, \"type\":\"chapter\", \"subtype\":\"C1\", \"difficulty\": [\"hard\"] },\n"
			+ "\t\t{ \"id\":9010, \"type\":\"melee\", \"subtype\":\"Human\", \"requiredWins\": 2 },\n"
			+ "\t\t{ \"id\":9011, \"type\":\"melee\", \"subtype\":\"Human\", \"requiredWins\": 4 },\n"
			+ "\t\t{ \"id\":9012, \"type\":\"melee\", \"subtype\":\"Random\", \"requiredWins\": 2 },\n"
			+ "\t\t{ \"id\":9012, \"type\":\"melee\", \"subtype\":\"Orc\", \"requiredWins\": 1 },\n"
			+ "\t\t{ \"id\":60, \"type\":\"chapter\", \"subtype\":\"C2\", \"difficulty\": [\"any\"] },\n"
			+ "\t\t{ \"id\":105, \"type\":\"igr\", \"subtype\":\"Igr\", \"requiredWins\": 2 },\n"
			+ "\t\t{ \"id\":156, \"type\":\"tournament\", \"subtype\":\"Tournament\", \"requiredWins\": 2 },\n"
			+ "\t\t{ \"id\":161, \"type\":\"tournament\", \"subtype\":\"Tournament\", \"requiredWins\": 3 },\n"
			+ "\t\t{ \"id\":2, \"type\":\"campaign\", \"subtype\":\"K1\", \"difficulty\": [\"hard\"] },\n"
			+ "\t]\n}\n";

	private static AchievementDefs defs() {
		final AchievementDefs defs = AchievementDefs.parse(LIST);
		assertNotNull(defs);
		return defs;
	}

	private static ProfileProgress.Inputs inputs() {
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.achievements = defs();
		return inputs;
	}

	private static ProfileGame mission(final long time, final String chapter, final int mission,
			final String difficulty) {
		final ProfileGame game = new ProfileGame();
		game.time = time;
		game.source = ProfileGame.SOURCE_CAMPAIGN;
		game.result = "victory";
		game.mapKey = AchievementRules.missionKey("reforged", chapter, mission);
		game.difficulty = difficulty;
		game.totalScore = 1000;
		game.seconds = 900;
		return game;
	}

	private static ProfileGame melee(final long time, final int race, final String... opponents) {
		final ProfileGame game = new ProfileGame();
		game.time = time;
		game.source = ProfileGame.SOURCE_CUSTOM;
		game.result = "victory";
		game.race = race;
		game.seconds = 900;
		game.opponents = Arrays.asList(opponents);
		return game;
	}

	private static ProfileGame lan(final long time, final String... opponents) {
		final ProfileGame game = melee(time, 1, opponents);
		game.source = ProfileGame.SOURCE_LAN;
		return game;
	}

	private static ProfileProgress rebuild(final List<ProfileGame> games) {
		return ProfileProgress.rebuild(games, inputs(), null);
	}

	@Test
	void theListIsReadWithItsCommentsAndRepeatedIds() {
		final AchievementDefs defs = defs();
		// 9012 is defined twice: the first stands.
		assertEquals(12, defs.size());
		assertEquals("Random", defs.get(9012).subtype);
		assertEquals(3, defs.missionCount("C1"));
		assertEquals(0, defs.missionCount("nothing"));
		assertEquals(Arrays.asList("C1", "C2"), defs.chaptersOf("K1"));
		assertEquals(Arrays.asList("hard"), defs.get(9002).difficulties);
		assertNull(AchievementDefs.parse("{ \"x\": 1 }"));
		assertNull(AchievementDefs.parse("not a list"));
	}

	@Test
	void aChapterIsWonWhenAllItsMissionsAre() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(mission(10, "C1", 0, "easy"));
		games.add(mission(20, "C1", 1, "normal"));
		ProfileProgress progress = rebuild(games);
		assertFalse(progress.isUnlocked(9003));
		assertArrayEquals(new double[] { 2, 3 }, progress.achievementCounter(9003), 1e-9);
		games.add(mission(30, "C1", 2, "hard"));
		progress = rebuild(games);
		assertTrue(progress.isUnlocked(9003));
		assertEquals(30, progress.unlockTime(9003));
		assertEquals(2, progress.unlockGame(9003));
		assertArrayEquals(new double[] { 3, 3 }, progress.achievementCounter(9003), 1e-9);
		// Only one mission was won on hard.
		assertFalse(progress.isUnlocked(9004));
		assertArrayEquals(new double[] { 1, 3 }, progress.achievementCounter(9004), 1e-9);
	}

	@Test
	void hardNeedsEveryMissionOnHardAndACampaignEveryChapter() {
		final List<ProfileGame> games = new ArrayList<>();
		long time = 1;
		for (int mission = 0; mission < 3; mission++) {
			games.add(mission(time++, "C1", mission, "hard"));
		}
		ProfileProgress progress = rebuild(games);
		assertTrue(progress.isUnlocked(9004));
		assertFalse(progress.isUnlocked(9001));
		assertFalse(progress.isUnlocked(60));
		assertArrayEquals(new double[] { 3, 5 }, progress.achievementCounter(9001), 1e-9);
		games.add(mission(time++, "C2", 0, "normal"));
		games.add(mission(time++, "C2", 1, "normal"));
		progress = rebuild(games);
		assertTrue(progress.isUnlocked(60));
		assertTrue(progress.isUnlocked(9001));
		assertEquals(5, progress.unlockTime(9001));
		// The second chapter was not won on hard, so the hard campaign (and its older repeat) stays locked.
		assertFalse(progress.isUnlocked(9002));
		assertFalse(progress.isUnlocked(2));
		games.add(mission(time++, "C2", 0, "hard"));
		games.add(mission(time++, "C2", 1, "hard"));
		progress = rebuild(games);
		assertTrue(progress.isUnlocked(9002));
		assertTrue(progress.isUnlocked(2));
		assertEquals(progress.unlockTime(9002), progress.unlockTime(2));
	}

	@Test
	void theMissionsAChapterNeedsAreTheEditionsOwn() {
		final ProfileProgress.Inputs inputs = inputs();
		inputs.missionCounts = new java.util.HashMap<>();
		inputs.missionCounts.put("classic:C1", 2);
		final List<ProfileGame> games = new ArrayList<>();
		for (int mission = 0; mission < 2; mission++) {
			final ProfileGame game = mission(mission + 1, "C1", mission, "normal");
			game.mapKey = AchievementRules.missionKey("classic", "C1", mission);
			games.add(game);
		}
		assertTrue(ProfileProgress.rebuild(games, inputs, null).isUnlocked(9003));
		// The same two wins do not finish the three missions of the Reforged chapter.
		for (final ProfileGame game : games) {
			game.mapKey = game.mapKey.replace("classic", "reforged");
		}
		assertFalse(ProfileProgress.rebuild(games, inputs, null).isUnlocked(9003));
	}

	@Test
	void missionsWonBeforeTheLogCountAtTheStart() {
		final ProfileProgress.Inputs inputs = inputs();
		final List<String[]> earlier = new ArrayList<>();
		for (int mission = 0; mission < 3; mission++) {
			earlier.add(new String[] { AchievementRules.missionKey("reforged", "C1", mission), "normal" });
		}
		inputs.earlierWins = earlier;
		final ProfileProgress progress = ProfileProgress.rebuild(new ArrayList<ProfileGame>(), inputs, null);
		assertTrue(progress.isUnlocked(9003));
		assertEquals(-1, progress.unlockGame(9003));
		assertEquals(0, progress.unlockTime(9003));
	}

	@Test
	void raceSeriesCountWeightedWinsOfTheRaceChosen() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(melee(1, 1, "ai:normal"));
		games.add(melee(2, 1, "ai:easy"));
		// Another race, a custom map and a lost game count for nothing of this series.
		games.add(melee(3, 2, "ai:insane"));
		final ProfileGame custom = melee(4, 1, "ai:insane");
		custom.kind = ProfileGame.KIND_CUSTOM;
		games.add(custom);
		final ProfileGame lost = melee(5, 1, "ai:insane");
		lost.result = "defeat";
		games.add(lost);
		ProfileProgress progress = rebuild(games);
		assertArrayEquals(new double[] { 0.75, 2 }, progress.achievementCounter(9010), 1e-9);
		assertFalse(progress.isUnlocked(9010));
		games.add(melee(6, 1, "human"));
		progress = rebuild(games);
		assertFalse(progress.isUnlocked(9010));
		games.add(melee(7, 1, "ai:easy"));
		progress = rebuild(games);
		assertTrue(progress.isUnlocked(9010));
		assertEquals(7, progress.unlockTime(9010));
		assertEquals(6, progress.unlockGame(9010));
		assertFalse(progress.isUnlocked(9011));
		assertArrayEquals(new double[] { 2, 4 }, progress.achievementCounter(9011), 1e-9);
	}

	@Test
	void theRandomSeriesNeedsTheChosenRace() {
		final List<ProfileGame> games = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			// Drew an orc, but chose the random race.
			final ProfileGame game = melee(i + 1, 2, "human");
			game.chosenRace = 0;
			games.add(game);
		}
		ProfileProgress progress = rebuild(games);
		assertTrue(progress.isUnlocked(9012));
		assertFalse(progress.isUnlocked(9010));
		// A log without the column cannot tell: the games count for the race played.
		for (final ProfileGame game : games) {
			game.chosenRace = ProfileGame.NONE;
		}
		progress = rebuild(games);
		assertFalse(progress.isUnlocked(9012));
	}

	@Test
	void theChosenRaceIsReadFromTheLogItIsWrittenTo() {
		final String head = "#v3\n#columns\ttime\tsource\tresult\trace\tseconds\tflags\tkind\topponents\tchosenRace\n";
		final String text = head + "1\tcustom\tvictory\t2\t900\t\tmelee\thuman::1:2\t0\n"
				+ "2\tcustom\tvictory\t3\t900\t\tmelee\thuman::1:2\t0\n"
				// a game of the older log: no value, the race played counts
				+ "3\tcustom\tvictory\t2\t900\t\tmelee\thuman::1:2\t\n";
		final List<ProfileGame> games = ProfileGame.parse(text, null);
		assertEquals(0, games.get(0).chosenRace);
		assertEquals(ProfileGame.NONE, games.get(2).chosenRace);
		final ProfileProgress progress = rebuild(games);
		assertTrue(progress.isUnlocked(9012));
		assertArrayEquals(new double[] { 2, 2 }, progress.achievementCounter(9012), 1e-9);
	}

	@Test
	void aChapterIsTheMissionsTheListNamesNotTheInterludesBetweenThem(@org.junit.jupiter.api.io.TempDir final java.io.File temp)
			throws java.io.IOException {
		final AchievementDefs defs = AchievementDefs.parse("{ \"chapterList\": [ { \"id\": \"Human\", \"text\": \"X\", "
				+ "\"missionList\": [ { \"map\": \"Campaign\\\\Reforged\\\\ROC\\\\Human01.w3x\" }, "
				+ "{ \"map\": \"Campaign\\\\Reforged\\\\ROC\\\\Human02.w3x\" }, "
				+ "{ \"map\": \"Campaign\\\\Reforged\\\\ROC\\\\Human03.w3x\" } ] } ], "
				+ "\"campaignList\": [], \"achievementList\": [ "
				+ "{ \"id\": 9100, \"type\": \"chapter\", \"subtype\": \"Human\", \"difficulty\": [\"any\"] } ] }");
		assertNotNull(defs);
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.achievements = defs;
		inputs.catalog = CampaignKeysTest.catalog(temp);
		inputs.missionCounts = AchievementRules.missionCounts(inputs.catalog);
		final List<ProfileGame> games = new ArrayList<>();
		// The catalog's Human list is Human01, Human02, an interlude, Human03 and a cinematic.
		games.add(mission(1, "Human", 0, "normal"));
		games.add(mission(2, "Human", 1, "normal"));
		ProfileProgress progress = ProfileProgress.rebuild(games, inputs, null);
		assertFalse(progress.isUnlocked(9100));
		assertArrayEquals(new double[] { 2, 3 }, progress.achievementCounter(9100), 1e-9);
		games.add(mission(3, "Human", 3, "normal"));
		progress = ProfileProgress.rebuild(games, inputs, null);
		assertTrue(progress.isUnlocked(9100));
	}

	@Test
	void aCinematicBeforeAMapDoesNotHideTheLastMission(@org.junit.jupiter.api.io.TempDir final java.io.File temp)
			throws java.io.IOException {
		CampaignKeysTest.catalog(temp);
		final java.nio.file.Path list = new java.io.File(temp, "UI/CampaignInfoClassic.txt").toPath();
		final String text = new String(java.nio.file.Files.readAllBytes(list), java.nio.charset.StandardCharsets.UTF_8);
		// Human01, Human02, the cinematic, Human03.
		java.nio.file.Files.write(list, text.replace("Campaign/Classic/ROC/Human02Interlude.w3m", "Doodads/Cinematic/A.mdl")
				.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.achievements = AchievementDefs.classic();
		inputs.catalog = com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog.load(
				new com.etheller.warsmash.datasources.FolderDataSource(temp.toPath()), "UI\\CampaignInfo.txt");
		inputs.missionCounts = AchievementRules.missionCounts(inputs.catalog);
		final List<ProfileGame> games = new ArrayList<>();
		games.add(mission(1, "Human", 0, "normal"));
		games.add(mission(2, "Human", 1, "normal"));
		assertFalse(ProfileProgress.rebuild(games, inputs, null).isUnlocked(55));
		games.add(mission(3, "Human", 3, "normal"));
		final ProfileProgress progress = ProfileProgress.rebuild(games, inputs, null);
		assertTrue(progress.isUnlocked(55));
		assertArrayEquals(new double[] { 3, 3 }, progress.achievementCounter(55), 1e-9);
	}

	@Test
	void lanRulesCountVictoriesOverPeople() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(lan(1, "human"));
		games.add(lan(2, "ai:insane"));
		games.add(lan(3, "human", "human"));
		ProfileProgress progress = rebuild(games);
		// One against one: only the first game. Any game with a person: games 1 and 3. Several opponents: game 3.
		assertArrayEquals(new double[] { 1, 2 }, progress.achievementCounter(156), 1e-9);
		assertArrayEquals(new double[] { 2, 3 }, progress.achievementCounter(161), 1e-9);
		assertArrayEquals(new double[] { 1, 2 }, progress.achievementCounter(105), 1e-9);
		final ProfileGame cheat = lan(4, "human");
		cheat.cheat = true;
		games.add(cheat);
		games.add(lan(5, "human"));
		final ProfileGame lost = lan(6, "human");
		lost.result = "defeat";
		games.add(lost);
		progress = rebuild(games);
		assertTrue(progress.isUnlocked(156));
		assertEquals(5, progress.unlockTime(156));
		assertTrue(progress.isUnlocked(161));
		assertEquals(5, progress.unlockTime(161));
		assertFalse(progress.isUnlocked(105));
		games.add(lan(7, "human", "ai:easy"));
		progress = rebuild(games);
		assertTrue(progress.isUnlocked(105));
		assertEquals(7, progress.unlockTime(105));
	}

	@Test
	void gamesAfterACheatUnlockNothing() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(mission(10, "C1", 0, "hard"));
		games.add(mission(20, "C1", 1, "hard"));
		final ProfileGame cheated = mission(30, "C1", 2, "hard");
		cheated.cheat = true;
		games.add(cheated);
		ProfileProgress progress = rebuild(games);
		// The cheated mission is completed, yet it counts for no chapter achievement.
		assertTrue(progress.missions.get(AchievementRules.missionKey("reforged", "C1", 2)).won());
		assertFalse(progress.isUnlocked(9003));
		assertFalse(progress.isUnlocked(9004));
		assertArrayEquals(new double[] { 2, 3 }, progress.achievementCounter(9003), 1e-9);
		games.add(mission(40, "C1", 2, "hard"));
		progress = rebuild(games);
		assertTrue(progress.isUnlocked(9003));
		assertEquals(40, progress.unlockTime(9003));
		final List<ProfileGame> melee = new ArrayList<>();
		for (int i = 1; i <= 2; i++) {
			final ProfileGame win = melee(i, 1, "human");
			win.cheat = true;
			melee.add(win);
		}
		progress = rebuild(melee);
		assertFalse(progress.isUnlocked(9010));
		melee.add(melee(3, 1, "human"));
		melee.add(melee(4, 1, "human"));
		assertTrue(rebuild(melee).isUnlocked(9010));
	}

	@Test
	void theRebuildIsTheSameInAnyOrderOfTheLog() {
		final List<ProfileGame> games = new ArrayList<>();
		long time = 1;
		for (int mission = 0; mission < 3; mission++) {
			games.add(mission(time++, "C1", mission, "hard"));
		}
		games.add(melee(time++, 1, "ai:insane"));
		games.add(melee(time++, 1, "human"));
		games.add(lan(time++, "human"));
		final ProfileProgress first = rebuild(games);
		Collections.reverse(games);
		assertEquals(first.toJson(), rebuild(games).toJson());
		assertEquals(first.toJson(), rebuild(games).toJson());
		assertTrue(first.isUnlocked(9010));
	}

	@Test
	void newUnlocksAreThoseTheEarlierProgressLacked() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(melee(1, 1, "human"));
		games.add(melee(2, 1, "human"));
		final ProfileProgress first = rebuild(games);
		// No earlier progress: everything shown that is unlocked is new.
		assertEquals(Arrays.asList(9010), first.newAchievements);
		assertEquals(Collections.singleton(9010), first.unseen);
		first.markSeen(first.newAchievements);
		assertTrue(first.unseen.isEmpty());
		games.add(melee(3, 1, "human"));
		games.add(melee(4, 1, "human"));
		games.add(mission(5, "C1", 0, "easy"));
		games.add(mission(6, "C1", 1, "easy"));
		games.add(mission(7, "C1", 2, "easy"));
		final ProfileProgress second = ProfileProgress.rebuild(games, inputs(), first);
		// The unlock of 9010 is not new again and keeps its time; the others come in the order they were reached.
		assertEquals(Arrays.asList(9011, 9003), second.newAchievements);
		assertEquals(2, second.unlockTime(9010));
		assertEquals(new java.util.TreeSet<>(Arrays.asList(9003, 9011)), second.unseen);
		final ProfileProgress third = ProfileProgress.rebuild(games, inputs(), second);
		assertTrue(third.newAchievements.isEmpty());
		assertEquals(second.unseen, third.unseen);
	}

	@Test
	void anOlderRepeatOfARuleIsUnlockedButNeverNew() {
		final List<ProfileGame> games = new ArrayList<>();
		long time = 1;
		for (int mission = 0; mission < 3; mission++) {
			games.add(mission(time++, "C1", mission, "hard"));
		}
		games.add(mission(time++, "C2", 0, "hard"));
		games.add(mission(time++, "C2", 1, "hard"));
		final ProfileProgress progress = rebuild(games);
		assertTrue(progress.isUnlocked(2));
		assertFalse(progress.newAchievements.contains(2));
		assertTrue(progress.newAchievements.contains(9002));
		assertTrue(rebuildDefs().isHidden(2));
		assertFalse(rebuildDefs().isHidden(9002));
		assertEquals(11, rebuildDefs().visibleCount());
	}

	private static AchievementDefs rebuildDefs() {
		return defs();
	}

	@Test
	void anUnlockStaysWhenTheLogIsCut() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(melee(1, 1, "human"));
		games.add(melee(2, 1, "human"));
		final ProfileProgress first = rebuild(games);
		final ProfileProgress cut = ProfileProgress.rebuild(new ArrayList<ProfileGame>(), inputs(), first);
		assertTrue(cut.isUnlocked(9010));
		assertEquals(2, cut.unlockTime(9010));
		assertEquals(1, cut.unlockGame(9010));
		assertTrue(cut.newAchievements.isEmpty());
	}

	@Test
	void withoutDefinitionsNothingIsWorkedOutAndTheEarlierOnesStay() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(melee(1, 1, "human"));
		games.add(melee(2, 1, "human"));
		final ProfileProgress first = rebuild(games);
		final ProfileProgress.Inputs none = new ProfileProgress.Inputs();
		final ProfileProgress again = ProfileProgress.rebuild(games, none, first);
		assertTrue(again.isUnlocked(9010));
		assertTrue(again.newAchievements.isEmpty());
		assertTrue(ProfileProgress.rebuild(games, none, null).achievements.isEmpty());
	}

	@Test
	void theUnlocksAndCountersSurviveTheFile() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(melee(1, 1, "human"));
		games.add(melee(2, 1, "human"));
		games.add(melee(3, 1, "human"));
		final ProfileProgress progress = rebuild(games);
		final ProfileProgress read = ProfileProgress.fromJson(progress.toJson(), false);
		assertNotNull(read);
		assertTrue(read.isUnlocked(9010));
		assertEquals(2, read.unlockTime(9010));
		assertEquals(1, read.unlockGame(9010));
		assertArrayEquals(new double[] { 3, 4 }, read.achievementCounter(9011), 1e-9);
		assertEquals(progress.unseen, read.unseen);
		assertEquals(progress.toJson(), read.toJson());
	}

	@Test
	void theRewardPortraitComesFromTheListOrTheIdsPlace() {
		final AchievementDefs defs = defs();
		// A list that names the portrait gives that one.
		assertEquals(7, defs.rewardPortrait(9001));
		// A fake id with neither a portrait nor a place in the numbering has none.
		assertEquals(AchievementDefs.NO_PORTRAIT, defs.rewardPortrait(9002));
		// An id the list does not define has none either.
		assertEquals(AchievementDefs.NO_PORTRAIT, defs.rewardPortrait(53));
		// Id 60 is placed among the portraits of the series that begins at id 53 (portrait id - 48).
		assertEquals(12, defs.rewardPortrait(60));
		// An older repeat gives the portrait of the later definition, as the reward is one.
		assertEquals(AchievementRules.portraitOf(64), defs.rewardPortrait(2));
	}

	@Test
	void theNumberingOfThePortraitsFollowsTheLists() {
		assertEquals(5, AchievementRules.portraitOf(53));
		assertEquals(62, AchievementRules.portraitOf(110));
		assertEquals(69, AchievementRules.portraitOf(111));
		assertEquals(113, AchievementRules.portraitOf(155));
		assertEquals(116, AchievementRules.portraitOf(156));
		assertEquals(120, AchievementRules.portraitOf(160));
		assertEquals(116, AchievementRules.portraitOf(161));
		assertEquals(120, AchievementRules.portraitOf(165));
		assertEquals(15, AchievementRules.portraitOf(1));
		assertEquals(56, AchievementRules.portraitOf(52));
		assertEquals(18, AchievementRules.portraitOf(3));
		assertEquals(18, AchievementRules.portraitOf(4));
		assertEquals(AchievementDefs.NO_PORTRAIT, AchievementRules.portraitOf(166));
		assertEquals(AchievementRules.NONE, AchievementRules.twinOf(3));
		assertEquals(63, AchievementRules.twinOf(1));
		assertEquals(75, AchievementRules.twinOf(23));
		assertEquals(104, AchievementRules.twinOf(52));
		assertEquals(AchievementRules.NONE, AchievementRules.twinOf(53));
	}

	@Test
	void missionKeysAreNamedByEditionSectionAndNumber() {
		assertEquals("reforged:HumanEx:03", AchievementRules.missionKey("reforged", "HumanEx", 2));
		assertEquals("classic:Orc:10", AchievementRules.missionKey(AchievementRules.editionName(false), "Orc", 9));
	}
}
