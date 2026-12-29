package com.etheller.warsmash.launcher;

/** What the launcher keeps in its own store, by key, and the choices it stores. */
public final class LauncherKeys {
	public static final String PREFERENCES = "launcher";
	public static final String KEY_EDITION = "edition";
	public static final String EDITION_ROC = "roc";
	/** Whether the Forsaken Kingdom skin shows its own menu scene over the chosen edition; true until changed. */
	public static final String KEY_FORSAKEN_SCENE = "forsakenScene";
	public static final String EDITION_TFT = "tft";
	public static final String KEY_MUSIC = "music";
	/** The skin the player chose; absent until they choose, and then the skin follows the game data. */
	public static final String KEY_SKIN = "skin";
	/** The skin the launcher showed last, for a game started without the launcher (desktop). */
	public static final String KEY_SKIN_SHOWN = "skinShown";
	public static final String KEY_ANIMATED = "animatedBackground";
	/** Whether the launcher looks for a newer engine release when it starts (on by default), and the one skipped. */
	public static final String KEY_UPDATE_CHECK = "updateCheck";
	public static final String KEY_UPDATE_SKIPPED = "updateSkipped";
	/** Whether the profiles are kept in the shared storage, where an uninstall leaves them (on by default; Android). */
	public static final String KEY_PROFILES_SHARED = "profilesShared";
	/** Set once the player was told that the session logs are kept (they are on by default). */
	public static final String KEY_SESSION_LOG_NOTICE = "sessionLogNotice";
	/** Set once the player accepted the notice of the map download pages. */
	public static final String KEY_MAPDL_ACCEPTED = "mapDownloadsAccepted";
	/** Set once the player has read what unlocking a campaign by hand does and agreed. */
	public static final String KEY_UNLOCK_ASKED = "campaignUnlockAsked";
	/** The desktop's in-game graphics and texture size limit; Android keeps them in the engine configuration. */
	public static final String KEY_GRAPHICS = "graphics";
	public static final String KEY_TEXTURE_SIZE = "textureSize";
	public static final String KEY_RENDER_SCALE = "renderScale";
	public static final String KEY_CAMPAIGN = "campaign";
	public static final String KEY_MISSION = "mission";
	/** Set once the player has read that the game data's movies cannot be played. */
	public static final String KEY_OLD_MOVIES_TOLD = "campaignOldMoviesTold";
	/** Which campaign of a campaign file of two is shown; absent for the choice between them. */
	public static final String KEY_CAMPAIGN_PART = "campaignPart";
	/**
	 * The custom campaign chosen while {@link #KEY_CAMPAIGN} names custom campaigns: its file, or its file name alone,
	 * see {@link GameCatalog.Campaigns#customCampaign}.
	 */
	public static final String KEY_CUSTOM_CAMPAIGN = "customCampaign";
	public static final String KEY_DIFFICULTY = "difficulty";
	public static final String KEY_MAP = "customMap";
	/** The folder open in the custom game's map list and in the LAN map list, kept apart; "" is the top. */
	public static final String KEY_MAP_FOLDER = "customMapFolder";
	public static final String KEY_LAN_MAP_FOLDER = "lanMapFolder";
	/** The folder open in the replay list and in the custom campaign list, kept as the map lists'. */
	public static final String KEY_REPLAY_FOLDER = "replayFolder";
	public static final String KEY_CAMPAIGN_FOLDER = "customCampaignFolder";
	public static final String KEY_OPTIONS = "customOptions";
	/** The slot settings of a custom game, kept per map: this prefix, a colon and the map's path. */
	public static final String KEY_SLOTS = "customSlots";
	public static final String KEY_SAVE = "save";
	/** The replay chosen: its file name, behind its folders and slashes when it lies in some. */
	public static final String KEY_REPLAY = "replay";
	public static final String KEY_RETURN_PAGE = "returnPage";
	/** The race the player chose for the custom game started last (lobby race index), for the statistics. */
	public static final String KEY_LAUNCH_RACE = "launchRace";
	/** Set while a game started from here runs; a launcher that finds it without a result knows the game died. */
	public static final String KEY_LAUNCHED = "launched";
	/** The difficulties the engine's campaign screen offers (1.29 measured: Normal and Hard): the stored name and the glue string. */
	public static final String[][] DIFFICULTIES = { { "normal", "NORMAL" }, { "hard", "HARD" } };
	/** The campaign screen's choice of maps since 1.32; the first is the default, as there. */
	public static final String[][] CAMPAIGN_MAPS = { { LaunchRequest.CAMPAIGN_MAPS_REFORGED, "CAMPAIGN_VERSION_REFORGED" },
		{ LaunchRequest.CAMPAIGN_MAPS_CLASSIC, "CAMPAIGN_VERSION_CLASSIC" } };

	private LauncherKeys() {
	}

	/**
	 * The game version an edition plays as, which picks the skin's versioned fields such as the campaign list: 0 for
	 * Reign of Chaos, 1 for The Frozen Throne; the fallback when the edition is not told.
	 */
	public static int editionGameVersion(final String edition, final int fallback) {
		if (EDITION_ROC.equals(edition)) {
			return 0;
		}
		return EDITION_TFT.equals(edition) ? 1 : fallback;
	}
}
