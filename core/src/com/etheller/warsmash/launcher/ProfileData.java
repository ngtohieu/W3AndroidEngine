package com.etheller.warsmash.launcher;

import java.io.File;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/** What the profile pages show of one profile: its match log, its progress and the sums worked out from them. */
public final class ProfileData {
	public static final int RACES = ProfileProgress.RACES;

	/** What one mission of a campaign shows: its result at each difficulty and the points it gave. */
	public static final class MissionRow {
		public final CampaignMastery.Mission state;
		/** Whether the last victory raised a result that much (or won a difficulty for the first time). */
		public final boolean raised;
		/** The points that victory gave. */
		public final int gain;

		MissionRow(final CampaignMastery.Mission state, final boolean raised, final int gain) {
			this.state = state;
			this.raised = raised;
			this.gain = gain;
		}
	}

	public final String name;
	public final long created;
	public final List<ProfileGame> games;
	public final ProfileProgress progress;
	/** What the progress was worked out with. */
	private ProfileProgress.Inputs inputs;
	/** The achievements the game data lists, or null when it has none. */
	public AchievementDefs achievements;
	/** The key of the player icon the profile chose, empty before it chose one. */
	public String icon = "";
	/** Games and wins by race, Random first. */
	public final int[][] races = new int[RACES][2];
	/** The ties among the games by race, which are no part of the share of wins. */
	public final int[] raceTies = new int[RACES];
	public int wins;
	public int losses;
	public long seconds;
	/** The standing over every campaign of the game data. */
	public double rating;
	public int tier;
	/** The number of missions of every campaign together, which the overall rating is taken over. */
	public int missionTotal;
	/** The victories of the campaigns of the game's list, by the mission's key. */
	private final Map<String, List<ProfileGame>> gamesByMission = new HashMap<>();
	/** What the pages ask for in every frame; the games do not change once they are read. */
	private final Map<Integer, List<ProfileGame>> listed = new HashMap<>();
	private final Map<String, int[]> counted = new HashMap<>();

	ProfileData(final String name, final long created, final List<ProfileGame> games,
			final ProfileProgress progress) {
		this.name = name;
		this.created = created;
		this.games = games;
		this.progress = progress;
	}

	/**
	 * The totals of the games: wins, losses, hours, the races, and the victories of each mission. The same games count
	 * as in the match list's statistics, those of custom campaigns among them.
	 */
	void count() {
		for (final ProfileGame game : this.games) {
			if (game.replay || game.observer || !game.countsInStatistics()) {
				continue;
			}
			final boolean won = game.victory();
			final boolean tie = "tie".equals(game.result);
			if (won) {
				this.wins++;
			}
			else if ("defeat".equals(game.result) || "quit".equals(game.result)) {
				this.losses++;
			}
			else if (!tie) {
				continue;
			}
			if (game.seconds > 0) {
				this.seconds += game.seconds;
			}
			if ((game.race >= 0) && (game.race < RACES)) {
				this.races[game.race][0]++;
				if (won) {
					this.races[game.race][1]++;
				}
				else if (tie) {
					this.raceTies[game.race]++;
				}
			}
		}
		for (final ProfileGame game : this.games) {
			if (!game.continued && game.campaign() && !game.customCampaign && !game.replay && game.victory()) {
				List<ProfileGame> list = this.gamesByMission.get(game.mapKey);
				if (list == null) {
					list = new ArrayList<>();
					this.gamesByMission.put(game.mapKey, list);
				}
				list.add(game);
			}
		}
	}

	/** The key a campaign has in the progress, {@code edition:section}, for the edition its missions were played in. */
	public static String campaignKey(final boolean reforged, final CampaignCatalog.Entry entry) {
		return AchievementRules.editionName(reforged) + ":" + entry.getProgressSection();
	}

	/** The missions of a campaign that are played (the in-engine cinematics are not). */
	public static List<CampaignMission> playable(final CampaignCatalog.Entry entry, final boolean reforged) {
		final List<CampaignMission> missions = new ArrayList<>();
		for (final CampaignMission mission : entry.getMissions(reforged)) {
			if (!mission.isModel()) {
				missions.add(mission);
			}
		}
		return missions;
	}

	private static ProfileProgress.Inputs inputs(final GameCatalog.Campaigns campaigns, final AchievementDefs achievements) {
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		inputs.missionCounts = AchievementRules.missionCounts(campaigns == null ? null : campaigns.catalog);
		inputs.catalog = campaigns == null ? null : campaigns.catalog;
		inputs.zone = ZoneId.systemDefault();
		inputs.achievements = achievements;
		return inputs;
	}

	/**
	 * Reads the log and the progress of a profile; the file work is done here, so not on the interface thread.
	 *
	 * @param achievements the achievements the game data list, or null when it has none
	 */
	public static ProfileData load(final Profiles profiles, final String name, final GameCatalog.Campaigns campaigns,
			final AchievementDefs achievements) {
		final List<ProfileGame> games = profiles.games(name, campaigns == null ? null : campaigns.catalog);
		final ProfileProgress.Inputs inputs = inputs(campaigns, achievements);
		final ProfileProgress progress = ProfileProgress.load(new File(profiles.folder(name), ProfileProgress.FILE), games, inputs,
				write -> profiles.whileListed(name, write));
		if (games.stream().allMatch(game -> game.xp == ProfileGame.NONE)) {
			// A progress read from its file has not worked the games out, so each game's experience is worked out again.
			final ProfileProgress.Inputs counting = inputs(campaigns, null);
			counting.zone = inputs.zone;
			ProfileProgress.rebuild(games, counting, null);
		}
		long created = profiles.created(name);
		if (created <= 0) {
			// A profile the engine's menu made has no date of its own; its first game stands in for it.
			for (final ProfileGame game : games) {
				if ((game.time > 0) && ((created <= 0) || (game.time < created))) {
					created = game.time;
				}
			}
		}
		final ProfileData data = new ProfileData(name, created, games, progress);
		data.achievements = achievements;
		data.inputs = inputs;
		data.icon = profiles.icon(name);
		data.count();
		// What the Home page shows of the profile without reading its file.
		profiles.whileListed(name, () -> {
			profiles.setUnseen(name, progress.unseen.size());
			profiles.setIconTier(name, data.iconTier());
		});
		data.missionTotal = progress.missionTotal();
		data.rating = CampaignMastery.rating(progress.missions.values(), data.missionTotal);
		data.tier = Math.max(CampaignMastery.tier(progress.missions, data.missionTotal), progress.highestTier);
		return data;
	}

	/**
	 * What the profile's last game added: its progress is worked out again without that game and set against the
	 * progress now. The last game is the last one logged, whatever time the clock had. Null for a profile without games.
	 */
	public ProgressDelta lastGameDelta() {
		if (this.games.isEmpty() || (this.inputs == null)) {
			return null;
		}
		return lastGameDelta(this.games, this.progress, this.inputs);
	}

	static ProgressDelta lastGameDelta(final List<ProfileGame> games, final ProfileProgress progress,
			final ProfileProgress.Inputs inputs) {
		final List<ProfileGame> earlier = games.subList(0, games.size() - 1);
		final ProfileProgress before = ProfileProgress.rebuild(earlier, inputs, null);
		if (!before.achievements.keySet().containsAll(progress.achievements.keySet())) {
			// What these games do not give with these data was unlocked before, with other data.
			final ProfileProgress all = ProfileProgress.rebuild(games, inputs, null);
			for (final Map.Entry<String, Long> entry : progress.achievements.entrySet()) {
				if (!all.achievements.containsKey(entry.getKey())) {
					before.achievements.put(entry.getKey(), entry.getValue());
				}
			}
		}
		for (final ProfileGame game : earlier) {
			if (game.continued) {
				// It counted in the progress before the newest game, which is the same game played on.
				game.xp = 0;
			}
		}
		return ProgressDelta.between(before, progress, inputs.achievements);
	}

	/** The games a filter of the match list keeps, the newest first; the list is not to be changed. */
	public List<ProfileGame> listed(final int filter) {
		return this.listed.computeIfAbsent(filter, key -> ProfileLogic.filtered(this.games, key));
	}

	/** {@link ProfileLogic#count} of the profile's games. */
	public int[] counted(final Integer race, final int filterOrRace) {
		return this.counted.computeIfAbsent(race + ":" + filterOrRace,
				key -> ProfileLogic.count(this.games, race, filterOrRace));
	}

	/** The standing of a campaign in the edition it stands highest in; null when it has no game. */
	public ProgressView campaign(final CampaignCatalog.Entry entry) {
		ProfileProgress.Campaign found = null;
		for (final boolean reforged : new boolean[] { false, true }) {
			final ProfileProgress.Campaign campaign = this.progress.campaigns.get(campaignKey(reforged, entry));
			if ((campaign != null) && ((found == null) || (campaign.rating > found.rating))) {
				found = campaign;
			}
		}
		if (found == null) {
			return null;
		}
		return new ProgressView(found.rating, Math.max(found.tier, found.highestTier));
	}

	/** A campaign's rating and the tier it shows, which never falls below the highest it had. */
	public static final class ProgressView {
		public final double rating;
		public final int tier;

		ProgressView(final double rating, final int tier) {
			this.rating = rating;
			this.tier = tier;
		}
	}

	/**
	 * The state of one mission of a campaign, from either version of its map (the shown one first); null when it was
	 * never won.
	 *
	 * @param mission the mission's index in the campaign's list, from 0
	 */
	public MissionRow mission(final CampaignCatalog.Entry entry, final int mission, final boolean reforged) {
		String key = AchievementRules.missionKey(AchievementRules.editionName(reforged), entry.getProgressSection(), mission);
		CampaignMastery.Mission state = this.progress.missions.get(key);
		if (state == null) {
			key = AchievementRules.missionKey(AchievementRules.editionName(!reforged), entry.getProgressSection(), mission);
			state = this.progress.missions.get(key);
		}
		if (state == null) {
			return null;
		}
		// The last victory is played again over a fresh state to tell how much it gave and whether it raised a result.
		final CampaignMastery.Mission replay = new CampaignMastery.Mission();
		boolean raised = false;
		double gain = 0;
		final List<ProfileGame> list = this.gamesByMission.get(key);
		if (list != null) {
			final List<ProfileGame> ordered = new ArrayList<>(list);
			ordered.sort((a, b) -> Long.compare(a.time, b.time));
			for (final ProfileGame game : ordered) {
				if (game.cheat) {
					// A victory after a cheat gave no points and changed no result.
					gain = 0;
					raised = false;
					continue;
				}
				final int difficulty = CampaignMastery.difficultyOf(game.difficulty);
				final double q = CampaignMastery.performance(game.totalScore,
						replay.firstScore >= 0 ? replay.firstScore : -1);
				gain = CampaignMastery.win(replay, difficulty, q,
						game.saveLoaded ? CampaignMastery.SAVE_FACTOR : 1.0);
				if ((replay.firstScore < 0) && (game.totalScore >= 0)) {
					replay.firstScore = game.totalScore;
				}
				raised = replay.stale[difficulty] == 0;
			}
		}
		return new MissionRow(state, raised, (int) Math.round(gain));
	}

	/** The icon the profile chose, or null before it chose one. */
	public PlayerIcons.Icon chosenIcon() {
		return PlayerIcons.byKey(this.icon);
	}

	/** The highest campaign mastery tier the profile has had, which the tournament icons ask for. */
	public int highestTier() {
		int highest = this.tier;
		for (final ProfileProgress.Campaign campaign : this.progress.campaigns.values()) {
			highest = Math.max(highest, campaign.highestTier);
		}
		return highest;
	}

	/** The score of the profile's level icon: the tier its weighted wins reach, 1 at the least. */
	public int iconTier() {
		return Math.max(1, ProfileProgress.iconTier(this.progress.weightedWinsTotal, false));
	}
}
