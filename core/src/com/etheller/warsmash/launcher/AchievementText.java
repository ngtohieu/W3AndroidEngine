package com.etheller.warsmash.launcher;

import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * The name of an achievement and what the launchers tell about it. Only the newer game data names the rewards and all
 * the chapters; for any other data the launcher has a text of its own for each, so that no key or id is ever shown.
 */
public final class AchievementText {
	private final AchievementDefs defs;
	private final UnaryOperator<String> data;

	/** @param data the game data's text for a glue string key, or null when it has none */
	public AchievementText(final AchievementDefs defs, final UnaryOperator<String> data) {
		this.defs = defs;
		this.data = data;
	}

	/** The name of an achievement: the game's name of its reward, else one made from its rule. */
	public String name(final AchievementDefs.Def def) {
		final String named = rewardName(def);
		if (named != null) {
			return named;
		}
		if (def.requiredWins > 0) {
			return LauncherText.get("profile_ach_wins", series(def), def.requiredWins);
		}
		final String name;
		if (def.type.equals(AchievementDefs.TYPE_CAMPAIGN)) {
			final List<String> chapters = this.defs.chaptersOf(def.subtype);
			name = chapters.size() == 1 ? chapter(chapters.get(0))
					: LauncherText.get(def.subtype.equals("ROC") ? "profile_reign" : "profile_frozen");
		}
		else {
			name = chapter(def.subtype);
		}
		return ProfileLogic.hardOnly(def) ? name + " (" + glue("HARD", "HARD") + ")" : name;
	}

	/** The title of a chapter. */
	private String chapter(final String chapter) {
		final String key = this.defs.chapterText(chapter);
		return glue(key.isEmpty() ? "CAMP_" + chapter.toUpperCase(Locale.ROOT) + "_HEADER" : key, chapter);
	}

	/** Whose wins a series counts: a race's, or the ones against other players. */
	private String series(final AchievementDefs.Def def) {
		final int race = def.type.equals(AchievementDefs.TYPE_MELEE) ? AchievementRules.seriesOf(def.subtype)
				: AchievementRules.NONE;
		if (race == AchievementRules.NONE) {
			return LauncherText.get("profile_ach_multiplayer");
		}
		return glue(CustomGame.RACES[race][0], def.subtype);
	}

	/**
	 * What an achievement asks, made from its rule; null when there is none. The game data's own texts name online modes
	 * this game does not have, in every language in other words, so they are not shown.
	 */
	public String description(final AchievementDefs.Def def) {
		if (def.type.equals(AchievementDefs.TYPE_MELEE)) {
			return LauncherText.get("profile_ach_win_games", def.requiredWins, series(def));
		}
		final String rule = AchievementRules.descriptionName(def);
		return rule == null ? null : LauncherText.get(rule, def.requiredWins);
	}

	/** What a hover or a long press shows: the name, what it asks, how far it has come and how the wins are counted. */
	public String tip(final AchievementDefs.Def def, final ProfileProgress progress) {
		final StringBuilder tip = new StringBuilder(name(def));
		final String description = description(def);
		if (description != null) {
			tip.append('\n').append(description);
		}
		final double[] counter = progress.achievementCounter(def.id);
		if (counter[1] > 0) {
			tip.append('\n').append(LauncherNumbers.wins(counter[0])).append(" / ")
					.append(LauncherNumbers.wins(counter[1]));
		}
		if (def.type.equals(AchievementDefs.TYPE_MELEE)) {
			tip.append('\n').append(LauncherText.get("profile_tip_weights", weight("ai:easy"), weight("ai:normal"),
					weight("ai:insane"), weight("human")));
		}
		return tip.toString();
	}

	private static String weight(final String opponent) {
		return LauncherNumbers.wins(AccountXp.opponentWinWeight(opponent));
	}

	private String rewardName(final AchievementDefs.Def def) {
		final String key = AchievementRules.textKey(def.id);
		final String text = key == null ? null : GlueText.inLauncherLanguage(this.data.apply(key + "_NAME"));
		return text == null ? null : GlueText.plain(text);
	}

	/** The game data's text for the key, else the launcher's own; the last word is for a key neither knows. */
	private String glue(final String key, final String unknown) {
		final String name = "glue_" + key.toLowerCase(Locale.ROOT);
		final String own = LauncherText.get(name);
		return GlueText.plain(GlueText.shown(key, this.data.apply(key), own.equals(name) ? unknown : own));
	}
}
