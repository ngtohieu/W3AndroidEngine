package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/** A profile's progress with one set of game data, with another one or none, and with the first again. */
class ProgressOfOtherDataTest {
	private static final String HEAD = "#v3\n#columns\ttime\tsource\tresult\trace\tmap\tmapName\tcampaign\tcustomCampaign\tseconds\tdifficulty\ttotalScore\theroScore\tunitScore\tresourceScore\tflags\tkind\tmapKey\n";
	/** The Frozen Throne of 1.29, which names its campaigns as Reign of Chaos does. */
	private static final String EXPANSION = "[Index]\r\nCampaignList=\"Human\",\"NightElf\"\r\n"
			+ "[Human]\r\nHeader=\"H\"\r\nName=\"Alliance\"\r\nDefaultOpen=1\r\n"
			+ "Mission0=\"C1\",\"X1\",\"Maps\\FrozenThrone\\Campaign\\HumanX01.w3x\"\r\n"
			+ "[NightElf]\r\nHeader=\"N\"\r\nName=\"Sentinels\"\r\nDefaultOpen=0\r\n"
			+ "Mission0=\"C1\",\"N1\",\"Maps\\FrozenThrone\\Campaign\\NightElfX01.w3x\"\r\n";

	@TempDir
	File temp;
	private CampaignCatalog reforged;
	private CampaignCatalog expansion;
	private File file;
	private final List<String> rows = new ArrayList<>();

	@BeforeEach
	void data() throws IOException {
		this.reforged = CampaignKeysTest.catalog(new File(this.temp, "reforged"));
		final File older = new File(this.temp, "older");
		new File(older, "UI").mkdirs();
		Files.write(new File(older, "UI/CampaignStrings_exp.txt").toPath(), EXPANSION.getBytes(StandardCharsets.UTF_8));
		this.expansion = CampaignCatalog.load(new FolderDataSource(older.toPath()), "UI\\CampaignStrings_exp.txt");
		this.file = new File(this.temp, ProfileProgress.FILE);
	}

	private void won(final String difficulty, final int score, final String key) {
		won("x", 1, difficulty, score, key);
	}

	private void won(final String map, final int campaign, final String difficulty, final int score, final String key) {
		this.rows.add((10 * (this.rows.size() + 1)) + "\tcampaign\tvictory\t1\t" + map + "\tA\t" + campaign + "\t\t900\t" + difficulty
				+ "\t" + score + "\t0\t0\t0\t\tcampaign\t" + key + "\n");
	}

	private List<ProfileGame> games(final CampaignCatalog catalog) {
		return ProfileGame.parse(HEAD + String.join("", this.rows), catalog);
	}

	private static ProfileProgress.Inputs inputs(final CampaignCatalog catalog, final AchievementDefs defs) {
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.missionCounts = AchievementRules.missionCounts(catalog);
		inputs.catalog = catalog;
		inputs.achievements = defs;
		return inputs;
	}

	private ProfileProgress open(final CampaignCatalog catalog) {
		return open(catalog, catalog == null ? null : AchievementDefs.classic());
	}

	private ProfileProgress open(final CampaignCatalog catalog, final AchievementDefs defs) {
		return ProfileProgress.load(this.file, games(catalog), inputs(catalog, defs));
	}

	/** The whole Human campaign of both editions, some of it logged before the missions had their keys. */
	private void humanCampaigns() {
		for (final String map : new String[] { "human01", "human02", "human02interlude", "human03" }) {
			won("hard", 1000, "classic:campaign/classic/roc/" + map);
		}
		won("normal", 1000, "reforged:campaign/reforged/roc/human01");
		won("Campaign/Reforged/ROC/Human02.w3x", 1, "easy", 1000, "reforged:Human:02");
		won("Campaign\\Classic\\ROC\\Prologue01.w3m", 0, "easy", 1000, "");
		won("normal", 1000, "classic:Orc:01");
	}

	private static Map<String, String> standing(final ProfileProgress progress) {
		final Map<String, String> standing = new TreeMap<>();
		standing.put("xp", String.valueOf(progress.xp));
		standing.put("achievements", progress.achievements.toString());
		for (final Map.Entry<String, CampaignMastery.Mission> entry : progress.missions.entrySet()) {
			final CampaignMastery.Mission mission = entry.getValue();
			standing.put(entry.getKey(), mission.points + " " + mission.won() + " " + mission.wonAt(CampaignMastery.HARD));
		}
		for (final Map.Entry<String, ProfileProgress.Campaign> entry : progress.campaigns.entrySet()) {
			final ProfileProgress.Campaign campaign = entry.getValue();
			standing.put(entry.getKey(),
					campaign.rating + " " + campaign.tier + " " + campaign.highestTier + " " + campaign.missions);
		}
		for (final Map.Entry<Integer, double[]> entry : progress.achievementCounters.entrySet()) {
			standing.put("achievement " + entry.getKey(), entry.getValue()[0] + " of " + entry.getValue()[1]);
		}
		return standing;
	}

	/** What {@code later} has of the things in {@code first}; it may know more of other campaigns. */
	private static Map<String, String> of(final Map<String, String> first, final ProfileProgress later) {
		final Map<String, String> same = standing(later);
		same.keySet().retainAll(first.keySet());
		return same;
	}

	@Test
	void otherDataAndNoneLowerNothingAndTheFirstBringBackTheSame() {
		humanCampaigns();
		final Map<String, String> first = standing(open(this.reforged));
		assertTrue(first.containsKey("classic:Human"), first.toString());
		for (final CampaignCatalog other : new CampaignCatalog[] { this.expansion, null }) {
			assertEquals(first, of(first, open(other)));
			assertEquals(first, of(first, open(other)));
			assertEquals(first, of(first, open(this.reforged)));
		}
	}

	/** The copy an earlier launcher made has no names of the missions and nothing of the data it was made with. */
	@Test
	void theFileOfAnEarlierLauncherKeepsWhatTheDataDoNotKnow() throws IOException {
		humanCampaigns();
		final ProfileProgress first = open(this.reforged);
		final com.badlogic.gdx.utils.JsonValue json = new com.badlogic.gdx.utils.JsonReader()
				.parse(new String(Files.readAllBytes(this.file.toPath()), StandardCharsets.UTF_8));
		for (final String later : new String[] { "missionNames", "missionCounts", "highestTier", "dataKnown", "lost" }) {
			json.remove(later);
		}
		Files.write(this.file.toPath(),
				json.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json).getBytes(StandardCharsets.UTF_8));
		final ProfileProgress other = open(this.expansion);
		for (final Map.Entry<String, ProfileProgress.Campaign> entry : first.campaigns.entrySet()) {
			final ProfileProgress.Campaign campaign = other.campaigns.get(entry.getKey());
			assertTrue(campaign != null, entry.getKey());
			assertTrue(campaign.rating >= entry.getValue().rating, entry.getKey() + " " + campaign.rating);
			assertTrue(campaign.tier >= entry.getValue().tier, entry.getKey());
		}
		assertEquals(first.achievements, other.achievements);
		assertEquals(standing(first), of(standing(first), open(this.reforged)));
	}

	/** The games' keys are the same with both data, so only what the data are tells that the copy is not theirs. */
	@Test
	void aCopyMadeWithOtherDataIsCountedAgainWhenTheDataReturn() {
		won("hard", 1000, "classic:Human:01");
		won("hard", 1000, "classic:Human:02");
		final Map<String, String> right = standing(open(this.reforged));
		assertTrue(this.file.delete());
		open(this.expansion);
		assertEquals(right, of(right, open(this.reforged)));
	}

	@Test
	void theMissionsPlayedOfACampaignTheDataLackAreNotTakenForAllOfIt() {
		won("hard", 1000, "classic:Human:01");
		won("hard", 1000, "classic:campaign/classic/roc/human02");
		assertEquals(0, open(this.expansion).highestTier);
		won("normal", 1000, "classic:Human:01");
		for (final ProfileProgress.Campaign campaign : open(this.expansion).campaigns.values()) {
			assertEquals(0, campaign.highestTier);
		}
		assertEquals(4, open(this.reforged).campaigns.get("classic:Human").missions);
	}

	/** Alliance of The Frozen Throne and the Human campaign of Reign of Chaos have one name in the lists of 1.29. */
	@Test
	void theCampaignsOfTheExpansionAreNotThoseOfTheFirstGame() {
		// As the game tells it, and as a launcher with this list logged it.
		won("Maps/FrozenThrone/Campaign/HumanX01.w3x", 0, "hard", 1000, "classic:maps/frozenthrone/campaign/humanx01");
		won("Maps/FrozenThrone/Campaign/NightElfX01.w3x", 1, "hard", 1000, "classic:NightElf:01");
		final ProfileProgress progress = open(this.expansion);
		assertEquals("[classic:HumanEx:01, classic:NightElfEx:01]", progress.missions.keySet().toString());
		assertEquals("[classic:HumanEx, classic:NightElfEx]", progress.campaigns.keySet().toString());
		final AchievementDefs defs = AchievementDefs.classic();
		for (final AchievementDefs.Def def : defs.all()) {
			if (AchievementDefs.TYPE_CHAPTER.equals(def.type) && !defs.isHidden(def.id)) {
				assertEquals(def.subtype.equals("HumanEx") || def.subtype.equals("NightElfEx"),
						progress.isUnlocked(def.id), def.subtype);
			}
		}
		assertEquals("X1", ProfileLogic.missionOf(this.expansion, "classic:HumanEx:01").getMissionName());
	}

	/** The first game's edition has no achievements of the expansion; what they have come to stays. */
	@Test
	void achievementsTheDataDoNotListKeepHowFarTheyHaveCome() {
		won("Maps/FrozenThrone/Campaign/HumanX01.w3x", 0, "easy", 1000, "classic:maps/frozenthrone/campaign/humanx01");
		final AchievementDefs all = AchievementDefs.classic();
		final Map<String, String> first = standing(open(this.expansion, all));
		assertEquals(first, of(first, open(this.reforged, all.withoutExpansion())));
		won("normal", 900, "classic:Tutorial:01");
		final ProfileProgress more = open(this.reforged, all.withoutExpansion());
		assertTrue(more.achievementCounters.size() >= 90, more.achievementCounters.size() + "");
		assertTrue(open(this.expansion, all).achievementCounters.size() >= more.achievementCounters.size());
	}

	/** A copy made without the expansion's achievements is not taken when they are there. */
	@Test
	void achievementsAreCountedAgainWhenTheDataListThem() {
		won("Maps/FrozenThrone/Campaign/HumanX01.w3x", 0, "easy", 1000, "classic:HumanEx:01");
		final AchievementDefs all = AchievementDefs.classic();
		assertTrue(open(this.expansion, all.withoutExpansion()).achievements.isEmpty());
		assertFalse(open(this.expansion, all).achievements.isEmpty());
	}

	/** The log and its copy may both be damaged: the progress then is what still knows of the games. */
	@Test
	void gamesTheLogHasLostLowerNothingAlsoAfterMoreGames() {
		humanCampaigns();
		final ProfileProgress first = open(this.reforged);
		final List<String> whole = new ArrayList<>(this.rows);
		this.rows.subList(1, this.rows.size()).clear();
		for (int i = 0; i < 8; i++) {
			final ProfileProgress later = open(this.reforged);
			assertTrue(later.xp >= first.xp, i + ": " + later.xp + " of " + first.xp);
			assertTrue(later.missions.keySet().containsAll(first.missions.keySet()));
			assertTrue(later.missions.get("classic:Human:04").wonAt(CampaignMastery.HARD));
			for (final Map.Entry<String, ProfileProgress.Campaign> entry : first.campaigns.entrySet()) {
				assertTrue(later.campaigns.get(entry.getKey()).rating >= (entry.getValue().rating - 1e-9), entry.getKey());
			}
			won("easy", 500, "classic:Tutorial:01");
		}
		this.rows.clear();
		this.rows.addAll(whole);
		final ProfileProgress again = open(this.reforged);
		assertEquals(first.campaigns.get("classic:Human").rating, again.campaigns.get("classic:Human").rating, 1e-9);
		assertArrayEquals(first.weightedWins, again.weightedWins);
	}

	/** The notices of a game are its own: what other data gave long ago is not told again after every game. */
	@Test
	void theLastGameTellsOnlyWhatItGave() throws Exception {
		humanCampaigns();
		final ProfileProgress first = open(this.reforged);
		assertFalse(first.achievements.isEmpty());
		won("easy", 500, "classic:Tutorial:01");
		final List<ProfileGame> games = games(this.expansion);
		final ProfileProgress.Inputs inputs = inputs(this.expansion, AchievementDefs.classic());
		final ProfileProgress now = ProfileProgress.load(this.file, games, inputs);
		final ProgressDelta delta = ProfileData.lastGameDelta(games, now, inputs);
		assertTrue(delta.achievements.isEmpty(), delta.achievements.toString());
		assertEquals("classic:Tutorial:01", delta.missionKey);
		assertEquals(games.get(games.size() - 1).xp, delta.xpGain);
	}
}
