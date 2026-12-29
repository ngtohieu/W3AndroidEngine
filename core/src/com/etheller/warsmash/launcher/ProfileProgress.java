package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.ProgramLock;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * What a profile has reached: account experience and level, the mastery of each mission and campaign, and the weighted
 * wins that raise the player's icon. All of it is worked out from the match log by {@link #rebuild}, which gives the
 * same result for the same games every time; the progress file is only a copy of it, kept so that the launcher does
 * not read the whole log to show a number. The highest tiers and the times of the achievements are taken over from the
 * earlier progress, as those are never taken back, and so is what the game data told of the campaigns: other data may
 * be chosen that do not know them.
 */
public final class ProfileProgress {
	public static final String FILE = "progress.json";
	public static final int FORMAT = 1;
	/** Changes with every change of a formula, so that a file made by another one is made again. */
	public static final int FORMULA = 6;
	public static final int RACES = 5;

	/** What the games alone do not tell. */
	public static final class Inputs {
		/** The reference score of a mission by its key; a mission without one takes the score of its first victory. */
		public Map<String, Integer> references = Collections.emptyMap();
		/** The missions of a campaign by {@code edition:campaign}; a campaign without a count has the missions played. */
		public Map<String, Integer> missionCounts = Collections.emptyMap();
		/** Missions won before the profile's log began, each counted as a victory of full result. */
		public List<String[]> earlierWins = Collections.emptyList();
		/** The campaigns that tell which missions of the game's list a chapter of the achievements is; may be null. */
		public CampaignCatalog catalog;
		/** The zone that tells when a day ends for the daily limit, for the games whose own is not known. */
		public ZoneId zone = ZoneOffset.UTC;
		/** The achievements the game data defines; without them none is worked out and only the earlier ones stay. */
		public AchievementDefs achievements;
		/** What an earlier progress knows of the campaigns, for one worked out without it; may be null. */
		ProfileProgress remembered;

		/** What the data tell, as a sum: a progress made with other data is worked out again. */
		private long dataKnown() {
			long sum = 1 + (31L * this.missionCounts.hashCode());
			if (this.catalog != null) {
				for (final CampaignCatalog.Entry entry : this.catalog.getEntries()) {
					for (final CampaignMission mission : entry.getMissions(true)) {
						sum = (31 * sum) + (entry.getProgressSection() + mission.getMapFilename()).hashCode();
					}
				}
			}
			if (this.achievements != null) {
				for (final AchievementDefs.Def def : this.achievements.all()) {
					sum = (31 * sum) + def.id;
				}
			}
			return sum;
		}

		/** Whether there are no game data to learn anything from. */
		private boolean withoutData() {
			return (this.catalog == null) && this.missionCounts.isEmpty();
		}
	}

	/** A campaign's standing. */
	public static final class Campaign {
		public double rating;
		public int tier;
		/** The highest tier the campaign ever had; the tier shown cannot fall below it. */
		public int highestTier;
		public int missions;
	}

	public long xp;
	public AccountXp.Level level = AccountXp.levelOf(0);
	/** The missions of the campaigns that have mastery, by map key. */
	public final Map<String, CampaignMastery.Mission> missions = new TreeMap<>();
	/** The missions of each campaign any game data had, by {@code edition:campaign}. */
	public final Map<String, Integer> missionCounts = new TreeMap<>();
	/** The map keys of the missions the log names in an older way, by {@link ProfileGame#olderKey}. */
	private final Map<String, String> missionNames = new TreeMap<>();
	/** The highest tier all the campaigns together ever had. */
	public int highestTier;
	/** {@link Inputs#dataKnown} of the data the progress was made with; 0 for one an earlier launcher made. */
	private long dataKnown;
	/** What had been reached when the log lost games; null while it has them all. */
	private ProfileProgress lost;
	/** The standing of each campaign, by {@code edition:campaign}. */
	public final Map<String, Campaign> campaigns = new TreeMap<>();
	/** The wins that count for the icon, by race, and in all. */
	public final double[] weightedWins = new double[RACES];
	public double weightedWinsTotal;
	/**
	 * The same wins by the race series the player chose (0 being the games that began with the random race), which is
	 * what the player icons and the race achievements count.
	 */
	public final double[] seriesWins = new double[RACES];
	/** The achievements unlocked, by id, with the time of the game that unlocked each. */
	public final Map<String, Long> achievements = new TreeMap<>();
	/** The place in the games, in the order of their time and from 0, of the game that unlocked each; -1 for one unlocked by the missions won before the log. */
	public final Map<String, Integer> achievementGames = new TreeMap<>();
	/**
	 * How far each shown achievement has come, by id, as {current, target}: the wins of a series or the missions of a
	 * chapter or campaign. One that cannot be reached (no target) is not in it.
	 */
	public final Map<Integer, double[]> achievementCounters = new TreeMap<>();
	/** The ids that were unlocked and not yet shown to the player. */
	public final Set<Integer> unseen = new TreeSet<>();
	/**
	 * The notices the player has not been shown yet, oldest first, as {@link ProgressDelta.Toast#encode} wrote them. They
	 * outlast a game that went straight on to the next mission, and are shown on the next launcher screen.
	 */
	public final List<String> pending = new ArrayList<>();
	/**
	 * The shown achievements this progress unlocked that the progress it was made from had not, by the time and game
	 * that unlocked them; all of them when there was no earlier progress. Not kept in the file.
	 */
	public final List<Integer> newAchievements = new ArrayList<>();
	/** The games the progress was made from. */
	public int rebuiltFrom;
	/** What those games were, so that another history of as many games is told from theirs. */
	private long madeOf;
	/** The zone the games without one of their own were counted with, which stays with the profile; null when not told. */
	private ZoneId zone;
	/** What the file had when it was last read or written here; what differs from it is this program's change. */
	private Known known = new Known(this);

	private static final class Known {
		private final Set<Integer> unseen;
		private final List<String> pending;
		private final int rebuiltFrom;

		private Known(final ProfileProgress progress) {
			this.unseen = new TreeSet<>(progress.unseen);
			this.pending = new ArrayList<>(progress.pending);
			this.rebuiltFrom = progress.rebuiltFrom;
		}
	}
	/** Whether the achievements were worked out: a copy made without the game's list of them is made again once it is there. */
	public boolean achievementsCounted;

	/** The highest tier among the campaigns of one edition. */
	public int editionTier(final String edition) {
		int tier = 0;
		for (final Map.Entry<String, Campaign> entry : this.campaigns.entrySet()) {
			if (edition.equals(ProfileGame.editionOf(entry.getKey()))) {
				tier = Math.max(tier, entry.getValue().tier);
			}
		}
		return tier;
	}

	/**
	 * The icon tier that {@code wins} weighted wins reach: 1 to 5 for the first game, 2 to 6 for the expansion.
	 * Returns 0 when the wins are too few for the first tier.
	 */
	public static int iconTier(final double wins, final boolean expansion) {
		final double[] needed = expansion ? new double[] { 25, 150, 350, 750, 1500 }
				: new double[] { 0, 25, 250, 500, 1500 };
		int tier = 0;
		for (int i = 0; i < needed.length; i++) {
			if (wins >= needed[i]) {
				tier = i + 1;
			}
		}
		return expansion ? (tier == 0 ? 0 : tier + 1) : tier;
	}

	/**
	 * Works the progress out from the games.
	 *
	 * @param previous the earlier progress whose highest tiers and achievements are kept, or null
	 */
	public static ProfileProgress rebuild(final List<ProfileGame> games, final Inputs inputs,
			final ProfileProgress previous) {
		final ProfileProgress progress = new ProfileProgress();
		progress.rebuiltFrom = games.size();
		progress.madeOf = sumOf(games);
		if (previous != null) {
			progress.known = previous.known;
		}
		progress.achievementsCounted = inputs.achievements != null;
		progress.zone = inputs.zone;
		progress.dataKnown = inputs.dataKnown();
		progress.remember(games, inputs, previous != null ? previous : inputs.remembered);
		final List<ProfileGame> ordered = new ArrayList<>(games);
		// A stable sort: games of the same time keep the order they were logged in.
		Collections.sort(ordered, new Comparator<ProfileGame>() {
			@Override
			public int compare(final ProfileGame a, final ProfileGame b) {
				return Long.compare(a.time, b.time);
			}
		});
		for (final String[] earlier : inputs.earlierWins) {
			final CampaignMastery.Mission mission = progress.mission(earlier[0]);
			CampaignMastery.win(mission, CampaignMastery.difficultyOf(earlier[1]), 1.0, 1.0);
		}
		final AchievementEngine engine = inputs.achievements == null ? null
				: new AchievementEngine(inputs.achievements, inputs, progress);
		if (engine != null) {
			engine.missionsWon(0, -1);
		}
		final Map<String, int[]> customWins = new HashMap<>();
		final Map<Long, Integer> gamesPerDay = new HashMap<>();
		final Set<ProfileGame> continued = ProfileGame.continuedElsewhere(ordered);
		long xp = 0;
		for (int index = 0; index < ordered.size(); index++) {
			final ProfileGame game = ordered.get(index);
			if (game.replay) {
				continue;
			}
			if (continued.contains(game)) {
				game.xp = 0;
				continue;
			}
			double weight = 0;
			final long before = xp;
			if (game.legacy) {
				xp += game.victory() ? AccountXp.LEGACY_VICTORY : "defeat".equals(game.result) ? AccountXp.LEGACY_DEFEAT : 0;
				weight = progress.addWeightedWin(game);
			}
			else if (game.campaign()) {
				xp += progress.campaignGame(game, inputs, customWins);
			}
			else {
				final MatchOutcome outcome = progress.matchGame(game, inputs, gamesPerDay);
				xp += outcome.xp;
				weight = outcome.weight;
			}
			game.xp = xp - before;
			if (weight > 0) {
				final int series = AchievementEngine.seriesPlayed(game);
				if (series != AchievementRules.NONE) {
					progress.seriesWins[series] += weight;
				}
			}
			if (engine != null) {
				engine.game(game, weight, game.time, index);
			}
		}
		progress.xp = xp;
		progress.keepLost(previous != null ? previous : inputs.remembered,
				(previous != null) && (games.size() < previous.rebuiltFrom));
		progress.level = AccountXp.levelOf(progress.xp);
		progress.rateCampaigns(inputs, previous);
		progress.settleAchievements(inputs, engine, previous);
		return progress;
	}

	/** Takes over what the data tell of the campaigns and what the earlier progress knows of those they do not have. */
	private void remember(final List<ProfileGame> games, final Inputs inputs, final ProfileProgress earlier) {
		this.missionCounts.putAll(inputs.missionCounts);
		for (final ProfileGame game : games) {
			if (!game.olderKey.isEmpty() && CampaignKeys.isCanonical(game.mapKey)) {
				this.missionNames.put(game.olderKey, game.mapKey);
			}
		}
		if (earlier != null) {
			this.missionNames.putAll(earlier.missionNames);
			for (final Map.Entry<String, Integer> count : earlier.missionCounts.entrySet()) {
				this.missionCounts.merge(count.getKey(), count.getValue(), Math::max);
			}
			this.highestTier = earlier.highestTier;
		}
	}

	/** Gives the missions the log names in an older way the keys they had when the data knew them. */
	private void nameMissions(final List<ProfileGame> games) {
		boolean named = false;
		for (final ProfileGame game : games) {
			final String key = game.olderKey.isEmpty() ? null : this.missionNames.get(game.olderKey);
			if ((key != null) && !key.equals(game.mapKey)) {
				game.mapKey = key;
				named = true;
			}
		}
		if (named) {
			ProfileGame.markContinued(games);
		}
	}

	/**
	 * Games that are in the log no more (it and its copy were damaged) lower nothing: what had been reached with them
	 * stays until the games there are reach more.
	 */
	private void keepLost(final ProfileProgress earlier, final boolean fewerGames) {
		this.lost = earlier == null ? null : fewerGames ? earlier : earlier.lost;
		if (this.lost == null) {
			return;
		}
		this.xp = Math.max(this.xp, this.lost.xp);
		this.weightedWinsTotal = Math.max(this.weightedWinsTotal, this.lost.weightedWinsTotal);
		for (int i = 0; i < RACES; i++) {
			this.weightedWins[i] = Math.max(this.weightedWins[i], this.lost.weightedWins[i]);
			this.seriesWins[i] = Math.max(this.seriesWins[i], this.lost.seriesWins[i]);
		}
		for (final Map.Entry<String, CampaignMastery.Mission> entry : this.lost.missions.entrySet()) {
			final CampaignMastery.Mission mission = this.missions.get(entry.getKey());
			if ((mission == null) || (mission.victories() < entry.getValue().victories())) {
				this.missions.put(entry.getKey(), entry.getValue());
			}
		}
	}

	/** A sum of all that counts in the games, the same in whatever order they are. */
	private static long sumOf(final List<ProfileGame> games) {
		long all = 0;
		for (final ProfileGame game : games) {
			long sum = game.time;
			sum = (31 * sum) + game.source.hashCode();
			sum = (31 * sum) + game.kind.hashCode();
			sum = (31 * sum) + game.result.hashCode();
			sum = (31 * sum) + game.mapKey.hashCode();
			sum = (31 * sum) + game.difficulty.hashCode();
			sum = (31 * sum) + game.opponents.hashCode();
			sum = (31 * sum) + game.race;
			sum = (31 * sum) + game.chosenRace;
			sum = (31 * sum) + game.seconds;
			sum = (31 * sum) + game.totalScore;
			sum = (31 * sum) + game.actions;
			sum = (31 * sum) + game.zone;
			sum = (31 * sum) + game.game.hashCode();
			sum = (31 * sum) + ((game.cheat ? 1 : 0) | (game.saveLoaded ? 2 : 0) | (game.replay ? 4 : 0)
					| (game.observer ? 8 : 0) | (game.legacy ? 16 : 0) | (game.customCampaign ? 32 : 0));
			sum *= 0x9E3779B97F4A7C15L;
			all += sum ^ (sum >>> 32);
		}
		return all;
	}

	/**
	 * Takes the achievements the engine unlocked and those of the earlier progress together: an achievement once
	 * unlocked stays, with the time and game it was unlocked at.
	 */
	private void settleAchievements(final Inputs inputs, final AchievementEngine engine, final ProfileProgress previous) {
		if (engine != null) {
			for (final Map.Entry<Integer, long[]> entry : engine.unlocked().entrySet()) {
				this.achievements.put(String.valueOf(entry.getKey()), entry.getValue()[0]);
				this.achievementGames.put(String.valueOf(entry.getKey()), (int) entry.getValue()[1]);
			}
		}
		if (previous != null) {
			this.achievements.putAll(previous.achievements);
			this.achievementGames.putAll(previous.achievementGames);
			this.unseen.addAll(previous.unseen);
			this.pending.addAll(previous.pending);
			this.achievementCounters.putAll(previous.achievementCounters);
		}
		if (engine != null) {
			final AchievementDefs defs = inputs.achievements;
			final List<Integer> fresh = new ArrayList<>();
			for (final AchievementDefs.Def def : defs.all()) {
				if (defs.isHidden(def.id)) {
					continue;
				}
				final boolean unlocked = isUnlocked(def.id);
				if (unlocked && ((previous == null) || !previous.isUnlocked(def.id))) {
					fresh.add(def.id);
				}
				double[] counter = engine.counter(def);
				final double[] earlier = this.achievementCounters.get(def.id);
				if ((earlier != null) && ((counter[1] <= 0) || (Math.min(counter[0], counter[1]) < earlier[0]))) {
					// The data do not have all the campaigns it counts.
					counter = earlier;
				}
				if (counter[1] > 0) {
					this.achievementCounters.put(def.id, unlocked ? new double[] { counter[1], counter[1] }
							: new double[] { Math.min(counter[0], counter[1]), counter[1] });
				}
			}
			Collections.sort(fresh, new Comparator<Integer>() {
				@Override
				public int compare(final Integer a, final Integer b) {
					final int byTime = Long.compare(achievementTime(a), achievementTime(b));
					if (byTime != 0) {
						return byTime;
					}
					final int byGame = Integer.compare(achievementGame(a), achievementGame(b));
					return byGame != 0 ? byGame : Integer.compare(a, b);
				}
			});
			this.newAchievements.addAll(fresh);
			this.unseen.addAll(fresh);
		}
	}

	private CampaignMastery.Mission mission(final String key) {
		CampaignMastery.Mission mission = this.missions.get(key);
		if (mission == null) {
			mission = new CampaignMastery.Mission();
			this.missions.put(key, mission);
		}
		return mission;
	}

	private long campaignGame(final ProfileGame game, final Inputs inputs, final Map<String, int[]> customWins) {
		if (!game.victory()) {
			return 0;
		}
		final int difficulty = CampaignMastery.difficultyOf(game.difficulty);
		if (game.cheat) {
			// The mission is completed, but a cheat gives no experience, points or result.
			if (!game.customCampaign) {
				CampaignMastery.complete(mission(game.mapKey), difficulty);
			}
			return 0;
		}
		if (game.customCampaign) {
			int[] wins = customWins.get(game.mapKey);
			if (wins == null) {
				wins = new int[3];
				customWins.put(game.mapKey, wins);
			}
			return AccountXp.campaignXp(CampaignMastery.factor(difficulty), 1.0, wins[difficulty]++);
		}
		final CampaignMastery.Mission mission = mission(game.mapKey);
		final Integer table = inputs.references.get(game.mapKey);
		final double reference = table != null ? table : mission.firstScore;
		final double q = CampaignMastery.performance(game.totalScore, reference);
		final int winsBefore = mission.wins[difficulty];
		CampaignMastery.win(mission, difficulty, q, game.saveLoaded ? CampaignMastery.SAVE_FACTOR : 1.0);
		if ((mission.firstScore < 0) && (game.totalScore >= 0)) {
			mission.firstScore = game.totalScore;
		}
		return AccountXp.campaignXp(CampaignMastery.factor(difficulty), q, winsBefore);
	}

	/** What a match gave: its experience and what it counts for the wins of a race series. */
	private static final class MatchOutcome {
		final long xp;
		final double weight;

		MatchOutcome(final long xp, final double weight) {
			this.xp = xp;
			this.weight = weight;
		}
	}

	private MatchOutcome matchGame(final ProfileGame game, final Inputs inputs, final Map<Long, Integer> gamesPerDay) {
		final double weight = addWeightedWin(game);
		return new MatchOutcome(matchXp(game, inputs, gamesPerDay), weight);
	}

	private long matchXp(final ProfileGame game, final Inputs inputs, final Map<Long, Integer> gamesPerDay) {
		if (game.cheat || game.observer || (game.seconds == ProfileGame.NONE)) {
			return 0;
		}
		final double minutes = game.seconds / 60.0;
		// A loaded game counts its actions from the load on, but its time from the start.
		if (!game.saveLoaded && (game.actions != ProfileGame.NONE) && (minutes > 0)
				&& ((game.actions / minutes) < AccountXp.MIN_ACTIONS_PER_MINUTE)) {
			return 0;
		}
		// The day a game belongs to is that of the player's clock then, wherever the player is now.
		final long day = game.time <= 0 ? 0
				: Instant.ofEpochMilli(game.time)
						.atZone(game.zone == MatchLog.NO_ZONE ? inputs.zone : ZoneOffset.ofTotalSeconds(game.zone * 60))
						.toLocalDate().toEpochDay();
		final Integer before = gamesPerDay.get(day);
		final int today = before == null ? 0 : before;
		final long xp = AccountXp.matchXp(game.result, minutes, game.opponents,
				ProfileGame.KIND_CUSTOM.equals(game.kind), today);
		if (AccountXp.resultBase(game.result) > 0 && (minutes >= AccountXp.MIN_MINUTES)) {
			gamesPerDay.put(day, today + 1);
		}
		return xp;
	}

	/** Counts a win for the icon and returns its weight; a game that is no such win returns 0. */
	private double addWeightedWin(final ProfileGame game) {
		if (!game.victory() || game.campaign() || game.cheat || game.observer
				|| ProfileGame.KIND_CUSTOM.equals(game.kind)) {
			return 0;
		}
		final double weight = AccountXp.mean(game.opponents, true);
		this.weightedWinsTotal += weight;
		if ((game.race >= 0) && (game.race < RACES)) {
			this.weightedWins[game.race] += weight;
		}
		return weight;
	}

	private long achievementTime(final int id) {
		final Long time = this.achievements.get(String.valueOf(id));
		return time == null ? 0 : time;
	}

	private int achievementGame(final int id) {
		final Integer game = this.achievementGames.get(String.valueOf(id));
		return game == null ? -1 : game;
	}

	public boolean isUnlocked(final int id) {
		return this.achievements.containsKey(String.valueOf(id));
	}

	/** When an achievement was unlocked, in the time of the game that did it; -1 for one not unlocked. */
	public long unlockTime(final int id) {
		final Long time = this.achievements.get(String.valueOf(id));
		return time == null ? -1 : time;
	}

	/** The place of the game that unlocked an achievement, from 0 in the order of the games' time; -1 for none or the missions won before the log. */
	public int unlockGame(final int id) {
		return achievementGame(id);
	}

	/** How far an achievement has come: {@code {current, target}}; {0, 0} for one that has not begun or is not known. */
	public double[] achievementCounter(final int id) {
		final double[] counter = this.achievementCounters.get(id);
		return counter == null ? new double[] { 0, 0 } : counter.clone();
	}

	/** Writes the progress to its file. */
	public void write(final File file) {
		writerTo(file).run();
	}

	/**
	 * The progress as it is now, ready to be written to a file by whoever runs the returned task: the file work can be
	 * done on another thread while this progress goes on changing.
	 */
	public Runnable writerTo(final File file) {
		final String own = toJson();
		return () -> {
			try (ProgramLock lock = KeptFile.lock(file)) {
				final ProfileProgress written = fromJson(own, true);
				final Known now = written.known;
				final byte[] current = KeptFile.readText(file, ProfileProgress::known);
				final String text = current == null ? null : new String(current, StandardCharsets.UTF_8);
				final ProfileProgress others = text == null ? null : fromJson(text, true);
				synchronized (this) {
					final ProfileProgress result = others == null ? written
							: written.over(others, this.known, fromJson(text, false) != null);
					KeptFile.writeText(file, result.toJson().getBytes(StandardCharsets.UTF_8),
							ProfileProgress::replaceable);
					this.known = now;
				}
			}
			catch (final IOException e) {
				LauncherLog.w("Unable to write " + file, e);
			}
		};
	}

	/** A later version's file is read, but it holds more than is written again: it is kept beside. */
	private static boolean replaceable(final byte[] bytes) {
		return known(bytes)
				&& (whole(new JsonReader().parse(new String(bytes, StandardCharsets.UTF_8)).get("format"), 0) <= FORMAT);
	}

	/**
	 * This progress as it goes over what the file has by now: what is never taken back stays, the notices are those of
	 * the file with the changes made here since {@code before}, and the numbers are those worked out from more games
	 * when another program has worked them out meanwhile.
	 *
	 * @param sameFormula whether the file's numbers were made as these were
	 */
	private ProfileProgress over(final ProfileProgress file, final Known before, final boolean sameFormula) {
		final boolean filesNumbers = sameFormula && (file.rebuiltFrom != before.rebuiltFrom)
				&& (file.rebuiltFrom > this.rebuiltFrom) && (file.achievementsCounted || !this.achievementsCounted);
		final ProfileProgress result = filesNumbers ? file : this;
		final ProfileProgress other = filesNumbers ? this : file;
		for (final Map.Entry<String, Campaign> entry : other.campaigns.entrySet()) {
			final Campaign campaign = result.campaigns.putIfAbsent(entry.getKey(), entry.getValue());
			if (campaign != null) {
				campaign.highestTier = Math.max(campaign.highestTier, entry.getValue().highestTier);
			}
		}
		for (final Map.Entry<String, Integer> count : other.missionCounts.entrySet()) {
			result.missionCounts.merge(count.getKey(), count.getValue(), Math::max);
		}
		for (final Map.Entry<String, String> name : other.missionNames.entrySet()) {
			result.missionNames.putIfAbsent(name.getKey(), name.getValue());
		}
		for (final Map.Entry<Integer, double[]> counter : other.achievementCounters.entrySet()) {
			result.achievementCounters.putIfAbsent(counter.getKey(), counter.getValue());
		}
		result.highestTier = Math.max(result.highestTier, other.highestTier);
		if ((other.lost != null) && ((result.lost == null) || (result.lost.xp < other.lost.xp))) {
			result.lost = other.lost;
		}
		for (final Map.Entry<String, Long> entry : other.achievements.entrySet()) {
			if (!result.achievements.containsKey(entry.getKey())) {
				result.achievements.put(entry.getKey(), entry.getValue());
				final Integer game = other.achievementGames.get(entry.getKey());
				if (game != null) {
					result.achievementGames.put(entry.getKey(), game);
				}
			}
		}
		final Set<Integer> unseen = new TreeSet<>(file.unseen);
		for (final Integer id : before.unseen) {
			if (!this.unseen.contains(id)) {
				unseen.remove(id);
			}
		}
		for (final Integer id : this.unseen) {
			if (!before.unseen.contains(id)) {
				unseen.add(id);
			}
		}
		final List<String> pending = new ArrayList<>(file.pending);
		final List<String> added = new ArrayList<>(this.pending);
		for (final String notice : before.pending) {
			if (!added.remove(notice)) {
				pending.remove(notice);
			}
		}
		pending.addAll(added);
		result.unseen.clear();
		result.unseen.addAll(unseen);
		result.pending.clear();
		result.pending.addAll(pending);
		return result;
	}

	private static boolean known(final byte[] bytes) {
		return fromJson(new String(bytes, StandardCharsets.UTF_8), true) != null;
	}

	/** Marks the achievements as shown to the player; the file is written by {@link #write}. */
	public void markSeen(final java.util.Collection<Integer> ids) {
		this.unseen.removeAll(ids);
	}

	private void rateCampaigns(final Inputs inputs, final ProfileProgress previous) {
		final Map<String, Map<String, CampaignMastery.Mission>> byCampaign = new TreeMap<>();
		boolean unnamed = false;
		for (final Map.Entry<String, CampaignMastery.Mission> entry : this.missions.entrySet()) {
			if (!CampaignKeys.isCanonical(entry.getKey())) {
				// Its campaign is told when the data have it.
				unnamed = true;
				continue;
			}
			final String key = ProfileGame.campaignOf(entry.getKey());
			Map<String, CampaignMastery.Mission> group = byCampaign.get(key);
			if (group == null) {
				group = new TreeMap<>();
				byCampaign.put(key, group);
			}
			group.put(entry.getKey(), entry.getValue());
		}
		for (final Map.Entry<String, Map<String, CampaignMastery.Mission>> entry : byCampaign.entrySet()) {
			final Campaign earlier = previous == null ? null : previous.campaigns.get(entry.getKey());
			if ((earlier != null) && (previous.dataKnown == 0)) {
				this.missionCounts.merge(entry.getKey(), earlier.missions, Math::max);
			}
			final Integer counted = this.missionCounts.get(entry.getKey());
			final int count = counted != null ? Math.max(counted, entry.getValue().size()) : entry.getValue().size();
			final Campaign campaign = new Campaign();
			campaign.missions = count;
			campaign.rating = CampaignMastery.rating(entry.getValue().values(), count);
			campaign.tier = CampaignMastery.tier(entry.getValue(), count);
			if (unnamed && (earlier != null)) {
				// Some of its missions may be among those without a name.
				campaign.rating = Math.max(campaign.rating, earlier.rating);
				campaign.tier = Math.max(campaign.tier, earlier.tier);
			}
			// Without a count the missions played are all that is known of the campaign, not all there is to win.
			campaign.highestTier = Math.max(counted == null ? 0 : campaign.tier, earlier == null ? 0 : earlier.highestTier);
			this.campaigns.put(entry.getKey(), campaign);
		}
		if (previous != null) {
			// A campaign whose games are not known by these data, or are in the log no more, stays as it was.
			for (final Map.Entry<String, Campaign> entry : previous.campaigns.entrySet()) {
				this.campaigns.putIfAbsent(entry.getKey(), entry.getValue());
			}
		}
		if (!unnamed && this.missionCounts.keySet().containsAll(byCampaign.keySet())) {
			this.highestTier = Math.max(this.highestTier, CampaignMastery.tier(this.missions, missionTotal()));
		}
	}

	/** The missions of all campaigns known, of which one without a count has the missions played. */
	public int missionTotal() {
		int total = 0;
		for (final int count : this.missionCounts.values()) {
			total += count;
		}
		for (final String mission : this.missions.keySet()) {
			if (!this.missionCounts.containsKey(ProfileGame.campaignOf(mission))) {
				total++;
			}
		}
		return total;
	}

	// ---- the copy on disk ----

	public String toJson() {
		final JsonValue json = new JsonValue(JsonValue.ValueType.object);
		json.addChild("format", new JsonValue(FORMAT));
		json.addChild("formula", new JsonValue(FORMULA));
		json.addChild("xp", new JsonValue(this.xp));
		json.addChild("level", new JsonValue(this.level.level));
		json.addChild("mastery", missionsJson());
		final JsonValue campaigns = new JsonValue(JsonValue.ValueType.object);
		for (final Map.Entry<String, Campaign> entry : this.campaigns.entrySet()) {
			final JsonValue value = new JsonValue(JsonValue.ValueType.object);
			value.addChild("rating", new JsonValue(entry.getValue().rating));
			value.addChild("tier", new JsonValue(entry.getValue().tier));
			value.addChild("highestTier", new JsonValue(entry.getValue().highestTier));
			value.addChild("missions", new JsonValue(entry.getValue().missions));
			campaigns.addChild(entry.getKey(), value);
		}
		json.addChild("campaigns", campaigns);
		addWins(json);
		final JsonValue achievements = new JsonValue(JsonValue.ValueType.object);
		for (final Map.Entry<String, Long> entry : this.achievements.entrySet()) {
			achievements.addChild(entry.getKey(), new JsonValue(entry.getValue()));
		}
		json.addChild("achievements", achievements);
		final JsonValue games = new JsonValue(JsonValue.ValueType.object);
		for (final Map.Entry<String, Integer> entry : this.achievementGames.entrySet()) {
			games.addChild(entry.getKey(), new JsonValue(entry.getValue()));
		}
		json.addChild("achievementGames", games);
		final JsonValue counters = new JsonValue(JsonValue.ValueType.object);
		for (final Map.Entry<Integer, double[]> entry : this.achievementCounters.entrySet()) {
			final JsonValue pair = new JsonValue(JsonValue.ValueType.array);
			pair.addChild(new JsonValue(entry.getValue()[0]));
			pair.addChild(new JsonValue(entry.getValue()[1]));
			counters.addChild(String.valueOf(entry.getKey()), pair);
		}
		json.addChild("achievementProgress", counters);
		final JsonValue unseen = new JsonValue(JsonValue.ValueType.array);
		for (final Integer id : this.unseen) {
			unseen.addChild(new JsonValue(id));
		}
		json.addChild("unseen", unseen);
		final JsonValue pending = new JsonValue(JsonValue.ValueType.array);
		for (final String notice : this.pending) {
			pending.addChild(new JsonValue(notice));
		}
		json.addChild("pending", pending);
		if (this.zone != null) {
			json.addChild("zone", new JsonValue(this.zone.getId()));
		}
		json.addChild("rebuiltFrom", new JsonValue(this.rebuiltFrom));
		json.addChild("madeOf", new JsonValue(this.madeOf));
		json.addChild("achievementsCounted", new JsonValue(this.achievementsCounted));
		json.addChild("highestTier", new JsonValue(this.highestTier));
		final JsonValue counts = new JsonValue(JsonValue.ValueType.object);
		for (final Map.Entry<String, Integer> entry : this.missionCounts.entrySet()) {
			counts.addChild(entry.getKey(), new JsonValue(entry.getValue()));
		}
		json.addChild("missionCounts", counts);
		final JsonValue names = new JsonValue(JsonValue.ValueType.object);
		for (final Map.Entry<String, String> entry : this.missionNames.entrySet()) {
			names.addChild(entry.getKey(), new JsonValue(entry.getValue()));
		}
		json.addChild("missionNames", names);
		json.addChild("dataKnown", new JsonValue(this.dataKnown));
		if (this.lost != null) {
			final JsonValue reached = new JsonValue(JsonValue.ValueType.object);
			reached.addChild("xp", new JsonValue(this.lost.xp));
			reached.addChild("mastery", this.lost.missionsJson());
			this.lost.addWins(reached);
			json.addChild("lost", reached);
		}
		return json.toJson(JsonWriter.OutputType.json);
	}

	private JsonValue missionsJson() {
		final JsonValue missions = new JsonValue(JsonValue.ValueType.object);
		for (final Map.Entry<String, CampaignMastery.Mission> entry : this.missions.entrySet()) {
			final CampaignMastery.Mission mission = entry.getValue();
			final JsonValue value = new JsonValue(JsonValue.ValueType.object);
			value.addChild("points", new JsonValue(mission.points));
			value.addChild("firstScore", new JsonValue(mission.firstScore));
			for (int d = CampaignMastery.EASY; d <= CampaignMastery.HARD; d++) {
				if ((mission.wins[d] > 0) || (mission.cheated[d] > 0)) {
					final JsonValue at = new JsonValue(JsonValue.ValueType.object);
					at.addChild("best", new JsonValue(mission.best[d]));
					at.addChild("wins", new JsonValue(mission.wins[d]));
					at.addChild("stale", new JsonValue(mission.stale[d]));
					at.addChild("cheated", new JsonValue(mission.cheated[d]));
					value.addChild(CampaignMastery.nameOf(d), at);
				}
			}
			missions.addChild(entry.getKey(), value);
		}
		return missions;
	}

	private void addWins(final JsonValue json) {
		final JsonValue weighted = new JsonValue(JsonValue.ValueType.array);
		for (final double wins : this.weightedWins) {
			weighted.addChild(new JsonValue(wins));
		}
		json.addChild("weightedWins", weighted);
		json.addChild("weightedWinsTotal", new JsonValue(this.weightedWinsTotal));
		final JsonValue series = new JsonValue(JsonValue.ValueType.array);
		for (final double wins : this.seriesWins) {
			series.addChild(new JsonValue(wins));
		}
		json.addChild("seriesWins", series);
	}

	/** The level in a profile's progress file, made by whichever formula; 0 when there is none. */
	public static int savedLevel(final File file) {
		if (!file.isFile()) {
			return 0;
		}
		try {
			final ProfileProgress progress = fromJson(
					new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8), true);
			return progress == null ? 0 : progress.level.level;
		}
		catch (final IOException | RuntimeException e) {
			return 0;
		}
	}

	/**
	 * The progress a file holds, or null when the text is damaged or made by another format or formula. With {@code
	 * anyFormula} a file of a newer format gives what cannot be worked out again: the achievements, the highest tiers and
	 * the notices not shown yet.
	 */
	public static ProfileProgress fromJson(final String text, final boolean anyFormula) {
		try {
			final JsonValue json = new JsonReader().parse(text);
			final int format = json == null ? 0 : whole(json.get("format"), 0);
			if ((format < FORMAT)
					|| (!anyFormula && ((format != FORMAT) || (whole(json.get("formula"), 0) != FORMULA)))) {
				return null;
			}
			final ProfileProgress progress = new ProfileProgress();
			progress.readKept(json);
			if (format > FORMAT) {
				progress.known = new Known(progress);
				return progress;
			}
			progress.readReached(json);
			progress.level = AccountXp.levelOf(progress.xp);
			progress.rebuiltFrom = whole(json.get("rebuiltFrom"), -1);
			progress.madeOf = wholeLong(json.get("madeOf"), 0);
			progress.achievementsCounted = json.getBoolean("achievementsCounted", false);
			for (JsonValue entry = childOf(json, "achievementProgress"); entry != null; entry = entry.next) {
				if (entry.size >= 2) {
					progress.achievementCounters.put(Integer.parseInt(entry.name),
							new double[] { entry.get(0).asDouble(), entry.get(1).asDouble() });
				}
			}
			if (json.has("zone")) {
				progress.zone = zoneOf(json.getString("zone"));
			}
			progress.dataKnown = wholeLong(json.get("dataKnown"), 0);
			progress.known = new Known(progress);
			return progress;
		}
		catch (final RuntimeException e) {
			return null;
		}
	}

	/** Null for a zone this device does not know: an older one may lack a zone's newer name. */
	private static ZoneId zoneOf(final String id) {
		try {
			return ZoneId.of(id);
		}
		catch (final DateTimeException e) {
			LauncherLog.w("Unknown time zone " + id);
			return null;
		}
	}

	private static JsonValue childOf(final JsonValue json, final String name) {
		final JsonValue value = json.get(name);
		return value == null ? null : value.child;
	}

	/** What the games gave: the experience, the missions and the wins. */
	private void readReached(final JsonValue json) {
		this.xp = wholeLong(json.get("xp"), 0);
		for (JsonValue entry = childOf(json, "mastery"); entry != null; entry = entry.next) {
			final CampaignMastery.Mission mission = new CampaignMastery.Mission();
			mission.points = entry.getDouble("points", 0);
			mission.firstScore = whole(entry.get("firstScore"), -1);
			for (int d = CampaignMastery.EASY; d <= CampaignMastery.HARD; d++) {
				final JsonValue at = entry.get(CampaignMastery.nameOf(d));
				if (at != null) {
					mission.best[d] = at.getDouble("best", 0);
					mission.wins[d] = whole(at.get("wins"), 0);
					mission.stale[d] = whole(at.get("stale"), 0);
					mission.cheated[d] = whole(at.get("cheated"), 0);
				}
			}
			this.missions.put(entry.name, mission);
		}
		final JsonValue weighted = json.get("weightedWins");
		for (int i = 0; (weighted != null) && (i < RACES) && (i < weighted.size); i++) {
			this.weightedWins[i] = weighted.get(i).asDouble();
		}
		this.weightedWinsTotal = json.getDouble("weightedWinsTotal", 0);
		final JsonValue series = json.get("seriesWins");
		for (int i = 0; (series != null) && (i < RACES) && (i < series.size); i++) {
			this.seriesWins[i] = series.get(i).asDouble();
		}
	}

	/** The parts of a file that the games do not bring back, which stay whatever launcher wrote them. */
	private void readKept(final JsonValue json) {
		for (JsonValue entry = childOf(json, "campaigns"); entry != null; entry = entry.next) {
			final Campaign campaign = new Campaign();
			campaign.rating = entry.getDouble("rating", 0);
			campaign.tier = whole(entry.get("tier"), 0);
			campaign.highestTier = whole(entry.get("highestTier"), 0);
			campaign.missions = whole(entry.get("missions"), 0);
			this.campaigns.put(entry.name, campaign);
		}
		for (JsonValue entry = childOf(json, "achievements"); entry != null; entry = entry.next) {
			this.achievements.put(entry.name, wholeLong(entry, 0));
		}
		for (JsonValue entry = childOf(json, "achievementGames"); entry != null; entry = entry.next) {
			this.achievementGames.put(entry.name, whole(entry, -1));
		}
		for (JsonValue entry = childOf(json, "unseen"); entry != null; entry = entry.next) {
			this.unseen.add(whole(entry, 0));
		}
		for (JsonValue entry = childOf(json, "pending"); entry != null; entry = entry.next) {
			this.pending.add(entry.asString());
		}
		this.highestTier = whole(json.get("highestTier"), 0);
		for (JsonValue entry = childOf(json, "missionCounts"); entry != null; entry = entry.next) {
			this.missionCounts.put(entry.name, whole(entry, 0));
		}
		for (JsonValue entry = childOf(json, "missionNames"); entry != null; entry = entry.next) {
			this.missionNames.put(entry.name, entry.asString());
		}
		if (json.get("lost") != null) {
			this.lost = new ProfileProgress();
			this.lost.readReached(json.get("lost"));
		}
	}

	private static int whole(final JsonValue value, final int fallback) {
		return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, wholeLong(value, fallback)));
	}

	/** A whole number of the file; the reader gives one beyond a long as text. */
	private static long wholeLong(final JsonValue value, final long fallback) {
		if ((value == null) || !(value.isNumber() || (value.isString() && MatchLog.isWhole(value.asString())))) {
			return fallback;
		}
		return value.isString() ? MatchLog.clampedLong(value.asString()) : value.asLong();
	}

	/**
	 * The progress of a profile: the file's copy when it was made by this formula from the games there are
	 * now, otherwise the progress worked out again, which is then written to the file. The inputs get the zone the
	 * file was made with.
	 */
	public static ProfileProgress load(final File file, final List<ProfileGame> games, final Inputs inputs) {
		return load(file, games, inputs, Runnable::run);
	}

	/** @param writing runs the writing of the file, or does not when there is no place for it any more */
	static ProfileProgress load(final File file, final List<ProfileGame> games, final Inputs inputs,
			final Consumer<Runnable> writing) {
		ProfileProgress earlier = null;
		if (file.isFile()) {
			try {
				final String text = new String(KeptFile.readText(file, ProfileProgress::known), StandardCharsets.UTF_8);
				earlier = fromJson(text, true);
				if ((earlier != null) && (earlier.zone != null)) {
					inputs.zone = earlier.zone;
				}
				if (earlier != null) {
					earlier.nameMissions(games);
				}
				if ((earlier != null) && (earlier.rebuiltFrom == games.size())
						&& (earlier.madeOf == sumOf(games))
						&& ((earlier.dataKnown == inputs.dataKnown()) || inputs.withoutData())
						&& (earlier.achievementsCounted || (inputs.achievements == null))
						&& (fromJson(text, false) != null)) {
					inputs.remembered = earlier;
					return earlier;
				}
			}
			catch (final RuntimeException e) {
				LauncherLog.w("Unable to read the progress file", e);
			}
		}
		final ProfileProgress progress = rebuild(games, inputs, earlier);
		inputs.remembered = progress;
		writing.accept(progress.writerTo(file));
		return progress;
	}
}
