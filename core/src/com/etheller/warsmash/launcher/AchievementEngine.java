package com.etheller.warsmash.launcher;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Works the achievements out while {@link ProfileProgress#rebuild} goes through the games in order: after each game
 * the series that game can have moved are looked at, and an achievement is unlocked at the first game that reaches it.
 * It reads the missions the progress has won so far and counts the wins of the series itself, so for the same games it
 * unlocks the same achievements at the same games every time.
 */
final class AchievementEngine {
	private static final int CAMPAIGNS = 1;
	private static final int MELEE = 2;
	private static final int LAN = 4;

	private final AchievementDefs defs;
	private final ProfileProgress.Inputs inputs;
	private final ProfileProgress progress;
	/** Weighted wins of each race series, 0 being the games that began with the random race. */
	private final double[] seriesWins = new double[ProfileProgress.RACES];
	private final Map<AchievementRules.Lan, Integer> lanWins = new TreeMap<>();
	/** Unlocked id to {time, game index}. */
	private final Map<Integer, long[]> unlocked = new TreeMap<>();

	AchievementEngine(final AchievementDefs defs, final ProfileProgress.Inputs inputs, final ProfileProgress progress) {
		this.defs = defs;
		this.inputs = inputs;
		this.progress = progress;
	}

	Map<Integer, long[]> unlocked() {
		return this.unlocked;
	}

	/** The campaign and chapter achievements the missions won so far reach (those won before the log began). */
	void missionsWon(final long time, final int index) {
		check(time, index, CAMPAIGNS);
	}

	/**
	 * Takes one game in.
	 *
	 * @param weight what the game counts for the race series: 0 for a game that does not count
	 */
	void game(final ProfileGame game, final double weight, final long time, final int index) {
		int changed = 0;
		if (game.campaign()) {
			if (game.victory() && !game.cheat && !game.customCampaign) {
				changed |= CAMPAIGNS;
			}
		}
		else {
			final int series = seriesPlayed(game);
			if ((weight > 0) && (series != AchievementRules.NONE)) {
				this.seriesWins[series] += weight;
				changed |= MELEE;
			}
			changed |= countLan(game);
		}
		if (changed != 0) {
			check(time, index, changed);
		}
	}

	static int seriesPlayed(final ProfileGame game) {
		if ((game.chosenRace >= 0) && (game.chosenRace < ProfileProgress.RACES)) {
			return game.chosenRace;
		}
		// A log without the chosen race tells only the race played; a game with an unknown race is in no series.
		return (game.race > 0) && (game.race < ProfileProgress.RACES) ? game.race : AchievementRules.NONE;
	}

	private int countLan(final ProfileGame game) {
		if (!ProfileGame.SOURCE_LAN.equals(game.source) || !game.victory() || game.cheat || game.observer
				|| game.legacy) {
			return 0;
		}
		int humans = 0;
		for (final String opponent : game.opponents) {
			if ("human".equals(opponent)) {
				humans++;
			}
		}
		if (humans == 0) {
			return 0;
		}
		add(AchievementRules.Lan.ANY_HUMAN);
		if (game.opponents.size() == 1) {
			add(AchievementRules.Lan.ONE_VS_ONE);
		}
		else {
			add(AchievementRules.Lan.SEVERAL_OPPONENTS);
		}
		return LAN;
	}

	private void add(final AchievementRules.Lan kind) {
		final Integer before = this.lanWins.get(kind);
		this.lanWins.put(kind, before == null ? 1 : before + 1);
	}

	private int lanWins(final AchievementRules.Lan kind) {
		final Integer wins = this.lanWins.get(kind);
		return wins == null ? 0 : wins;
	}

	private void check(final long time, final int index, final int families) {
		for (final AchievementDefs.Def def : this.defs.all()) {
			if (this.unlocked.containsKey(def.id) || ((familyOf(def) & families) == 0)) {
				continue;
			}
			final double[] counter = counter(def);
			if ((counter[1] > 0) && (counter[0] + 1e-9 >= counter[1])) {
				this.unlocked.put(def.id, new long[] { time, index });
			}
		}
	}

	private static int familyOf(final AchievementDefs.Def def) {
		switch (def.type) {
		case AchievementDefs.TYPE_CAMPAIGN:
		case AchievementDefs.TYPE_CHAPTER:
			return CAMPAIGNS;
		case AchievementDefs.TYPE_MELEE:
			return MELEE;
		case AchievementDefs.TYPE_IGR:
		case AchievementDefs.TYPE_TOURNAMENT:
			return LAN;
		default:
			return 0;
		}
	}

	/** {current, target} of an achievement now; a target of 0 is one that cannot be reached. */
	double[] counter(final AchievementDefs.Def def) {
		switch (def.type) {
		case AchievementDefs.TYPE_CHAPTER:
			return chapter(def.subtype, def.difficulties);
		case AchievementDefs.TYPE_CAMPAIGN:
			return campaign(def.subtype, def.difficulties);
		case AchievementDefs.TYPE_MELEE: {
			final int series = AchievementRules.seriesOf(def.subtype);
			return new double[] { series == AchievementRules.NONE ? 0 : this.seriesWins[series], def.requiredWins };
		}
		case AchievementDefs.TYPE_IGR:
		case AchievementDefs.TYPE_TOURNAMENT:
			return new double[] { lanWins(AchievementRules.lanOf(def)), def.requiredWins };
		default:
			return new double[] { 0, 0 };
		}
	}

	/** The missions of a chapter won, and the missions it has, in the edition that has most of it won. */
	private double[] chapter(final String chapter, final List<String> difficulties) {
		double[] best = null;
		for (int version = 0; version < 2; version++) {
			final String edition = AchievementRules.editionName(version == 1);
			// The list names the maps of a chapter, which are the chapters of a campaign without its interludes.
			int[] listed = this.inputs.catalog == null ? null
					: CampaignKeys.missionsOf(this.inputs.catalog, chapter, this.defs.chapterMaps(chapter));
			if ((listed == null) && (this.inputs.catalog != null)) {
				listed = CampaignKeys.playedMissions(this.inputs.catalog, chapter, version == 1);
			}
			final Integer counted = this.inputs.missionCounts.get(edition + ":" + chapter);
			final int total = listed != null ? listed.length : counted != null ? counted : this.defs.missionCount(chapter);
			if (total <= 0) {
				continue;
			}
			// Without the campaign in the data nothing tells which of its missions the list means.
			final boolean known = (this.inputs.catalog == null) || (listed != null);
			int won = 0;
			for (int at = 0; known && (at < total); at++) {
				final CampaignMastery.Mission state = this.progress.missions
						.get(AchievementRules.missionKey(edition, chapter, listed != null ? listed[at] : at));
				if ((state != null) && reaches(state, difficulties)) {
					won++;
				}
			}
			if ((best == null) || ((long) won * (long) best[1] > (long) best[0] * (long) total)) {
				best = new double[] { won, total };
			}
		}
		return best != null ? best : new double[] { 0, 0 };
	}

	/** The missions won over all the chapters of a campaign; the campaign is won when every chapter is. */
	private double[] campaign(final String campaign, final List<String> difficulties) {
		double won = 0;
		double total = 0;
		boolean all = true;
		for (final String chapter : this.defs.chaptersOf(campaign)) {
			final double[] part = chapter(chapter, difficulties);
			won += part[0];
			total += part[1];
			all &= (part[1] > 0) && (part[0] >= part[1]);
		}
		// Short of a chapter the target stays above the count, so the campaign is not reached.
		return new double[] { all ? total : Math.min(won, Math.max(total - 1, 0)), total };
	}

	private static boolean reaches(final CampaignMastery.Mission mission, final List<String> difficulties) {
		if (difficulties.isEmpty()) {
			return mission.earned();
		}
		for (final String difficulty : difficulties) {
			switch (difficulty) {
			case "any":
				if (mission.earned()) {
					return true;
				}
				break;
			case "easy":
				if (mission.earnedAt(CampaignMastery.EASY)) {
					return true;
				}
				break;
			case "normal":
				if (mission.earnedAt(CampaignMastery.NORMAL)) {
					return true;
				}
				break;
			case "hard":
				if (mission.earnedAt(CampaignMastery.HARD)) {
					return true;
				}
				break;
			default:
				break;
			}
		}
		return false;
	}
}
