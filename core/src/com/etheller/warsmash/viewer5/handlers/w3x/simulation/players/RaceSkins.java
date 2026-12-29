package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

/**
 * The interface a player sees when it is not the one of the race played: the race skin a map's script gives a player, or
 * the interface race of the map information. Both are written as race preferences, and one of them, the Forsaken, is a
 * skin without a race.
 */
public final class RaceSkins {
	private static final int HUMAN = 1;
	private static final int ORC = 2;
	private static final int NIGHT_ELF = 4;
	private static final int UNDEAD = 8;
	private static final int FORSAKEN = 128;

	private RaceSkins() {
	}

	/** The section of the game's skins a race preference names; null for random, "the player selects it" and none. */
	public static String section(final int racePreference) {
		switch (racePreference) {
		case HUMAN:
			return "Human";
		case ORC:
			return "Orc";
		case NIGHT_ELF:
			return "NightElf";
		case UNDEAD:
			return "Undead";
		case FORSAKEN:
			return "Forsaken";
		default:
			return null;
		}
	}

	/** The skin of a race preference the race table may not know; null for one that names no skin. */
	public static CRacePreference skin(final int racePreference) {
		return section(racePreference) == null ? null
				: new CRacePreference(Integer.numberOfTrailingZeros(racePreference) + 1);
	}

	/**
	 * @param skin             the race skin the script gave the player, or null
	 * @param mapInterfaceRace the interface race of the map information
	 * @param race             the section of the race the player plays
	 * @return the section of the game's skins the player's interface is made of
	 */
	public static String interfaceSection(final CRacePreference skin, final int mapInterfaceRace, final String race) {
		final String own = skin == null ? null : section(skin.getBitMaskValue());
		if (own != null) {
			return own;
		}
		final String map = section(mapInterfaceRace);
		return map == null ? race : map;
	}
}