package com.etheller.warsmash.launcher;

import java.util.Map;

/**
 * How well a profile has played the missions of a campaign. Each mission keeps, for every difficulty, the best result
 * (q, the score against the mission's reference score), the victories and the replays since the last real
 * improvement; the points of all missions of a campaign give its rating, and the rating its tier. A mission's state
 * only ever changes through {@link #win}, in the order the games were played, so the same games always give the same
 * points.
 */
public final class CampaignMastery {
	public static final int EASY = 0;
	public static final int NORMAL = 1;
	public static final int HARD = 2;
	public static final double Q_CAP = 1.5;
	private static final double BASE_FIRST = 100;
	private static final double BASE_IMPROVE = 150;
	private static final double BASE_REPLAY = 20;
	private static final double RAISE_BONUS = 50;
	private static final double SIGNIFICANT = 0.05;
	/** A mission won from a save gives this share of its points. */
	public static final double SAVE_FACTOR = 0.75;
	/** The best Hard result an average of which the highest tier asks for. */
	public static final double CHAMPION_HARD_Q = 1.2;
	public static final int TIERS = 8;

	private CampaignMastery() {
	}

	/** The difficulty of a log's name; a missing or unknown name is Normal. */
	public static int difficultyOf(final String name) {
		if ("easy".equalsIgnoreCase(name)) {
			return EASY;
		}
		return "hard".equalsIgnoreCase(name) ? HARD : NORMAL;
	}

	public static String nameOf(final int difficulty) {
		return difficulty == EASY ? "easy" : difficulty == HARD ? "hard" : "normal";
	}

	public static double factor(final int difficulty) {
		switch (difficulty) {
		case EASY:
			return 0.6;
		case HARD:
			return 1.5;
		default:
			return 1.0;
		}
	}

	/** The rating a tier starts at. */
	public static double threshold(final int tier) {
		switch (tier) {
		case 1:
			return 0.05;
		case 2:
			return 0.40;
		case 3:
			return 0.80;
		case 4:
			return 1.25;
		case 5:
			return 1.70;
		case 6:
			return 2.30;
		case 7:
			return 3.00;
		default:
			return 0;
		}
	}

	/** The state of one mission. */
	public static final class Mission {
		public final double[] best = new double[3];
		public final int[] wins = new int[3];
		public final int[] stale = new int[3];
		/** Victories after a cheat, per difficulty: they complete the mission but give no points and no result. */
		public final int[] cheated = new int[3];
		public double points;
		/** The score of the first counted victory, the reference score while the table has none. */
		public int firstScore = -1;

		/** Whether the mission is completed, by a victory of any kind. */
		public boolean won() {
			return earned() || ((this.cheated[EASY] + this.cheated[NORMAL] + this.cheated[HARD]) > 0);
		}

		public boolean wonAt(final int difficulty) {
			return earnedAt(difficulty) || (this.cheated[difficulty] > 0);
		}

		/** Whether the mission was won without a cheat; only such victories count for the achievements. */
		public boolean earned() {
			return (this.wins[EASY] + this.wins[NORMAL] + this.wins[HARD]) > 0;
		}

		public boolean earnedAt(final int difficulty) {
			return this.wins[difficulty] > 0;
		}

		int victories() {
			int all = 0;
			for (int d = EASY; d <= HARD; d++) {
				all += this.wins[d] + this.cheated[d];
			}
			return all;
		}

		double bestWonFactor() {
			double most = 0;
			for (int d = EASY; d <= HARD; d++) {
				if (this.wins[d] > 0) {
					most = Math.max(most, factor(d));
				}
			}
			return most;
		}
	}

	/** The result of a game against the mission's reference score, between 0 and {@link #Q_CAP}. */
	public static double performance(final int score, final double reference) {
		if ((score < 0) || (reference <= 0)) {
			return 1.0;
		}
		return Math.max(0, Math.min(Q_CAP, score / reference));
	}

	/**
	 * Counts a victory and returns the points it adds.
	 *
	 * @param weight 1 for a victory, {@link #SAVE_FACTOR} for one won from a save; the state moves on as for a
	 *               full victory, only the points are smaller
	 */
	public static double win(final Mission mission, final int difficulty, final double q, final double weight) {
		final double d = factor(difficulty);
		final int wins = mission.wins[difficulty];
		final double best = mission.best[difficulty];
		double gain;
		if (wins == 0) {
			final double earlier = mission.bestWonFactor();
			gain = BASE_FIRST * d * q;
			if ((earlier > 0) && (d > earlier)) {
				gain += RAISE_BONUS * (d - earlier);
			}
			mission.best[difficulty] = q;
			mission.stale[difficulty] = 0;
		}
		else {
			final double delta = q - best;
			if (delta >= Math.max(SIGNIFICANT, SIGNIFICANT * best)) {
				gain = (BASE_IMPROVE * d * delta) + (BASE_REPLAY * d * q);
				mission.best[difficulty] = q;
				mission.stale[difficulty] = 0;
			}
			else {
				gain = BASE_REPLAY * d * q * Math.pow(0.5, mission.stale[difficulty] + 1);
				mission.stale[difficulty]++;
			}
		}
		gain *= weight;
		mission.wins[difficulty] = wins + 1;
		mission.points += gain;
		return gain;
	}

	/**
	 * Counts a victory after a cheat: the mission is completed at that difficulty, but it adds no points and sets no
	 * result, so a later victory without a cheat still counts as the first.
	 */
	public static void complete(final Mission mission, final int difficulty) {
		mission.cheated[difficulty]++;
	}

	/** The rating of a campaign of {@code missionCount} missions, the given ones being the ones played. */
	public static double rating(final Iterable<Mission> played, final int missionCount) {
		if (missionCount <= 0) {
			return 0;
		}
		double sum = 0;
		for (final Mission mission : played) {
			sum += mission.points;
		}
		return sum / (100.0 * missionCount);
	}

	/** The tier of a campaign of {@code missionCount} missions of which {@code played} have a state. */
	public static int tier(final Map<String, Mission> played, final int missionCount) {
		if (missionCount <= 0) {
			return 0;
		}
		final double rating = rating(played.values(), missionCount);
		int won = 0;
		int wonHard = 0;
		double hardBest = 0;
		for (final Mission mission : played.values()) {
			if (mission.won()) {
				won++;
			}
			if (mission.wonAt(HARD)) {
				wonHard++;
				hardBest += mission.best[HARD];
			}
		}
		if (won == 0) {
			return 0;
		}
		int tier = 0;
		for (int t = 1; t < TIERS; t++) {
			if (rating < threshold(t)) {
				break;
			}
			if ((t == 5) && (won < missionCount)) {
				break;
			}
			if ((t >= 6) && (wonHard < missionCount)) {
				break;
			}
			if ((t == 7) && ((hardBest / missionCount) < (CHAMPION_HARD_Q - 1e-9))) {
				break;
			}
			tier = t;
		}
		return tier;
	}
}
