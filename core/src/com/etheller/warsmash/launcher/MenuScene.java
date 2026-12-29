package com.etheller.warsmash.launcher;

/**
 * The pictures the main menu can have behind it, in the order the logo goes through them, and the timing of the game's
 * recorded change to each (all three seconds long): nothing shows at the start, the screen is wholly covered in the
 * middle, where the picture underneath is changed, and nothing shows at the end again.
 */
public enum MenuScene {
	REIGN_OF_CHAOS("roc", 800, 1700, 2650), FROZEN_THRONE("tft", 600, 1650, 2900), FORSAKEN("fk", 800, 1700, 2650);

	/** The name in the game's file names. */
	public final String key;
	/** Where the recording is played from: what comes before shows nothing. */
	public final int startMillis;
	/** From here the screen is covered and the picture underneath may change. */
	public final int swapMillis;
	/** Nothing is left of the change from here on. */
	public final int endMillis;

	MenuScene(final String key, final int startMillis, final int swapMillis, final int endMillis) {
		this.key = key;
		this.startMillis = startMillis;
		this.swapMillis = swapMillis;
		this.endMillis = endMillis;
	}

	/** The sections of the game's skins that name the mouse cursor over the scene; the first the data has one in. */
	public String[] cursorSkins() {
		switch (this) {
		case REIGN_OF_CHAOS:
			return new String[] { "Orc" };
		case FROZEN_THRONE:
			return new String[] { "Undead" };
		default:
			return new String[] { "Forsaken", "Undead" };
		}
	}

	/** The scene shown for the chosen edition, unless the Forsaken Kingdom one is over it. */
	public static MenuScene shown(final boolean reignOfChaos, final boolean forsaken) {
		if (forsaken) {
			return FORSAKEN;
		}
		return reignOfChaos ? REIGN_OF_CHAOS : FROZEN_THRONE;
	}

	/** @param hasForsaken whether the skin shown offers the Forsaken Kingdom scene */
	public MenuScene next(final boolean hasForsaken) {
		switch (this) {
		case REIGN_OF_CHAOS:
			return FROZEN_THRONE;
		case FROZEN_THRONE:
			return hasForsaken ? FORSAKEN : REIGN_OF_CHAOS;
		default:
			return REIGN_OF_CHAOS;
		}
	}
}
