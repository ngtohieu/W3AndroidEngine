package com.etheller.warsmash.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * What the profile pages of both launchers decide alike: which games a filter keeps and how they are counted, the
 * achievement categories and their missions, which replay a game belongs to, and which picture an icon or an
 * achievement shows in a skin.
 */
public final class ProfileLogic {
	private static final String CUSTOM_KEY = "custom:";
	public static final int ALL = 0;
	public static final int MELEE = 1;
	public static final int LAN = 2;
	public static final int CUSTOM = 3;
	public static final int CAMPAIGN = 4;
	/** How long after a game ended its replay may still be said to be its replay: the score screen stays open a while. */
	public static final long REPLAY_GRACE_MILLIS = 10 * 60 * 1000L;

	public static final int CAT_CAMPAIGN = 0;
	public static final int CAT_CHAPTERS = 1;
	/** Then the races in the order of the Summary's table (human, orc, undead, night elf, random), then the multiplayer wins. */
	public static final int[] RACE_SERIES = { 1, 2, 3, 4, 0 };
	public static final int CAT_MULTIPLAYER = 2 + RACE_SERIES.length;
	public static final int CATEGORIES = CAT_MULTIPLAYER + 1;

	/** Why a game gave no experience. */
	public static final int NO_XP_UNKNOWN = 0;
	public static final int NO_XP_CHEAT = 1;
	public static final int NO_XP_SHORT = 2;
	public static final int NO_XP_AWAY = 3;

	private ProfileLogic() {
	}

	/** Whether a game belongs to a filter: all games, melee, LAN, custom games or campaign missions. */
	public static boolean matches(final ProfileGame game, final int filter) {
		switch (filter) {
		case MELEE:
			return !game.campaign() && !ProfileGame.SOURCE_LAN.equals(game.source)
					&& !ProfileGame.KIND_CUSTOM.equals(game.kind);
		case LAN:
			return ProfileGame.SOURCE_LAN.equals(game.source);
		case CUSTOM:
			return !game.campaign() && !ProfileGame.SOURCE_LAN.equals(game.source)
					&& ProfileGame.KIND_CUSTOM.equals(game.kind);
		case CAMPAIGN:
			return game.campaign();
		default:
			return true;
		}
	}

	/** The games a filter keeps, the newest first. */
	public static List<ProfileGame> filtered(final List<ProfileGame> games, final int filter) {
		final List<ProfileGame> shown = new ArrayList<>();
		for (int i = games.size() - 1; i >= 0; i--) {
			if (matches(games.get(i), filter)) {
				shown.add(games.get(i));
			}
		}
		// Newest first by time; games of the same time keep the newer-logged first.
		shown.sort((a, c) -> Long.compare(c.time, a.time));
		return shown;
	}

	/**
	 * Games, wins and ties of the games a filter keeps ({@code race} null), or of a race among the games the given
	 * filter keeps.
	 */
	public static int[] count(final List<ProfileGame> games, final Integer race, final int filterOrRace) {
		final int[] count = new int[3];
		for (final ProfileGame game : games) {
			if (game.replay || game.observer || !game.countsInStatistics()) {
				continue;
			}
			final boolean won = game.victory();
			final boolean tie = "tie".equals(game.result);
			if (!won && !tie && !"defeat".equals(game.result) && !"quit".equals(game.result)) {
				continue;
			}
			final boolean keep = race == null ? matches(game, filterOrRace)
					: matches(game, filterOrRace) && (game.race == race);
			if (keep) {
				count[0]++;
				if (won) {
					count[1]++;
				}
				else if (tie) {
					// A tie is a game of its own: neither a win nor a loss, so it stays out of the share of wins.
					count[2]++;
				}
			}
		}
		return count;
	}

	/**
	 * The mission of an installed custom campaign a game's key names; null for another key, or when the campaign or its
	 * mission is no longer there.
	 */
	public static CampaignMission customMissionOf(final GameCatalog.Campaigns campaigns, final String mapKey) {
		final int end = mapKey.lastIndexOf(':');
		if ((campaigns == null) || !mapKey.startsWith(CUSTOM_KEY) || (end < CUSTOM_KEY.length())) {
			return null;
		}
		return missionOfMap(campaigns.customCampaign(mapKey.substring(CUSTOM_KEY.length(), end)),
				mapKey.substring(end + 1));
	}

	static CampaignMission missionOfMap(final CampaignCatalog.Entry campaign, final String file) {
		if (campaign != null) {
			for (final CampaignMission mission : campaign.getMissions(false)) {
				if (MapSections.fileName(mission.getMapFilename()).equalsIgnoreCase(file)) {
					return mission;
				}
			}
		}
		return null;
	}

	/** The mission a campaign game's key names, from the campaigns of the game data; null when it names none. */
	public static CampaignMission missionOf(final CampaignCatalog catalog, final String mapKey) {
		if ((catalog == null) || (ProfileGame.missionIndexOf(mapKey) < 0)) {
			return null;
		}
		final String section = ProfileGame.sectionOf(mapKey);
		final boolean reforged = "reforged".equals(ProfileGame.editionOf(mapKey));
		for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
			if (!entry.isCustom() && entry.getProgressSection().equals(section)) {
				final List<CampaignMission> missions = entry.getMissions(reforged);
				final int index = ProfileGame.missionIndexOf(mapKey);
				return index < missions.size() ? missions.get(index) : null;
			}
		}
		return null;
	}

	/** Why a game gave no experience, as far as the log tells; -1 when it gave some or the reason is not told. */
	public static int noXpReason(final ProfileGame game) {
		if ((game.xp != 0) || game.legacy) {
			return -1;
		}
		if (game.cheat) {
			return NO_XP_CHEAT;
		}
		if (!game.campaign() && (game.seconds >= 0) && ((game.seconds / 60.0) < AccountXp.MIN_MINUTES)) {
			return NO_XP_SHORT;
		}
		if (!game.campaign() && (game.actions >= 0) && (game.seconds > 0)
				&& ((game.actions / (game.seconds / 60.0)) < AccountXp.MIN_ACTIONS_PER_MINUTE)) {
			return NO_XP_AWAY;
		}
		return -1;
	}

	/**
	 * The replay of a game: the file the log names, or else the one recorded while the game was played (the replay of
	 * the latest game is overwritten by the next one, so an older game has none).
	 */
	public static GameCatalog.ReplayEntry replayOf(final ProfileGame game,
			final List<GameCatalog.ReplayEntry> replays) {
		if ((replays == null) || game.observer) {
			return null;
		}
		GameCatalog.ReplayEntry best = null;
		long bestGap = Long.MAX_VALUE;
		for (final GameCatalog.ReplayEntry entry : replays) {
			if (entry.warcraft || entry.damaged) {
				continue;
			}
			if (!game.replayFile.isEmpty()) {
				if (entry.file.getName().equalsIgnoreCase(game.replayFile)) {
					return entry;
				}
				continue;
			}
			final long end = entry.recorded + Math.round(entry.length * 1000f);
			final long gap = game.time - end;
			if ((game.time > 0) && (entry.recorded > 0) && (game.time >= entry.recorded) && (gap <= REPLAY_GRACE_MILLIS)
					&& (Math.abs(gap) < bestGap)) {
				best = entry;
				bestGap = Math.abs(gap);
			}
		}
		return best;
	}

	// ---- achievements ----

	/** The category of an achievement, or -1 for one the profile does not show. */
	public static int categoryOf(final AchievementDefs defs, final AchievementDefs.Def def) {
		if (defs.isHidden(def.id)) {
			return -1;
		}
		switch (def.type) {
		case AchievementDefs.TYPE_CAMPAIGN:
			return CAT_CAMPAIGN;
		case AchievementDefs.TYPE_CHAPTER:
			return CAT_CHAPTERS;
		case AchievementDefs.TYPE_TOURNAMENT:
			return CAT_MULTIPLAYER;
		case AchievementDefs.TYPE_MELEE: {
			final int series = AchievementRules.seriesOf(def.subtype);
			for (int i = 0; i < RACE_SERIES.length; i++) {
				if (RACE_SERIES[i] == series) {
					return 2 + i;
				}
			}
			return -1;
		}
		default:
			return -1;
		}
	}

	/** The achievements of a category. */
	public static List<AchievementDefs.Def> inCategory(final ProfileData data, final int category) {
		final List<AchievementDefs.Def> found = new ArrayList<>();
		for (final AchievementDefs.Def def : data.achievements.all()) {
			if (categoryOf(data.achievements, def) == category) {
				found.add(def);
			}
		}
		return found;
	}

	public static int reached(final ProfileData data, final List<AchievementDefs.Def> list) {
		int count = 0;
		for (final AchievementDefs.Def def : list) {
			if (data.progress.isUnlocked(def.id)) {
				count++;
			}
		}
		return count;
	}

	public static boolean hasFresh(final List<AchievementDefs.Def> list, final java.util.Set<Integer> fresh) {
		for (final AchievementDefs.Def def : list) {
			if (fresh.contains(def.id)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The tile size and the row pitch of the Summary's achievements so that the corner chips of the last row still
	 * end above {@code bottom}: {size, pitch}. {@code edge} is where on a tile (0..1) its chip sits and {@code chipHalf}
	 * how far the chip reaches above and below that line.
	 */
	public static float[] achievementGrid(final float firstCentre, final float pitchX, final float pitch,
			final float bottom, final int rows, final float edge, final float chipHalf) {
		final float widest = pitchX * 0.73f;
		final int gaps = Math.max(1, rows - 1);
		final float below = edge - 0.5f;
		float fitted = Math.min(pitch, (bottom - firstCentre - chipHalf - (widest * below)) / gaps);
		if ((fitted * 0.72f) < widest) {
			fitted = Math.min(pitch, (bottom - firstCentre - chipHalf) / (gaps + (0.72f * below)));
		}
		fitted = Math.max(fitted, 1);
		return new float[] { Math.min(widest, fitted * 0.72f), fitted };
	}

	/** Whether an achievement is asked for on Hard only. */
	public static boolean hardOnly(final AchievementDefs.Def def) {
		return def.difficulties.contains("hard") && !def.difficulties.contains("any");
	}

	/** One mission of the card of an achievement. */
	public static final class MissionLine {
		public final CampaignMission mission;
		public final boolean reached;
		/** The best difficulty it was won at (0 easy to 2 hard), or -1 when it was not won. */
		public final int best;

		MissionLine(final CampaignMission mission, final boolean reached, final int best) {
			this.mission = mission;
			this.reached = reached;
			this.best = best;
		}
	}

	/** The missions a campaign or chapter achievement asks for, in the campaign's order; none for the other kinds. */
	public static List<MissionLine> missionsOf(final ProfileData data, final CampaignCatalog catalog,
			final AchievementDefs.Def def, final boolean reforged) {
		final List<MissionLine> lines = new ArrayList<>();
		final List<String> chapters = new ArrayList<>();
		if (def.type.equals(AchievementDefs.TYPE_CAMPAIGN)) {
			chapters.addAll(data.achievements.chaptersOf(def.subtype));
		}
		else if (def.type.equals(AchievementDefs.TYPE_CHAPTER)) {
			chapters.add(def.subtype);
		}
		if ((catalog == null) || chapters.isEmpty()) {
			return lines;
		}
		final boolean hard = hardOnly(def);
		for (final String chapter : chapters) {
			final CampaignCatalog.Entry entry = catalog.entryOfProgressSection(chapter);
			if (entry == null) {
				continue;
			}
			final List<CampaignMission> missions = entry.getMissions(reforged);
			int[] indices = CampaignKeys.missionsOf(catalog, chapter, data.achievements.chapterMaps(chapter));
			if (indices == null) {
				final List<Integer> played = new ArrayList<>();
				for (int i = 0; i < missions.size(); i++) {
					if (!missions.get(i).isModel()) {
						played.add(i);
					}
				}
				indices = new int[played.size()];
				for (int i = 0; i < indices.length; i++) {
					indices[i] = played.get(i);
				}
			}
			for (final int index : indices) {
				if ((index < 0) || (index >= missions.size())) {
					continue;
				}
				final ProfileData.MissionRow row = data.mission(entry, index, reforged);
				int best = -1;
				if (row != null) {
					for (int d = CampaignMastery.HARD; d >= CampaignMastery.EASY; d--) {
						if (row.state.wonAt(d)) {
							best = d;
							break;
						}
					}
				}
				final boolean reached = (row != null) && (hard ? row.state.wonAt(CampaignMastery.HARD) : row.state.won());
				lines.add(new MissionLine(missions.get(index), reached, best));
			}
		}
		return lines;
	}

	// ---- art ----

	/**
	 * The name of the picture of a player icon in a skin's art, or null when the game data has none of it.
	 *
	 * @param has whether the skin's art has a picture of this name
	 */
	public static String iconFile(final PlayerIcons.Icon icon, final boolean reforged, final Predicate<String> has) {
		if (icon == null) {
			return null;
		}
		if (reforged && (icon.portrait > 0) && has.test(SkinArt.portraitFile(icon.portrait - 1))) {
			return SkinArt.portraitFile(icon.portrait - 1);
		}
		final String button = reforged ? icon.hdButton : icon.classicButton;
		if ((button != null) && has.test(SkinArt.buttonFile(button))) {
			return SkinArt.buttonFile(button);
		}
		// The classic skin has no square picture of a few icons; the Reforged portrait stands in for them.
		final String portrait = (icon.portrait > 0) ? SkinArt.portraitFile(true, icon.portrait - 1, reforged) : null;
		return (portrait != null) && has.test(portrait) ? portrait : null;
	}

	/**
	 * The icons of one race in an edition that the game data has a picture of, by tier: one without, as older data lack
	 * some, is not offered.
	 */
	public static List<PlayerIcons.Icon> shownIcons(final boolean expansion, final int race, final boolean reforged,
			final Predicate<String> has) {
		final List<PlayerIcons.Icon> shown = new ArrayList<>();
		for (final PlayerIcons.Icon icon : PlayerIcons.row(expansion, race)) {
			if (iconFile(icon, reforged, has) != null) {
				shown.add(icon);
			}
		}
		return shown;
	}

	/** The icon an edition's page opens on when none of it is in use; null when the game data has a picture of none. */
	public static PlayerIcons.Icon firstIcon(final boolean expansion, final boolean reforged, final Predicate<String> has) {
		for (final int race : new int[] { 1, 2, 3, 4, 0, PlayerIcons.TOURNEY }) {
			final List<PlayerIcons.Icon> shown = shownIcons(expansion, race, reforged, has);
			if (!shown.isEmpty()) {
				return shown.get(0);
			}
		}
		return null;
	}

	/** The picture of a command button (the categories of the achievements) in a skin, or null. */
	public static String buttonFile(final String button, final Predicate<String> has) {
		return has.test(SkinArt.buttonFile(button)) ? SkinArt.buttonFile(button) : null;
	}

	/**
	 * The picture of an achievement category; the mark of its race (the Random one for the others), which every game data
	 * has, where the data lacks the category's own.
	 */
	public static String categoryFile(final int category, final boolean reforged, final Predicate<String> has) {
		final String own = ownCategoryFile(category, reforged, has);
		if (own != null) {
			return own;
		}
		final boolean race = (category > CAT_CHAPTERS) && (category < CAT_MULTIPLAYER);
		return SkinArt.raceIcon(race ? RACE_SERIES[category - 2] : 0);
	}

	private static String ownCategoryFile(final int category, final boolean reforged, final Predicate<String> has) {
		if (category == CAT_CAMPAIGN) {
			return buttonFile("BTNSpellBookBLS", has);
		}
		if (category == CAT_CHAPTERS) {
			return buttonFile(reforged ? "BTNBookOfSummoning" : "BTNScroll", has);
		}
		if (category == CAT_MULTIPLAYER) {
			return iconFile(PlayerIcons.byKey("tier2x-tourney"), reforged, has);
		}
		final String[] keys = { "random", "human", "orc", "undead", "nightelf" };
		return iconFile(PlayerIcons.byKey("tier5-" + keys[RACE_SERIES[category - 2]]), reforged, has);
	}

	/** The picture of an achievement: its reward portrait (Reforged), else the nearest classic command button. */
	public static String achievementFile(final ProfileData data, final AchievementDefs.Def def, final boolean reforged,
			final Predicate<String> has) {
		final int portrait = data.achievements.rewardPortrait(def.id);
		if (reforged) {
			if ((portrait > 0) && has.test(SkinArt.portraitFile(portrait - 1))) {
				return SkinArt.portraitFile(portrait - 1);
			}
		}
		else {
			final PlayerIcons.Icon icon = PlayerIcons.byPortrait(portrait);
			final String picture = iconFile(icon, false, has);
			if (picture != null) {
				return picture;
			}
			final String button = PlayerIcons.classicButtonOf(def.id);
			if ((button != null) && (buttonFile(button, has) != null)) {
				return buttonFile(button, has);
			}
			if ((portrait > 0) && has.test(SkinArt.portraitFile(true, portrait - 1, false))) {
				return SkinArt.portraitFile(true, portrait - 1, false);
			}
		}
		// The LAN series the page does not list are told of in a notice all the same.
		final int category = categoryOf(data.achievements, def);
		return categoryFile(category < 0 ? CAT_MULTIPLAYER : category, reforged, has);
	}
}
