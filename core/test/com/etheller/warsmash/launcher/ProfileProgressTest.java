package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProfileProgressTest {
	private static final String CAMPAIGN = "reforged:HumanEx";
	private static final long DAY = 86_400_000L;

	@TempDir
	File temp;

	private static String key(final int mission) {
		return CAMPAIGN + ":" + (mission < 10 ? "0" : "") + mission;
	}

	private static ProfileProgress.Inputs inputs() {
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		final Map<String, Integer> references = new HashMap<>();
		for (int i = 1; i <= 10; i++) {
			references.put(key(i), 1000);
		}
		inputs.references = references;
		inputs.missionCounts = Collections.singletonMap(CAMPAIGN, 10);
		return inputs;
	}

	private static ProfileGame mission(final long time, final int mission, final String difficulty, final double q) {
		final ProfileGame game = new ProfileGame();
		game.time = time;
		game.source = ProfileGame.SOURCE_CAMPAIGN;
		game.result = "victory";
		game.mapKey = key(mission);
		game.difficulty = difficulty;
		game.totalScore = (int) Math.round(q * 1000);
		game.seconds = 900;
		return game;
	}

	private static ProfileGame match(final long time, final String result, final int minutes, final String race,
			final String... opponents) {
		final ProfileGame game = new ProfileGame();
		game.time = time;
		game.source = ProfileGame.SOURCE_CUSTOM;
		game.result = result;
		game.seconds = minutes * 60;
		game.opponents = Arrays.asList(opponents);
		return game;
	}

	/** Every mission of the campaign played the same way, as the reference model does. */
	private static ProfileProgress wholeCampaign(final Object... plan) {
		final List<ProfileGame> games = new ArrayList<>();
		long time = 1;
		for (int step = 0; step < plan.length; step += 2) {
			for (int mission = 1; mission <= 10; mission++) {
				games.add(mission(time++, mission, (String) plan[step], (Double) plan[step + 1]));
			}
		}
		return ProfileProgress.rebuild(games, inputs(), null);
	}

	private static void assertCampaign(final double rating, final int tier, final ProfileProgress progress) {
		final ProfileProgress.Campaign campaign = progress.campaigns.get(CAMPAIGN);
		assertNotNull(campaign);
		assertEquals(rating, campaign.rating, 0.005);
		assertEquals(tier, campaign.tier);
	}

	@Test
	void experienceNeededPerLevelAndTotal() {
		assertEquals(300, AccountXp.toNext(1));
		assertEquals(350, AccountXp.toNext(2));
		assertEquals(300 + (50 * 48), AccountXp.toNext(49));
		assertEquals(73500, AccountXp.totalForMaxLevel());
		assertEquals(1, AccountXp.levelOf(299).level);
		assertEquals(2, AccountXp.levelOf(300).level);
		assertEquals(50, AccountXp.levelOf(73500).level);
		assertEquals(50, AccountXp.levelOf(1_000_000).level);
		assertEquals(0, AccountXp.levelOf(1_000_000).needed);
		assertEquals(49, AccountXp.levelOf(73499).level);
	}

	@Test
	void matchExperienceExamples() {
		assertEquals(125, AccountXp.matchXp("victory", 15, Arrays.asList("ai:normal"), false, 0));
		assertEquals(87, AccountXp.matchXp("defeat", 20, Arrays.asList("ai:insane", "ai:insane"), false, 0));
		assertEquals(78, AccountXp.matchXp("victory", 15, Arrays.asList("human"), false, 9));
		assertEquals(0, AccountXp.matchXp("victory", 2, Arrays.asList("ai:easy"), false, 0));
		assertEquals(0, AccountXp.matchXp("quit", 30, Arrays.asList("ai:normal"), false, 0));
		assertEquals(94, AccountXp.matchXp("victory", 15, Arrays.asList("ai:normal"), true, 0));
		assertEquals(13, AccountXp.matchXp("victory", 15, Arrays.asList("ai:normal"), false, 16));
	}

	@Test
	void missionScenariosMatchTheModel() {
		final CampaignMastery.Mission a = new CampaignMastery.Mission();
		final double[] gainsA = { 100, 10, 5, 2.5, 1.25, 0.625, 0.3125, 0.15625, 0.078125, 0.0390625 };
		for (final double gain : gainsA) {
			assertEquals(gain, CampaignMastery.win(a, CampaignMastery.NORMAL, 1.0, 1.0), 1e-9);
		}
		assertEquals(119.96, a.points, 0.01);
		final CampaignMastery.Mission b = new CampaignMastery.Mission();
		final double[] gainsB = { 100, 37, 39, 41, 43, 45, 15, 7.5, 3.75, 1.875 };
		for (int i = 0; i < gainsB.length; i++) {
			assertEquals(gainsB[i],
					CampaignMastery.win(b, CampaignMastery.NORMAL, Math.min(1.5, 1.0 + (0.1 * i)), 1.0), 1e-9);
		}
		final CampaignMastery.Mission c = new CampaignMastery.Mission();
		for (int i = 0; i < 3; i++) {
			CampaignMastery.win(c, CampaignMastery.NORMAL, 1.0, 1.0);
		}
		assertEquals(175, CampaignMastery.win(c, CampaignMastery.HARD, 1.0, 1.0), 1e-9);
		assertEquals(15, CampaignMastery.win(c, CampaignMastery.HARD, 1.0, 1.0), 1e-9);
		final CampaignMastery.Mission d = new CampaignMastery.Mission();
		assertEquals(60, CampaignMastery.win(d, CampaignMastery.EASY, 1.0, 1.0), 1e-9);
		assertEquals(6, CampaignMastery.win(d, CampaignMastery.EASY, 1.0, 1.0), 1e-9);
	}

	@Test
	void campaignTiersMatchTheModel() {
		assertCampaign(1.00, 3, wholeCampaign("normal", 1.0));
		assertCampaign(1.50, 4, wholeCampaign("normal", 1.5));
		assertCampaign(2.27, 5,
				wholeCampaign("normal", 1.0, "normal", 1.5, "normal", 1.5, "normal", 1.5));
		assertCampaign(2.75, 6, wholeCampaign("normal", 1.0, "hard", 1.0));
		assertCampaign(3.05, 7, wholeCampaign("normal", 1.0, "hard", 1.2));
		assertCampaign(0.72, 2, wholeCampaign("easy", 1.0, "easy", 1.0, "easy", 1.0, "easy", 1.0, "easy", 1.0,
				"easy", 1.0, "easy", 1.0, "easy", 1.0, "easy", 1.0, "easy", 1.0));
		final Object[] tenNormal = new Object[20];
		for (int i = 0; i < 20; i += 2) {
			tenNormal[i] = "normal";
			tenNormal[i + 1] = 1.0;
		}
		assertCampaign(1.20, 3, wholeCampaign(tenNormal));
		assertCampaign(4.34, 7, wholeCampaign("normal", 1.5, "hard", 1.5, "hard", 1.5, "hard", 1.5));
	}

	@Test
	void aMissionWonFromASaveCountsThreeQuarters() {
		final ProfileGame normal = mission(1, 1, "normal", 1.0);
		final ProfileGame save = mission(1, 1, "normal", 1.0);
		save.saveLoaded = true;
		final ProfileProgress full = ProfileProgress.rebuild(Arrays.asList(normal), inputs(), null);
		final ProfileProgress partial = ProfileProgress.rebuild(Arrays.asList(save), inputs(), null);
		assertEquals(100, full.missions.get(key(1)).points, 1e-9);
		assertEquals(75, partial.missions.get(key(1)).points, 1e-9);
		assertEquals(1, partial.missions.get(key(1)).wins[CampaignMastery.NORMAL]);
		assertEquals(full.xp, partial.xp);
	}

	@Test
	void aCheatedMissionIsCompletedButGivesNothing() {
		final ProfileGame cheat = mission(1, 1, "normal", 1.0);
		cheat.cheat = true;
		final ProfileProgress progress = ProfileProgress.rebuild(Arrays.asList(cheat), inputs(), null);
		final CampaignMastery.Mission state = progress.missions.get(key(1));
		assertNotNull(state);
		assertTrue(state.won());
		assertTrue(state.wonAt(CampaignMastery.NORMAL));
		assertFalse(state.earned());
		assertEquals(0, state.points, 1e-9);
		assertEquals(0, state.wins[CampaignMastery.NORMAL]);
		assertEquals(-1, state.firstScore);
		assertEquals(0, progress.xp);
		assertEquals(0, cheat.xp);
	}

	@Test
	void earlierWonMissionsCountAsWinsOfFullResult() {
		final ProfileProgress.Inputs inputs = inputs();
		inputs.earlierWins = Arrays.asList(new String[] { key(1), "hard" }, new String[] { key(2), "normal" });
		final ProfileProgress progress = ProfileProgress.rebuild(new ArrayList<ProfileGame>(), inputs, null);
		assertEquals(150, progress.missions.get(key(1)).points, 1e-9);
		assertEquals(100, progress.missions.get(key(2)).points, 1e-9);
		assertEquals(1, progress.missions.get(key(1)).wins[CampaignMastery.HARD]);
		assertEquals(0, progress.xp);
		// a played victory after it is a repeat, not a first clear
		final ProfileProgress after = ProfileProgress.rebuild(Arrays.asList(mission(5, 2, "normal", 1.0)), inputs, null);
		assertEquals(110, after.missions.get(key(2)).points, 1e-9);
	}

	@Test
	void withoutAReferenceTheFirstVictoryIsTheReference() {
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		final ProfileProgress progress = ProfileProgress.rebuild(Arrays.asList(mission(1, 1, "normal", 0.5),
				mission(2, 1, "normal", 1.0)), inputs, null);
		// 500 is the reference, so the first is q = 1 (100 points) and 1000 is q = 1.5 (improvement of 0.5)
		assertEquals(1.5, progress.missions.get(key(1)).best[CampaignMastery.NORMAL], 1e-9);
		assertEquals(100 + (150 * 0.5) + 20 * 1.5, progress.missions.get(key(1)).points, 1e-9);
	}

	@Test
	void classicAndReforgedAreSeparate() {
		final ProfileGame reforged = mission(1, 1, "normal", 1.0);
		final ProfileGame classic = mission(2, 1, "normal", 1.0);
		classic.mapKey = "classic:HumanEx:01";
		final ProfileProgress.Inputs inputs = inputs();
		final Map<String, Integer> counts = new HashMap<>();
		counts.put(CAMPAIGN, 10);
		counts.put("classic:HumanEx", 10);
		inputs.missionCounts = counts;
		final ProfileProgress progress = ProfileProgress.rebuild(Arrays.asList(reforged, classic), inputs, null);
		assertEquals(2, progress.campaigns.size());
		assertEquals(0.1, progress.campaigns.get("classic:HumanEx").rating, 1e-9);
		assertEquals(0.1, progress.campaigns.get(CAMPAIGN).rating, 1e-9);
		assertEquals(1, progress.editionTier("classic"));
		assertEquals(1, progress.editionTier("reforged"));
		assertEquals(0, progress.editionTier("custom"));
	}

	@Test
	void aCustomCampaignGivesExperienceButNoMastery() {
		final ProfileGame custom = mission(1, 1, "normal", 1.0);
		custom.customCampaign = true;
		custom.mapKey = "custom:MyCampaign:Level1";
		final ProfileProgress progress = ProfileProgress.rebuild(Arrays.asList(custom), inputs(), null);
		assertTrue(progress.missions.isEmpty());
		assertTrue(progress.campaigns.isEmpty());
		assertEquals(60, progress.xp);
	}

	@Test
	void campaignExperienceIsGivenForTheFirstThreeVictories() {
		final List<ProfileGame> games = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			games.add(mission(i + 1, 1, "hard", 1.0));
		}
		assertEquals(3 * 90, ProfileProgress.rebuild(games, inputs(), null).xp);
	}

	@Test
	void winsForTheIconAreWeighted() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(match(1, "victory", 15, "x", "ai:easy"));
		games.add(match(2, "victory", 15, "x", "ai:normal"));
		games.add(match(3, "victory", 15, "x", "ai:insane"));
		games.add(match(4, "victory", 15, "x", "human"));
		games.add(match(5, "defeat", 15, "x", "ai:insane"));
		final ProfileGame custom = match(6, "victory", 15, "x", "ai:insane");
		custom.kind = ProfileGame.KIND_CUSTOM;
		games.add(custom);
		final ProfileGame cheat = match(7, "victory", 15, "x", "ai:insane");
		cheat.cheat = true;
		games.add(cheat);
		games.get(3).race = 2;
		final ProfileProgress progress = ProfileProgress.rebuild(games, inputs(), null);
		assertEquals(0.25 + 0.5 + 1.0 + 1.0, progress.weightedWinsTotal, 1e-9);
		assertEquals(1.0, progress.weightedWins[2], 1e-9);
		assertEquals(1.75, progress.weightedWins[0], 1e-9);
		assertEquals(0, ProfileProgress.iconTier(0, true));
		assertEquals(1, ProfileProgress.iconTier(0, false));
		assertEquals(2, ProfileProgress.iconTier(25, false));
		assertEquals(5, ProfileProgress.iconTier(1500, false));
		assertEquals(2, ProfileProgress.iconTier(25, true));
		assertEquals(6, ProfileProgress.iconTier(1500, true));
	}

	@Test
	void theDailyLimitAndTheRulesOfNoExperience() {
		final List<ProfileGame> games = new ArrayList<>();
		for (int i = 0; i < 17; i++) {
			games.add(match(DAY + i, "victory", 12, "x", "ai:normal"));
		}
		// 8 x 100, 8 x 50, 1 x 10
		assertEquals(800 + 400 + 10, ProfileProgress.rebuild(games, inputs(), null).xp);
		final ProfileGame afk = match(1, "victory", 12, "x", "ai:normal");
		afk.actions = 12 * 4;
		final ProfileGame active = match(2, "victory", 12, "x", "ai:normal");
		active.actions = 12 * 5;
		final ProfileGame observer = match(3, "victory", 12, "x", "ai:normal");
		observer.observer = true;
		assertEquals(100, ProfileProgress.rebuild(Arrays.asList(afk, active, observer), inputs(), null).xp);
	}

	@Test
	void olderRowsCountWithDefaults() throws IOException {
		final String text = "#v3\n#columns\ttime\tsource\tresult\trace\tmap\tmapName\tcampaign\tcustomCampaign\tseconds\t"
				+ "difficulty\ttotalScore\theroScore\tunitScore\tresourceScore\tflags\n"
				+ "1000\tcustom\tvictory\t1\tMaps/a.w3x\tA\t\t\t900\t\t\t\t\t\t\n"
				+ "2000\tcustom\tdefeat\t0\t\t\t\t\t\t\t\t\t\t\tlegacy\n"
				+ "3000\tcampaign\tvictory\t2\tMaps/c1.w3x\tC\t3\t\t900\thard\t800\t0\t0\t0\t\n"
				+ "cut line\n";
		final List<ProfileGame> games = ProfileGame.parse(text, null);
		assertEquals(3, games.size());
		assertEquals(ProfileGame.KIND_MELEE, games.get(0).kind);
		assertEquals(Arrays.asList("ai:normal"), games.get(0).opponents);
		assertEquals(ProfileGame.NONE, games.get(0).actions);
		assertTrue(games.get(1).legacy);
		assertEquals("classic:c3:Maps/c1.w3x", games.get(2).mapKey);
		final ProfileProgress progress = ProfileProgress.rebuild(games, inputs(), null);
		// melee win: 100 x 1.25 (15 of 12 minutes); legacy defeat 20; campaign hard first q=1: 90
		assertEquals(125 + 20 + 90, progress.xp);
		assertEquals(0.5, progress.weightedWinsTotal, 1e-9);
		assertEquals(0.5, progress.weightedWins[1], 1e-9);
	}

	@Test
	void newColumnsAreRead() {
		final String text = "#v4\n#columns\ttime\tsource\tkind\tresult\trace\tmapKey\tseconds\tdifficulty\topponents\t"
				+ "totalScore\tactions\tflags\n"
				+ "1\tlan\tcustom\tvictory\t3\tm.w3x\t1200\t\thuman::2:1,ai:easy:3:2\t\t500\tcheat,saveLoaded\n";
		final ProfileGame game = ProfileGame.parse(text, null).get(0);
		assertEquals(ProfileGame.KIND_CUSTOM, game.kind);
		assertEquals(Arrays.asList("human", "ai:easy"), game.opponents);
		assertEquals(500, game.actions);
		assertTrue(game.cheat);
		assertTrue(game.saveLoaded);
		assertEquals("m.w3x", game.mapKey);
	}

	@Test
	void campaignRowsOfEveryAgeCountAsTheSameMissions() throws IOException {
		final com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog catalog = CampaignKeysTest
				.catalog(this.temp);
		final String head = "#v3\n#columns\ttime\tsource\tresult\trace\tmap\tmapName\tcampaign\tcustomCampaign\tseconds\tdifficulty\ttotalScore\theroScore\tunitScore\tresourceScore\tflags\tkind\tmapKey\n";
		final String text = head
				// no key at all: the campaign's number and the map's path
				+ "10\tcampaign\tvictory\t1\tCampaign/Classic/ROC/Human01.w3m\tA\t1\t\t900\tnormal\t1000\t0\t0\t0\t\tcampaign\t\n"
				// the engine's path form, in lower case
				+ "20\tcampaign\tvictory\t1\tCampaign/Reforged/ROC/Human02.w3x\tB\t1\t\t900\thard\t1000\t0\t0\t0\t\tcampaign\treforged:campaign/reforged/roc/human02\n"
				// the key of today
				+ "30\tcampaign\tvictory\t1\tx\tC\t1\t\t900\tnormal\t1000\t0\t0\t0\t\tcampaign\tclassic:Human:04\n"
				// a campaign of the player's own keeps its own key
				+ "40\tcampaign\tvictory\t1\tx\tD\t1000\tMy.w3n\t900\tnormal\t1000\t0\t0\t0\t\tcampaign\tcustom:My.w3n:a.w3x\n";
		final List<ProfileGame> games = ProfileGame.parse(text, catalog);
		assertEquals(4, games.size());
		assertEquals("classic:Human:01", games.get(0).mapKey);
		assertEquals("reforged:Human:02", games.get(1).mapKey);
		assertEquals("classic:Human:04", games.get(2).mapKey);
		assertEquals("custom:My.w3n:a.w3x", games.get(3).mapKey);
		assertTrue(games.get(3).customCampaign);
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.missionCounts = com.etheller.warsmash.launcher.AchievementRules.missionCounts(catalog);
		final ProfileProgress progress = ProfileProgress.rebuild(games, inputs, null);
		assertEquals(new java.util.TreeSet<>(Arrays.asList("classic:Human:01", "reforged:Human:02", "classic:Human:04")),
				progress.missions.keySet());
		assertTrue(progress.campaigns.containsKey("classic:Human"));
		assertTrue(progress.campaigns.containsKey("reforged:Human"));
		assertEquals(4, progress.campaigns.get("classic:Human").missions);
	}

	@Test
	void rebuildIsDeterministicAndOrderedByTime() {
		final List<ProfileGame> games = new ArrayList<>();
		games.add(mission(30, 1, "normal", 1.2));
		games.add(mission(10, 1, "normal", 1.0));
		games.add(mission(20, 2, "hard", 0.9));
		games.add(match(DAY, "victory", 15, "x", "ai:normal", "ai:easy"));
		final ProfileProgress first = ProfileProgress.rebuild(games, inputs(), null);
		Collections.reverse(games);
		final ProfileProgress second = ProfileProgress.rebuild(games, inputs(), null);
		assertEquals(first.toJson(), second.toJson());
		assertEquals(first.toJson(), ProfileProgress.rebuild(games, inputs(), null).toJson());
		// the games came in the order 30, 10: the one at time 10 is the first clear
		assertEquals(100 + (150 * 0.2) + (20 * 1.2), first.missions.get(key(1)).points, 1e-9);
	}

	@Test
	void theFileIsACacheThatIsRebuiltWhenStale() throws IOException {
		final File file = new File(this.temp, ProfileProgress.FILE);
		final List<ProfileGame> games = new ArrayList<>();
		games.add(mission(1, 1, "hard", 1.0));
		final ProfileProgress made = ProfileProgress.load(file, games, inputs());
		assertTrue(file.isFile());
		final ProfileProgress read = ProfileProgress.fromJson(new String(Files.readAllBytes(file.toPath()),
				StandardCharsets.UTF_8), false);
		assertNotNull(read);
		assertEquals(made.toJson(), read.toJson());
		// a copy that was made from another count of games is made again
		games.add(mission(2, 2, "normal", 1.0));
		final ProfileProgress more = ProfileProgress.load(file, games, inputs());
		assertEquals(2, more.missions.size());
		assertEquals(2, ProfileProgress.fromJson(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8),
				false).missions.size());
		// a damaged file is made again
		Files.write(file.toPath(), "{not json".getBytes(StandardCharsets.UTF_8));
		assertEquals(2, ProfileProgress.load(file, games, inputs()).missions.size());
	}

	@Test
	void theHighestTierAndTheAchievementsStay() {
		final ProfileProgress earlier = wholeCampaign("normal", 1.0, "hard", 1.2);
		earlier.achievements.put("campaignAny", 99L);
		assertEquals(7, earlier.campaigns.get(CAMPAIGN).highestTier);
		final ProfileProgress later = ProfileProgress.rebuild(new ArrayList<ProfileGame>(), inputs(), earlier);
		assertEquals(7, later.campaigns.get(CAMPAIGN).highestTier);
		assertEquals(0, later.campaigns.get(CAMPAIGN).tier);
		assertEquals(Long.valueOf(99), later.achievements.get("campaignAny"));
	}

	/** What the log cannot give back (the highest tiers, the achievements of games no longer in it) outlives damage. */
	@Test
	void aDamagedOrLaterProgressFileLosesNothing() throws java.io.IOException {
		final File file = new File(this.temp, ProfileProgress.FILE);
		final ProfileProgress before = new ProfileProgress();
		before.achievements.put("campaignAny", 99L);
		before.write(file);
		final byte[] whole = Files.readAllBytes(file.toPath());
		for (int at = 0; at < whole.length; at += 7) {
			Files.write(file.toPath(), java.util.Arrays.copyOf(whole, at));
			final ProfileProgress read = ProfileProgress.load(file, java.util.Collections.emptyList(),
					new ProfileProgress.Inputs());
			assertEquals(Long.valueOf(99), read.achievements.get("campaignAny"), "cut at " + at);
			before.write(file);
		}
		final byte[] later = new String(whole, java.nio.charset.StandardCharsets.UTF_8)
				.replaceFirst("(\"?format\"?: ?)\\d+", "$199").getBytes(java.nio.charset.StandardCharsets.UTF_8);
		Files.write(file.toPath(), later);
		before.write(file);
		boolean kept = false;
		for (final File other : this.temp.listFiles()) {
			kept |= java.util.Arrays.equals(later, Files.readAllBytes(other.toPath()));
		}
		assertTrue(kept);
	}

	/** A game lost to a damaged file and another one played leave as many games as before. */
	@Test
	void theFileOfOtherGamesIsNotTakenForTheseWhenThereAreAsMany() {
		final File file = new File(this.temp, ProfileProgress.FILE);
		final List<ProfileGame> games = new ArrayList<>(Arrays.asList(mission(1, 1, "hard", 1), mission(2, 2, "hard", 1)));
		assertEquals(2, ProfileProgress.load(file, games, inputs()).missions.size());
		games.set(1, mission(3, 1, "easy", 1));
		final ProfileProgress progress = ProfileProgress.load(file, games, inputs());
		assertEquals(ProfileProgress.rebuild(games, inputs(), null).xp, progress.xp);
		assertEquals(Collections.singleton(key(1)), progress.missions.keySet());
		assertEquals(progress.toJson(), ProfileProgress.load(file, games, inputs()).toJson());
	}
}
