package com.etheller.warsmash.launcher;

/**
 * The pages of the Android launcher by number, where Back leads from each, and which one shows again when the system
 * closed the launcher in the background. The numbers are kept in the preferences and in the saved state.
 */
public final class LauncherPages {
	public static final int PREP = -1;
	public static final int HOME = 0;
	public static final int OPTIONS = 1;
	public static final int CUSTOM_CAMPAIGNS = 2;
	public static final int CAMPAIGN = 3;
	public static final int MISSIONS = 4;
	public static final int CUSTOM = 5;
	public static final int LOAD = 6;
	public static final int PROFILE = 7;
	public static final int REPLAY = 8;
	public static final int LAN = 9;
	/** Only a page to return to: the profile on its Matches tab, where a replay started from a game's card ends. */
	public static final int PROFILE_MATCHES = 10;
	/** Get maps, reached from Custom Games; the rail shows Custom Games pressed. */
	public static final int MAPS = 11;
	/** No page is under this one: Back asks to leave, or leaves while the skin is still prepared. */
	public static final int NONE = -2;

	private LauncherPages() {
	}

	/** The page Back leads to, {@link #NONE} from Home and from the preparation. */
	public static int back(final int page) {
		switch (page) {
		case OPTIONS:
		case CUSTOM_CAMPAIGNS:
		case CAMPAIGN:
		case CUSTOM:
		case LOAD:
		case PROFILE:
		case REPLAY:
		case LAN:
		case PROFILE_MATCHES:
			return HOME;
		case MISSIONS:
			return CAMPAIGN;
		case MAPS:
			return CUSTOM;
		default:
			return NONE;
		}
	}

	/**
	 * The page to keep for a launcher the system may close: the one shown, or while the skin is prepared the one that
	 * comes after.
	 */
	public static int kept(final int shown, final int afterPrep) {
		return shown == PREP ? afterPrep : shown;
	}

	/** The page to open for a kept number; Home for one this version does not know. */
	public static int restored(final int kept) {
		return back(kept) == NONE ? HOME : kept;
	}
}
