package com.etheller.warsmash.launcher;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * What is ours about the achievements the game data lists: which ids are an older definition of another, the reward
 * portrait of an id, how a campaign's missions are named in the match log, and how the achievements of the online
 * game's tournaments and internet cafes are made into LAN ones. The rules themselves (the wins, the missions, the
 * difficulties) come from the data.
 */
public final class AchievementRules {
	public static final int NONE = -1;
	public static final String EDITION_CLASSIC = "classic";
	public static final String EDITION_REFORGED = "reforged";

	/** The last id of the tournament achievements that are for one against one games; the later ones are for any LAN game. */
	static final int LAN_ONE_VS_ONE_LAST_ID = 160;

	/** The LAN games a series counts. */
	enum Lan {
		/** Two players, the opponent a person. */
		ONE_VS_ONE,
		/** Any game with at least one person among the opponents. */
		ANY_HUMAN,
		/** A game against two or more opponents, one of them a person. */
		SEVERAL_OPPONENTS
	}

	private AchievementRules() {
	}

	/**
	 * The id of the later definition that an earlier one repeats (the list defines most achievements twice), or
	 * {@link #NONE} for a definition that stands for itself.
	 */
	public static int twinOf(final int id) {
		switch (id) {
		case 1:
			return 63;
		case 2:
			return 64;
		case 5:
			return 71;
		case 6:
			return 72;
		default:
			break;
		}
		if ((id >= 7) && (id <= 16)) {
			return id + 46;
		}
		if ((id >= 17) && (id <= 22)) {
			return id + 48;
		}
		if ((id >= 23) && (id <= 52)) {
			return id + 52;
		}
		return NONE;
	}

	/** The Reforged portrait number an id unlocks, or {@link AchievementDefs#NO_PORTRAIT}. */
	static int portraitOf(final int id) {
		final int twin = twinOf(id);
		if (twin != NONE) {
			return portraitOf(twin);
		}
		if ((id == 3) || (id == 4)) {
			return 18;
		}
		if ((id >= 53) && (id <= 110)) {
			return id - 48;
		}
		if ((id >= 111) && (id <= 155)) {
			return id - 42;
		}
		if ((id >= 156) && (id <= 160)) {
			return id - 40;
		}
		if ((id >= 161) && (id <= 165)) {
			return id - 45;
		}
		return AchievementDefs.NO_PORTRAIT;
	}

	/**
	 * The glue string key (without its {@code _NAME} / {@code _DESC} ending) of the name and text of the reward an
	 * achievement gives in the game's data, or null for an id the data names none.
	 */
	public static String textKey(final int id) {
		if ((id >= 53) && (id <= 110)) {
			return String.format(java.util.Locale.ROOT, "COLLECTION_PORTRAIT_%02d", id - 48);
		}
		if ((id >= 111) && (id <= 130)) {
			return String.format(java.util.Locale.ROOT, "COLLECTION_ROC_PORTRAIT_%02d", id - 109);
		}
		if ((id >= 131) && (id <= 160)) {
			return String.format(java.util.Locale.ROOT, "COLLECTION_TFT_PORTRAIT_%02d", id - 130);
		}
		if ((id >= 161) && (id <= 165)) {
			return String.format(java.util.Locale.ROOT, "COLLECTION_PORTRAIT_%02d", id - 98);
		}
		return null;
	}

	/** The ids of the melee series of the expansion (tier 2x to 6x); the first game's series are 111 to 130. */
	private static final int EXPANSION_SERIES_FIRST_ID = 131;
	private static final int EXPANSION_SERIES_LAST_ID = 155;

	/** Whether a campaign of the list is one of The Frozen Throne. */
	static boolean isExpansionCampaign(final String campaign) {
		return "TFT".equals(campaign) || "TFTFull".equals(campaign) || "FOD".equals(campaign);
	}

	/** Whether a chapter of the list is one of The Frozen Throne. */
	static boolean isExpansionChapter(final String chapter) {
		return chapter.endsWith("Ex");
	}

	/** Whether an achievement asks for something only The Frozen Throne has: its campaigns, chapters or melee series. */
	static boolean isExpansion(final AchievementDefs.Def def) {
		switch (def.type) {
		case AchievementDefs.TYPE_CAMPAIGN:
			return isExpansionCampaign(def.subtype);
		case AchievementDefs.TYPE_CHAPTER:
			return isExpansionChapter(def.subtype);
		case AchievementDefs.TYPE_MELEE:
			return (def.id >= EXPANSION_SERIES_FIRST_ID) && (def.id <= EXPANSION_SERIES_LAST_ID);
		default:
			return false;
		}
	}

	/**
	 * The launcher string (without arguments except the wins) that says what an achievement asks, for the ones whose
	 * description the game data does not give; null when there is none.
	 */
	public static String descriptionName(final AchievementDefs.Def def) {
		switch (def.type) {
		case AchievementDefs.TYPE_CAMPAIGN:
			return ProfileLogic.hardOnly(def) ? "profile_ach_desc_campaign_hard" : "profile_ach_desc_campaign";
		case AchievementDefs.TYPE_CHAPTER:
			return ProfileLogic.hardOnly(def) ? "profile_ach_desc_chapter_hard" : "profile_ach_desc_chapter";
		case AchievementDefs.TYPE_TOURNAMENT:
			return lanOf(def) == Lan.ONE_VS_ONE ? "profile_ach_desc_lan_one" : "profile_ach_desc_lan";
		case AchievementDefs.TYPE_IGR:
			return "profile_ach_desc_lan_several";
		default:
			return null;
		}
	}

	/** The LAN games an achievement of the tournament or internet cafe type counts. */
	static Lan lanOf(final AchievementDefs.Def def) {
		if (AchievementDefs.TYPE_IGR.equals(def.type)) {
			return Lan.SEVERAL_OPPONENTS;
		}
		return def.id <= LAN_ONE_VS_ONE_LAST_ID ? Lan.ONE_VS_ONE : Lan.ANY_HUMAN;
	}

	/**
	 * The race series a race wins achievement counts, in the numbering of the race lists (0 random, 1 human, 2 orc,
	 * 3 undead, 4 night elf), or {@link #NONE}.
	 */
	public static int seriesOf(final String subtype) {
		switch (subtype) {
		case "Random":
			return 0;
		case "Human":
			return 1;
		case "Orc":
			return 2;
		case "Undead":
			return 3;
		case "NightElf":
			return 4;
		default:
			return NONE;
		}
	}

	/** The edition a map list is, as the match log names it. */
	public static String editionName(final boolean reforged) {
		return reforged ? EDITION_REFORGED : EDITION_CLASSIC;
	}

	/** The key the match log gives a mission of a campaign, see {@link CampaignKeys#key}. */
	public static String missionKey(final String edition, final String section, final int mission) {
		return CampaignKeys.key(edition, section, mission);
	}

	/**
	 * The missions each campaign of the catalog has in each edition, as {@code edition:section} to a count, the in-engine
	 * cinematics not counted; a custom campaign is left out.
	 */
	public static java.util.Map<String, Integer> missionCounts(final CampaignCatalog catalog) {
		final java.util.Map<String, Integer> counts = new java.util.TreeMap<>();
		if (catalog == null) {
			return counts;
		}
		for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
			if (entry.isCustom()) {
				continue;
			}
			for (final boolean reforged : new boolean[] { false, true }) {
				int played = 0;
				for (final CampaignMission mission : entry.getMissions(reforged)) {
					if (!mission.isModel()) {
						played++;
					}
				}
				if (played > 0) {
					counts.put(editionName(reforged) + ":" + entry.getProgressSection(), played);
				}
			}
		}
		return counts;
	}
}
