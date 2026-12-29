package com.etheller.warsmash.launcher;

import java.util.Arrays;
import java.util.List;

/** The launcher's skirmish lobby: the slots of the chosen map, the advanced options and the game they start. */
public final class CustomGame {
	/** The slot choices of the skirmish lobby: the engine's lobby type and the glue string. */
	public static final String[][] SLOT_TYPES = { { "OPEN", "OPEN" }, { "CLOSED", "CLOSED" },
		{ "COMPUTER_NEWBIE", "COMPUTER_NEWBIE" }, { "COMPUTER_NORMAL", "COMPUTER_NORMAL" },
		{ "COMPUTER_INSANE", "COMPUTER_INSANE" } };
	public static final int SLOT_YOU = -1;
	public static final int SLOT_HIDDEN = -2;
	public static final int SLOT_OPEN = 0;
	public static final int SLOT_COMPUTER_NEWBIE = 2;
	public static final int SLOT_COMPUTER_NORMAL = 3;
	public static final int SLOT_COMPUTER_INSANE = 4;
	/** Race item indexes as the lobby and the map information count them: 0 is random. */
	public static final String[][] RACES = { { "RANDOM" }, { "HUMAN" }, { "ORC" }, { "UNDEAD" }, { "NIGHT_ELF" } };
	/** Advanced options in the order of the launch contract's names; Lock Teams is on in a new lobby. */
	public static final String[] OPTION_NAMES = { "lockTeams", "teamsTogether", "sharedControl", "randomRaces",
		"randomHero" };
	/** The options the page shows; teams together is not among them and stays on, as the original starts it. */
	public static final int[] OPTION_SHOWN = { 0, 2, 3, 4 };
	public static final int OPTION_TEAMS_TOGETHER = 1;
	/** The player colours by number: the glue string. */
	public static final String[][] COLOR_NAMES = { { "COLOR_RED" }, { "COLOR_BLUE" }, { "COLOR_TEAL" },
		{ "COLOR_PURPLE" }, { "COLOR_YELLOW" }, { "COLOR_ORANGE" }, { "COLOR_GREEN" }, { "COLOR_PINK" },
		{ "COLOR_GRAY" }, { "COLOR_LIGHT_BLUE" }, { "COLOR_DARK_GREEN" }, { "COLOR_BROWN" }, { "COLOR_MAROON" },
		{ "COLOR_NAVY" }, { "COLOR_TURQUOISE" }, { "COLOR_VIOLET" }, { "COLOR_WHEAT" }, { "COLOR_PEACH" },
		{ "COLOR_MINT" }, { "COLOR_LAVENDER" }, { "COLOR_COAL" }, { "COLOR_SNOW" }, { "COLOR_EMERALD" },
		{ "COLOR_PEANUT" } };
	public static final int[] PLAYER_COLORS = { 0xFFFF0303, 0xFF0042FF, 0xFF1CE6B9, 0xFF540081, 0xFFFFFC00,
		0xFFFE8A0E, 0xFF20C000, 0xFFE55BB0, 0xFF959697, 0xFF7EBFF1, 0xFF106246, 0xFF4E2A04, 0xFF9B0000, 0xFF0000C3, 0xFF00EAFF, 0xFFBE00FE, 0xFFEBCD87, 0xFFF8A48B,
		0xFFBFFF80, 0xFFDCB9EB, 0xFF504F55, 0xFFEBF0FF, 0xFF00781E, 0xFFA46F33 };

	public int[] slotTypes = new int[0];
	public int[] slotRaces = new int[0];
	/** The team of a slot, -1 for the map's own. */
	public int[] slotTeams = new int[0];
	/** The colour of a slot, -1 for the map's own. */
	public int[] slotColors = new int[0];
	public boolean[] advanced = new boolean[OPTION_NAMES.length];

	/** Fixed player settings hold only with custom forces; melee maps carry the flag without them. */
	public static boolean fixedSlots(final GameCatalog.MapDetails details) {
		return details.fixedSettings && details.customForces;
	}

	/**
	 * Whether the lobby lets the host change who plays a slot. Fixed settings fix races, teams and colours and the
	 * computers the map itself plays; a user slot can still be closed or given a computer.
	 */
	public static boolean typeEditable(final GameCatalog.MapDetails details, final int index) {
		return !fixedSlots(details) || (details.slots.get(index).type != 2);
	}

	/** Whether the lobby lets the host pick the race of a slot: fixed settings keep it, unless the map leaves it selectable. */
	public static boolean raceEditable(final GameCatalog.MapDetails details, final int index) {
		if (!fixedSlots(details)) {
			return true;
		}
		final GameCatalog.Slot slot = details.slots.get(index);
		return (slot.type == 1) && (slot.race == 0);
	}

	/** The advanced options as the launcher stores them: the names of those that are on. */
	public static boolean[] advancedOptions(final String stored) {
		final List<String> on = Arrays.asList((stored == null ? OPTION_NAMES[0] : stored).split(","));
		final boolean[] options = new boolean[OPTION_NAMES.length];
		for (int i = 0; i < options.length; i++) {
			options[i] = on.contains(OPTION_NAMES[i]);
		}
		return options;
	}

	/** Turns an advanced option on or off and gives what the launcher stores for them. */
	public String setOption(final int option, final boolean on) {
		this.advanced[option] = on;
		final StringBuilder names = new StringBuilder();
		for (int i = 0; i < OPTION_NAMES.length; i++) {
			if (this.advanced[i]) {
				names.append(names.length() > 0 ? "," : "").append(OPTION_NAMES[i]);
			}
		}
		return names.toString();
	}

	/**
	 * The lobby's first setup: the first user slot is the player, the computer slots the map plays (all of them with
	 * fixed settings), and when the map gives no computer, the next user slot is Computer (Normal) as in the original
	 * single player lobby. The others are open.
	 */
	public void chooseSlots(final GameCatalog.MapDetails details) {
		final int count = details.slots.size();
		this.slotTypes = new int[count];
		this.slotRaces = new int[count];
		this.slotTeams = new int[count];
		this.slotColors = new int[count];
		Arrays.fill(this.slotTeams, -1);
		Arrays.fill(this.slotColors, -1);
		boolean you = false;
		boolean computer = false;
		for (int i = 0; i < count; i++) {
			final GameCatalog.Slot slot = details.slots.get(i);
			this.slotRaces[i] = (slot.race >= 0) && (slot.race < RACES.length) ? slot.race : 0;
			if (slot.type == 1) {
				this.slotTypes[i] = you ? SLOT_OPEN : SLOT_YOU;
				you = true;
			}
			else if (slot.type == 2) {
				this.slotTypes[i] = !computer || details.fixedSettings ? SLOT_COMPUTER_NORMAL : SLOT_OPEN;
				computer = true;
			}
			else {
				this.slotTypes[i] = SLOT_HIDDEN;
			}
		}
		if (!computer && !fixedSlots(details)) {
			for (int i = 0; i < count; i++) {
				if ((details.slots.get(i).type == 1) && (this.slotTypes[i] == SLOT_OPEN)) {
					this.slotTypes[i] = SLOT_COMPUTER_NORMAL;
					break;
				}
			}
		}
		// A slot's own colour is its map number, which the map keeps apart; the first setup still never shares one.
		for (int i = 0; i < count; i++) {
			resolveColor(details, i);
		}
	}

	/** The prefs key under which the slot settings of a map are remembered. */
	public static String slotsKey(final String mapPath) {
		return LauncherKeys.KEY_SLOTS + ":" + mapPath;
	}

	/** The slot settings as the launcher stores them for the map: types, races, teams and colours, slot by slot. */
	public String slotsState() {
		final StringBuilder state = new StringBuilder();
		for (int i = 0; i < this.slotTypes.length; i++) {
			state.append(i > 0 ? ";" : "").append(this.slotTypes[i]).append(',').append(this.slotRaces[i]).append(',')
					.append(this.slotTeams[i]).append(',').append(this.slotColors[i]);
		}
		return state.toString();
	}

	/**
	 * Puts the settings a game of this map was started with back over the first setup, as the original keeps its
	 * lobby between games. Nothing changes when they do not fit the map (another slot count, a hidden or fixed slot).
	 *
	 * @return whether they were restored
	 */
	public boolean restoreSlots(final GameCatalog.MapDetails details, final String stored) {
		final int count = this.slotTypes.length;
		if ((stored == null) || fixedSlots(details)) {
			return false;
		}
		final String[] slots = stored.split(";");
		if (slots.length != count) {
			return false;
		}
		final int[] types = new int[count];
		final int[] races = new int[count];
		final int[] teams = new int[count];
		final int[] colors = new int[count];
		int you = 0;
		for (int i = 0; i < count; i++) {
			final String[] fields = slots[i].split(",");
			if (fields.length != 4) {
				return false;
			}
			try {
				types[i] = Integer.parseInt(fields[0]);
				races[i] = Integer.parseInt(fields[1]);
				teams[i] = Integer.parseInt(fields[2]);
				colors[i] = Integer.parseInt(fields[3]);
			}
			catch (final NumberFormatException e) {
				return false;
			}
			final boolean hidden = this.slotTypes[i] == SLOT_HIDDEN;
			final boolean userSlot = details.slots.get(i).type == 1;
			if ((types[i] == SLOT_HIDDEN) != hidden || (types[i] < SLOT_HIDDEN) || (types[i] > SLOT_COMPUTER_INSANE)
					|| (races[i] < 0) || (races[i] >= RACES.length) || (teams[i] < -1) || (teams[i] >= PLAYER_COLORS.length)
					|| (colors[i] < -1) || (colors[i] >= PLAYER_COLORS.length)
					|| ((types[i] == SLOT_YOU) && !userSlot)) {
				return false;
			}
			if (types[i] == SLOT_YOU) {
				you++;
			}
		}
		if (you != 1) {
			return false;
		}
		this.slotTypes = types;
		this.slotRaces = races;
		this.slotTeams = teams;
		this.slotColors = colors;
		for (int i = 0; i < count; i++) {
			resolveColor(details, i);
		}
		return true;
	}

	/** Whether a slot is played by somebody: the player or a computer; open, closed and hidden slots hold no colour. */
	public boolean occupied(final int index) {
		return (this.slotTypes[index] == SLOT_YOU) || (this.slotTypes[index] >= SLOT_COMPUTER_NEWBIE);
	}

	/** The colours the other occupied slots have, by colour number; a slot's own colour is never in its own set. */
	public boolean[] takenColors(final GameCatalog.MapDetails details, final int index) {
		final boolean[] taken = new boolean[PLAYER_COLORS.length];
		for (int i = 0; i < this.slotTypes.length; i++) {
			if ((i != index) && occupied(i)) {
				taken[colorOf(details, i)] = true;
			}
		}
		return taken;
	}

	/** The wanted colour when it is free, else the lowest free one; the wanted one when every colour is taken. */
	public static int freeColor(final boolean[] taken, final int wanted) {
		if (!taken[wanted]) {
			return wanted;
		}
		for (int c = 0; c < taken.length; c++) {
			if (!taken[c]) {
				return c;
			}
		}
		return wanted;
	}

	/**
	 * Gives a slot another colour when the one it shows is held by another occupied slot (an open slot became a
	 * computer or the player moved in); fixed settings keep the map's own colours.
	 *
	 * @return whether the colour changed
	 */
	public boolean resolveColor(final GameCatalog.MapDetails details, final int index) {
		if (fixedSlots(details) || !occupied(index)) {
			return false;
		}
		final int color = colorOf(details, index);
		final int free = freeColor(takenColors(details, index), color);
		if (free == color) {
			return false;
		}
		this.slotColors[index] = free;
		return true;
	}

	/** Gives a slot the colour chosen for it, unless another occupied slot has it. */
	public void chooseColor(final GameCatalog.MapDetails details, final int index, final int color) {
		if (!occupied(index) || !takenColors(details, index)[color]) {
			this.slotColors[index] = color;
		}
	}

	/** Gives a slot a type, and its colour a free one when it is now played. */
	public boolean setType(final GameCatalog.MapDetails details, final int index, final int type) {
		this.slotTypes[index] = type;
		return resolveColor(details, index);
	}

	/** Whether the player can move to this slot: a user slot of the map that is not the player's own. */
	public boolean canTake(final GameCatalog.MapDetails details, final int index) {
		return (details.slots.get(index).type == 1) && (this.slotTypes[index] != SLOT_YOU)
				&& (this.slotTypes[index] != SLOT_HIDDEN);
	}

	/** Moves the player to another user slot, which frees the slot the player had; its team and colour are the new slot's. */
	public void take(final GameCatalog.MapDetails details, final int index) {
		for (int i = 0; i < this.slotTypes.length; i++) {
			if (this.slotTypes[i] == SLOT_YOU) {
				if (raceEditable(details, i) && raceEditable(details, index)) {
					this.slotRaces[index] = this.slotRaces[i];
				}
				this.slotTypes[i] = SLOT_OPEN;
			}
		}
		this.slotTypes[index] = SLOT_YOU;
		resolveColor(details, index);
	}

	/** The first user slot of the map: the one a fixed lobby gives the player when nothing says otherwise. */
	private int firstUserSlot(final GameCatalog.MapDetails details) {
		for (int i = 0; i < details.slots.size(); i++) {
			if (details.slots.get(i).type == 1) {
				return i;
			}
		}
		return -1;
	}

	/** The team a slot starts in: its force when the map sets forces, else a team of its own. */
	public static int defaultTeam(final GameCatalog.MapDetails details, final int index) {
		final GameCatalog.Slot slot = details.slots.get(index);
		if (details.customForces && (slot.force >= 0) && (slot.force < details.forces.size())) {
			return slot.force;
		}
		return index;
	}

	/** The colour a slot shows: the one chosen, else the map's player number. */
	public int colorOf(final GameCatalog.MapDetails details, final int index) {
		return this.slotColors[index] >= 0 ? this.slotColors[index]
				: Math.abs(details.slots.get(index).id) % PLAYER_COLORS.length;
	}

	/** The race the player chose (lobby race index), 0 for random or no player slot. */
	public int playerRace() {
		int race = 0;
		for (int i = 0; i < this.slotTypes.length; i++) {
			if (this.slotTypes[i] == SLOT_YOU) {
				race = this.slotRaces[i];
			}
		}
		return race;
	}

	/** The game this lobby starts on a map. */
	public LaunchRequest request(final GameCatalog.MapDetails details) {
		final StringBuilder slots = new StringBuilder();
		final boolean fixed = fixedSlots(details);
		final int firstUser = firstUserSlot(details);
		for (int i = 0; i < details.slots.size(); i++) {
			if (this.slotTypes[i] == SLOT_HIDDEN) {
				continue;
			}
			if (fixed) {
				// The map keeps teams, colours and its own computers; races only where it leaves them selectable.
				final int race = raceEditable(details, i) && (this.slotRaces[i] > 0) ? this.slotRaces[i]
						: LauncherSlot.MAP_VALUE;
				if (this.slotTypes[i] == SLOT_YOU) {
					if ((race != LauncherSlot.MAP_VALUE) || (i != firstUser)) {
						new LauncherSlot(details.slots.get(i).id, "USER", race, LauncherSlot.MAP_VALUE,
								LauncherSlot.MAP_VALUE).appendTo(slots);
					}
				}
				else if ((i == firstUser) && (this.slotTypes[i] == SLOT_OPEN)) {
					// The player moved away from the slot the map would give the player.
					new LauncherSlot(details.slots.get(i).id, SLOT_TYPES[SLOT_OPEN][0], LauncherSlot.MAP_VALUE,
							LauncherSlot.MAP_VALUE, LauncherSlot.MAP_VALUE).appendTo(slots);
				}
				else if (typeEditable(details, i) && (this.slotTypes[i] != SLOT_OPEN)) {
					new LauncherSlot(details.slots.get(i).id, SLOT_TYPES[this.slotTypes[i]][0], race,
							LauncherSlot.MAP_VALUE, LauncherSlot.MAP_VALUE).appendTo(slots);
				}
				continue;
			}
			final String type = this.slotTypes[i] == SLOT_YOU ? "USER" : SLOT_TYPES[this.slotTypes[i]][0];
			new LauncherSlot(details.slots.get(i).id, type, this.slotRaces[i], this.slotTeams[i], this.slotColors[i])
					.appendTo(slots);
		}
		final StringBuilder options = new StringBuilder();
		for (int i = 0; i < OPTION_NAMES.length; i++) {
			if (this.advanced[i] || (i == OPTION_TEAMS_TOGETHER)) {
				options.append(options.length() > 0 ? "," : "").append(OPTION_NAMES[i]);
			}
		}
		final LaunchRequest request = new LaunchRequest();
		request.customMap = details.path;
		request.mapFile = details.path;
		request.chosen = details.file;
		request.chosenStamp = details.stamp;
		request.slots = slots.toString();
		request.options = options.toString();
		return request;
	}
}
