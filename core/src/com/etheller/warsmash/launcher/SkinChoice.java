package com.etheller.warsmash.launcher;

/**
 * Which launcher skin is shown: the one the player chose in Options, and until they choose, the one that goes with the
 * game data (Reforged art when the data has the Reforged interface, the classic art otherwise).
 */
public final class SkinChoice {
	private SkinChoice() {
	}

	/** Whether the stored value is a choice of the player; an absent value means the skin follows the data. */
	public static boolean isChosen(final String stored) {
		return SkinArt.CLASSIC_SKIN.equals(stored) || SkinArt.isReforged(stored);
	}

	/**
	 * The look the launcher is drawn in. The Forsaken Kingdom skin wears its art only while its own menu picture is up;
	 * over Reign of Chaos and The Frozen Throne it looks as the Reforged one does.
	 */
	public static String look(final String skin, final boolean forsakenScene) {
		return SkinArt.FORSAKEN_SKIN.equals(skin) && !forsakenScene ? SkinArt.REFORGED_SKIN : skin;
	}

	/**
	 * @param stored the value kept for the skin, or null when the player never chose
	 * @param dataHasReforged whether the game data has the Reforged interface the Reforged skin draws with
	 */
	public static String resolve(final String stored, final boolean dataHasReforged) {
		return resolve(stored, dataHasReforged, false);
	}

	/** @param dataHasForsaken whether the game data has the Forsaken Kingdom interface as well */
	public static String resolve(final String stored, final boolean dataHasReforged, final boolean dataHasForsaken) {
		if (SkinArt.CLASSIC_SKIN.equals(stored)) {
			return SkinArt.CLASSIC_SKIN;
		}
		if (SkinArt.FORSAKEN_SKIN.equals(stored) && dataHasReforged && dataHasForsaken) {
			return SkinArt.FORSAKEN_SKIN;
		}
		return dataHasReforged ? SkinArt.REFORGED_SKIN : SkinArt.CLASSIC_SKIN;
	}
}
