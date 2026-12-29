package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.Log;

/**
 * Campaign state scripts change as missions end: what the campaign menu shows. It is the player's profile file, kept
 * in memory and written as it changes, the same for every game of the profile; the map that comes next is the ending
 * game's own ({@link CGameExit}).
 */
public final class CCampaignProgress {
	/**
	 * Scripts number campaigns by their place in the campaign list of the game data, and the lists differ: Reign of
	 * Chaos and The Frozen Throne each start at 0 (1.29 keeps their progress apart), the combined list of later
	 * versions numbers them all at once. Each list therefore keeps its own progress.
	 */
	public enum CampaignList {
		COMBINED, REIGN_OF_CHAOS, FROZEN_THRONE
	}

	private static final class Progress {
		private final Set<Long> missions = new HashSet<>();
		private final Set<Integer> campaigns = new HashSet<>();
		private final Set<Integer> openingCinematics = new HashSet<>();
		private final Set<Integer> endingCinematics = new HashSet<>();
		private final Set<Long> wonMissions = new HashSet<>();
		/** The hardest difficulty (an ordinal of the difficulties) each won mission was won on. */
		private final Map<Long, Integer> wonDifficulties = new HashMap<>();
		private boolean tutorialCleared;
		private int menuCampaignIndex = -1;
		private int classicMenuCampaignIndex = -1;
		/** Which of the two menu choices a script made last: {@link #MENU_CLASSIC}, {@link #MENU_EXPANSION}, else 0. */
		private int lastMenuChoice;
		/** SetDefaultDifficulty, or -1 while the game difficulty is the default. */
		private int defaultDifficulty = -1;
		private final Set<Integer> customCampaignButtons = new HashSet<>();
		/** A custom campaign's won missions by their maps, each with the button it was then and its difficulty. */
		private final Map<String, MapWin> wonMaps = new TreeMap<>();

		private void write(final DataOutputStream out) throws IOException {
			writeMissions(out, this.missions);
			writeFlags(out, this.campaigns);
			writeFlags(out, this.openingCinematics);
			writeFlags(out, this.endingCinematics);
			out.writeBoolean(this.tutorialCleared);
			out.writeInt(this.menuCampaignIndex);
			out.writeInt(this.classicMenuCampaignIndex);
			writeMissions(out, this.wonMissions);
			out.writeInt(this.defaultDifficulty);
			writeFlags(out, this.customCampaignButtons);
			out.writeInt(this.wonDifficulties.size());
			for (final Map.Entry<Long, Integer> won : this.wonDifficulties.entrySet()) {
				out.writeLong(won.getKey());
				out.writeInt(won.getValue());
			}
		}

		private void read(final DataInputStream in, final int version) throws IOException {
			readMissions(in, this.missions);
			readFlags(in, this.campaigns);
			readFlags(in, this.openingCinematics);
			readFlags(in, this.endingCinematics);
			this.tutorialCleared = in.readBoolean();
			this.menuCampaignIndex = in.readInt();
			this.classicMenuCampaignIndex = version >= 2 ? in.readInt() : -1;
			if (version >= 4) {
				readMissions(in, this.wonMissions);
			}
			if (version >= 5) {
				this.defaultDifficulty = in.readInt();
				readFlags(in, this.customCampaignButtons);
			}
			if (version >= 6) {
				final int count = in.readInt();
				for (int i = 0; i < count; i++) {
					final long key = in.readLong();
					this.wonDifficulties.put(key, in.readInt());
				}
			}
		}

		/** Takes over what differs between the two. */
		private void merge(final Progress before, final Progress after) {
			mergeSet(before.missions, after.missions, this.missions);
			mergeSet(before.campaigns, after.campaigns, this.campaigns);
			mergeSet(before.openingCinematics, after.openingCinematics, this.openingCinematics);
			mergeSet(before.endingCinematics, after.endingCinematics, this.endingCinematics);
			mergeSet(before.wonMissions, after.wonMissions, this.wonMissions);
			mergeSet(before.customCampaignButtons, after.customCampaignButtons, this.customCampaignButtons);
			for (final Map.Entry<Long, Integer> won : after.wonDifficulties.entrySet()) {
				this.wonDifficulties.merge(won.getKey(), won.getValue(), Math::max);
			}
			for (final Map.Entry<String, MapWin> won : after.wonMaps.entrySet()) {
				final MapWin own = won.getValue();
				final MapWin earlier = before.wonMaps.get(won.getKey());
				if ((earlier == null) || (earlier.button != own.button) || (earlier.difficulty != own.difficulty)) {
					final MapWin there = this.wonMaps.get(won.getKey());
					this.wonMaps.put(won.getKey(), there == null ? own
							: new MapWin(own.button, Math.max(there.difficulty, own.difficulty)));
				}
			}
			if (before.tutorialCleared != after.tutorialCleared) {
				this.tutorialCleared = after.tutorialCleared;
			}
			if (before.defaultDifficulty != after.defaultDifficulty) {
				this.defaultDifficulty = after.defaultDifficulty;
			}
			if (before.menuCampaignIndex != after.menuCampaignIndex) {
				this.menuCampaignIndex = after.menuCampaignIndex;
			}
			if (before.classicMenuCampaignIndex != after.classicMenuCampaignIndex) {
				this.classicMenuCampaignIndex = after.classicMenuCampaignIndex;
			}
			if (before.lastMenuChoice != after.lastMenuChoice) {
				this.lastMenuChoice = after.lastMenuChoice;
			}
		}

		private static <T> void mergeSet(final Set<T> before, final Set<T> after, final Set<T> into) {
			for (final T value : before) {
				if (!after.contains(value)) {
					into.remove(value);
				}
			}
			for (final T value : after) {
				if (!before.contains(value)) {
					into.add(value);
				}
			}
		}
	}

	private static final class MapWin {
		private final int button;
		private final int difficulty;

		private MapWin(final int button, final int difficulty) {
			this.button = button;
			this.difficulty = difficulty;
		}
	}

	// Scripts of the simulation thread and the launcher both reach the progress; an ordered map keeps the file as it was.
	private static final Map<CampaignList, Progress> PROGRESS = new java.util.concurrent.ConcurrentSkipListMap<>();
	private static volatile CampaignList campaignList = CampaignList.COMBINED;
	public static final String STORE_FILE = "Campaigns.w3v";
	private static final int STORE_VERSION = 6;
	/**
	 * After the lists a file may hold the menu choice order of each list: builds that know only the version 6 layout stop
	 * reading after the lists and lose nothing but this order.
	 */
	private static final int MENU_ORDER_MARK = 0x4D454E55;
	/** After the custom campaigns a file may hold the maps of the missions won, which older builds do not read. */
	private static final int WON_MAPS_MARK = 0x4D415053;
	private static final int MENU_CLASSIC = 1;
	private static final int MENU_EXPANSION = 2;
	private static volatile boolean loaded;
	/**
	 * A custom campaign keeps its own progress, apart from the game's campaign lists: its scripts show its mission
	 * buttons by their place in its own list.
	 */
	public static final String CUSTOM_STORE_FILE = "CustomCampaigns.w3v";
	// Scripts of the simulation thread and the launcher's saves both reach it.
	private static final Map<String, Progress> CUSTOM_PROGRESS = new java.util.concurrent.ConcurrentHashMap<>();
	/** The custom campaign the scripts' progress goes to, by {@code War3Campaign.keyOf}; null for the game's own. */
	private static volatile String customCampaign;
	private static volatile boolean customLoaded;
	/** Test builds open every mission and campaign of the game in the menus; the saved progress stays as it is. */
	private static volatile boolean allMissionsOpen;

	public static void setAllMissionsOpen(final boolean open) {
		allMissionsOpen = open;
	}

	private static final BackgroundStore STORE = new BackgroundStore(STORE_FILE,
			in -> BackgroundStore.bytesOf(in, content -> parse(content, campaignList)), (known, own, current) -> {
				final KeptFile.Reader<Map<CampaignList, Progress>> reader = in -> parse(in, campaignList);
				// The order the lists are written in.
				final Map<CampaignList, Progress> merged = new EnumMap<>(CampaignList.class);
				merged.putAll(merged(parsed(known, reader), parsed(own, reader), parsed(current, reader)));
				return bytesOf(out -> writeLists(out, merged));
			});
	private static final BackgroundStore CUSTOM_STORE = new BackgroundStore(CUSTOM_STORE_FILE,
			in -> BackgroundStore.bytesOf(in, CCampaignProgress::parseCustom), (known, own, current) -> {
				final KeptFile.Reader<Map<String, Progress>> reader = CCampaignProgress::parseCustom;
				final Map<String, Progress> merged = merged(parsed(known, reader), parsed(own, reader),
						parsed(current, reader));
				return bytesOf(out -> writeCustom(out, merged));
			});

	private CCampaignProgress() {
	}

	/** Set by the menu from the campaign list the game data has, before any progress is read or written. */
	public static void setCampaignList(final CampaignList list) {
		campaignList = list;
	}

	private static Progress current() {
		final String custom = customCampaign;
		if (custom != null) {
			if (!customLoaded) {
				customLoaded = true;
				CUSTOM_PROGRESS.putAll(parsed(CUSTOM_STORE.read(), CCampaignProgress::parseCustom));
			}
			return CUSTOM_PROGRESS.computeIfAbsent(custom, key -> new Progress());
		}
		loadOnce();
		return PROGRESS.computeIfAbsent(campaignList, list -> new Progress());
	}

	/**
	 * Makes the progress scripts change and the menus read that of a custom campaign, or again that of the game's own
	 * campaign lists (null).
	 */
	public static void setCustomCampaign(final String key) {
		customCampaign = key;
	}

	public static String getCustomCampaign() {
		return customCampaign;
	}

	private static void loadOnce() {
		if (!loaded) {
			loaded = true;
			PROGRESS.putAll(parsed(STORE.read(), in -> parse(in, campaignList)));
		}
	}

	private static void save() {
		if (customCampaign != null) {
			write(CUSTOM_STORE, CCampaignProgress::writeAllCustom);
			return;
		}
		write(STORE, CCampaignProgress::writeAll);
	}

	private static void write(final BackgroundStore store, final CSaveStorage.Writer writer) {
		try {
			store.write(bytesOf(writer));
		}
		catch (final IOException e) {
			Log.error(e);
		}
	}

	private static byte[] bytesOf(final CSaveStorage.Writer writer) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		writer.write(new DataOutputStream(bytes));
		return bytes.toByteArray();
	}

	private static <K> Map<K, Progress> parsed(final byte[] bytes, final KeptFile.Reader<Map<K, Progress>> reader) {
		if (bytes == null) {
			return new HashMap<>();
		}
		try {
			return reader.read(new DataInputStream(new ByteArrayInputStream(bytes)));
		}
		catch (final IOException e) {
			// The store has read them before.
			throw new IllegalStateException(e);
		}
	}

	/** Puts what differs between the first two into the third. */
	private static <K> Map<K, Progress> merged(final Map<K, Progress> known, final Map<K, Progress> own,
			final Map<K, Progress> current) {
		for (final Map.Entry<K, Progress> entry : own.entrySet()) {
			final Progress before = known.get(entry.getKey());
			current.computeIfAbsent(entry.getKey(), key -> new Progress()).merge(before != null ? before : new Progress(),
					entry.getValue());
		}
		return current;
	}

	/** What could not be written into the folder of a profile that is renamed or deleted goes nowhere. */
	static void leaveFolder(final String folder) {
		STORE.forget(folder);
		CUSTOM_STORE.forget(folder);
	}

	/** Another player profile has its own progress. */
	static void forgetLoaded() {
		PROGRESS.clear();
		loaded = false;
		CUSTOM_PROGRESS.clear();
		customLoaded = false;
		STORE.writeLeftOver();
		CUSTOM_STORE.writeLeftOver();
	}

	public static void writeAllCustom(final DataOutputStream out) throws IOException {
		writeCustom(out, CUSTOM_PROGRESS);
	}

	private static void writeCustom(final DataOutputStream out, final Map<String, Progress> progress)
			throws IOException {
		out.writeInt(STORE_VERSION);
		out.writeInt(progress.size());
		for (final Map.Entry<String, Progress> entry : progress.entrySet()) {
			out.writeUTF(entry.getKey());
			entry.getValue().write(out);
		}
		out.writeInt(WON_MAPS_MARK);
		out.writeInt(progress.size());
		for (final Map.Entry<String, Progress> entry : progress.entrySet()) {
			out.writeUTF(entry.getKey());
			out.writeInt(entry.getValue().wonMaps.size());
			for (final Map.Entry<String, MapWin> won : entry.getValue().wonMaps.entrySet()) {
				out.writeUTF(won.getKey());
				out.writeInt(won.getValue().button);
				out.writeInt(won.getValue().difficulty);
			}
		}
	}

	public static void readAllCustom(final DataInputStream in) throws IOException {
		final Map<String, Progress> read = parseCustom(in);
		CUSTOM_PROGRESS.clear();
		CUSTOM_PROGRESS.putAll(read);
		customLoaded = true;
	}

	private static Map<String, Progress> parseCustom(final DataInputStream in) throws IOException {
		final int version = in.readInt();
		if ((version < 1) || (version > STORE_VERSION)) {
			throw new IOException("Unknown custom campaign progress version");
		}
		final Map<String, Progress> read = new HashMap<>();
		final int campaigns = in.readInt();
		for (int i = 0; i < campaigns; i++) {
			final String key = in.readUTF();
			final Progress progress = new Progress();
			progress.read(in, version);
			read.put(key, progress);
		}
		readWonMaps(in, read);
		return read;
	}

	private static void readWonMaps(final DataInputStream in, final Map<String, Progress> read) throws IOException {
		try {
			if (in.readInt() != WON_MAPS_MARK) {
				return;
			}
			final int campaigns = in.readInt();
			for (int i = 0; i < campaigns; i++) {
				final Progress progress = read.get(in.readUTF());
				final int maps = in.readInt();
				for (int k = 0; k < maps; k++) {
					final String map = in.readUTF();
					final MapWin won = new MapWin(in.readInt(), in.readInt());
					if (progress != null) {
						progress.wonMaps.put(map, won);
					}
				}
			}
		}
		catch (final EOFException e) {
			// A file written before the maps were kept, or by a build that drops them.
		}
	}

	/** The progress of one custom campaign as a profile's file of them holds it, read as {@link #readSnapshot}. */
	public static Snapshot readCustomSnapshot(final DataInputStream in, final String key) throws IOException {
		return new Snapshot(parseCustom(in).get(key));
	}

	/** The progress of every campaign a profile folder's file of them holds, by campaign key; empty without one. */
	public static Map<String, Snapshot> readCustomSnapshots(final File profileFolder) {
		CSaveStorage.finishSmallWrites();
		final Map<String, Snapshot> read = KeptFile.read(new File(profileFolder, CUSTOM_STORE_FILE),
				CCampaignProgress::readCustomSnapshots);
		return read != null ? read : Collections.emptyMap();
	}

	/** The progress of every campaign a profile's file of them holds, by campaign key, from one read of the file. */
	public static Map<String, Snapshot> readCustomSnapshots(final DataInputStream in) throws IOException {
		final Map<String, Snapshot> snapshots = new HashMap<>();
		for (final Map.Entry<String, Progress> entry : parseCustom(in).entrySet()) {
			snapshots.put(entry.getKey(), new Snapshot(entry.getValue()));
		}
		return snapshots;
	}

	public static void writeAll(final DataOutputStream out) throws IOException {
		writeLists(out, PROGRESS);
	}

	private static void writeLists(final DataOutputStream out, final Map<CampaignList, Progress> progress)
			throws IOException {
		out.writeInt(STORE_VERSION);
		out.writeInt(progress.size());
		for (final Map.Entry<CampaignList, Progress> entry : progress.entrySet()) {
			out.writeUTF(entry.getKey().name());
			entry.getValue().write(out);
		}
		out.writeInt(MENU_ORDER_MARK);
		out.writeInt(progress.size());
		for (final Map.Entry<CampaignList, Progress> entry : progress.entrySet()) {
			out.writeUTF(entry.getKey().name());
			out.writeInt(entry.getValue().lastMenuChoice);
		}
	}

	public static void readAll(final DataInputStream in) throws IOException {
		final Map<CampaignList, Progress> read = parse(in, campaignList);
		PROGRESS.clear();
		PROGRESS.putAll(read);
		loaded = true;
	}

	private static Map<CampaignList, Progress> parse(final DataInputStream in, final CampaignList olderFileList)
			throws IOException {
		final int version = in.readInt();
		if ((version < 1) || (version > STORE_VERSION)) {
			throw new IOException("Unknown campaign progress version");
		}
		final Map<CampaignList, Progress> read = new EnumMap<>(CampaignList.class);
		if (version < 3) {
			// Older files kept one progress, written with the campaign list this game data still has.
			final Progress progress = new Progress();
			progress.read(in, version);
			read.put(olderFileList, progress);
		}
		else {
			final int lists = in.readInt();
			for (int i = 0; i < lists; i++) {
				final String listName = in.readUTF();
				final Progress progress = new Progress();
				progress.read(in, version);
				try {
					read.put(CampaignList.valueOf(listName), progress);
				}
				catch (final IllegalArgumentException e) {
					// A list a later version knows about; this one cannot show it.
				}
			}
			readMenuOrder(in, read);
		}
		return read;
	}

	private static void readMenuOrder(final DataInputStream in, final Map<CampaignList, Progress> read)
			throws IOException {
		try {
			if (in.readInt() != MENU_ORDER_MARK) {
				return;
			}
			final int lists = in.readInt();
			for (int i = 0; i < lists; i++) {
				final String listName = in.readUTF();
				final int choice = in.readInt();
				try {
					final Progress progress = read.get(CampaignList.valueOf(listName));
					if (progress != null) {
						progress.lastMenuChoice = choice;
					}
				}
				catch (final IllegalArgumentException e) {
					// A list this version cannot show.
				}
			}
		}
		catch (final EOFException e) {
			// A file written before the order was kept, or by a build that drops it.
		}
	}

	/**
	 * The progress of one campaign list as a profile's file holds it, read without touching the progress the game is
	 * playing with (the launcher reads it beside the engine).
	 */
	public static final class Snapshot {
		private final Progress progress;
		/** Campaigns opened by hand ({@link CampaignUnlock}), by number: shown as played through, never saved here. */
		private final Set<Integer> unlocked;
		/** The maps of a custom campaign's missions as its file lists them now; null for the game's own campaigns. */
		private final List<String> maps;
		/** Only what was reached: a test build's "every mission open" does not count. */
		private final boolean reachedOnly;

		private Snapshot(final Progress progress) {
			this(progress, Collections.emptySet(), null);
		}

		private Snapshot(final Progress progress, final Set<Integer> unlocked, final List<String> maps) {
			this(progress, unlocked, maps, false);
		}

		private Snapshot(final Progress progress, final Set<Integer> unlocked, final List<String> maps,
				final boolean reachedOnly) {
			this.reachedOnly = reachedOnly;
			this.progress = progress != null ? progress : new Progress();
			this.unlocked = unlocked;
			this.maps = maps;
		}

		/**
		 * The same progress for a custom campaign whose missions play these maps: a newer version of its file may list
		 * them in another order, and a mission won stays won with its map.
		 */
		public Snapshot ofMaps(final List<String> missionMaps) {
			return new Snapshot(this.progress, this.unlocked, new ArrayList<>(missionMaps));
		}

		private MapWin wonMap(final int mission) {
			return (this.maps == null) || (mission < 0) || (mission >= this.maps.size()) ? null
					: this.progress.wonMaps.get(mapKey(this.maps.get(mission)));
		}

		/**
		 * Whether the win recorded for a button is told by its map, which now may be another button's. A map the campaign
		 * no longer has tells nothing: a new version may have renamed its files.
		 */
		private boolean isWonByMap(final int mission) {
			if (this.maps != null) {
				for (final Map.Entry<String, MapWin> won : this.progress.wonMaps.entrySet()) {
					if ((won.getValue().button == mission) && isListed(won.getKey())) {
						return true;
					}
				}
			}
			return false;
		}

		private boolean isListed(final String wonMap) {
			for (final String map : this.maps) {
				if (wonMap.equals(mapKey(map))) {
					return true;
				}
			}
			return false;
		}

		/** The same progress with these campaigns opened by hand; the progress itself is not touched. */
		public Snapshot unlocking(final Set<Integer> campaigns) {
			return new Snapshot(this.progress, new HashSet<>(campaigns), this.maps);
		}

		/** What the profile has reached, without the campaigns opened by hand or by a test build. */
		public Snapshot real() {
			return this.unlocked.isEmpty() && !allOpen() ? this
					: new Snapshot(this.progress, Collections.emptySet(), this.maps, true);
		}

		private boolean allOpen() {
			return allMissionsOpen && !this.reachedOnly;
		}

		public boolean isUnlocked(final int campaign) {
			return this.unlocked.contains(campaign);
		}

		public boolean isMissionAvailable(final int campaign, final int mission) {
			return allOpen() || this.unlocked.contains(campaign)
					|| this.progress.missions.contains(missionKey(campaign, mission));
		}

		public boolean isCampaignAvailable(final int campaign) {
			return allOpen() || this.unlocked.contains(campaign) || this.progress.campaigns.contains(campaign);
		}

		public int getMenuCampaignIndex() {
			return this.progress.menuCampaignIndex;
		}

		public boolean isOpeningCinematicAvailable(final int campaign) {
			return this.unlocked.contains(campaign) || this.progress.openingCinematics.contains(campaign);
		}

		/** A mission the player has won; scripts do not tell for every campaign's last mission. */
		public boolean isMissionWon(final int campaign, final int mission) {
			return (wonMap(mission) != null) || (!isWonByMap(mission)
					&& this.progress.wonMissions.contains(missionKey(campaign, mission)));
		}

		/** The ordinal of the hardest difficulty a mission was won on; -1 when none is recorded (older files). */
		public int getMissionWonDifficulty(final int campaign, final int mission) {
			final MapWin won = wonMap(mission);
			if (won != null) {
				return won.difficulty;
			}
			return isWonByMap(mission) ? -1
					: this.progress.wonDifficulties.getOrDefault(missionKey(campaign, mission), -1);
		}

		/** Scripts open a campaign's ending cinematic when its last mission is won. */
		public boolean isEndingCinematicAvailable(final int campaign) {
			return this.unlocked.contains(campaign) || this.progress.endingCinematics.contains(campaign);
		}

		public int getClassicMenuCampaignIndex() {
			return this.progress.classicMenuCampaignIndex;
		}

		/** A custom campaign's mission button a script has shown, by its place in the campaign's list. */
		public boolean isCustomCampaignButtonVisible(final int button) {
			return this.progress.customCampaignButtons.contains(button);
		}

		/**
		 * The campaign a combined campaign list opens on: the menu choice a mission made last, whichever of the two
		 * the mission's campaign makes. A file from before the order was kept has the expansion's choice, as it always
		 * had.
		 */
		public int getCombinedMenuCampaignIndex() {
			final Progress shown = this.progress;
			if ((shown.lastMenuChoice == MENU_CLASSIC) && (shown.classicMenuCampaignIndex >= 0)) {
				return shown.classicMenuCampaignIndex;
			}
			return shown.menuCampaignIndex >= 0 ? shown.menuCampaignIndex : shown.classicMenuCampaignIndex;
		}
	}

	/** What the playing profile has reached in the campaign list the game plays, as the menus read a file. */
	public static Snapshot currentSnapshot() {
		return new Snapshot(current());
	}

	/** An empty progress, as a new profile has. */
	public static Snapshot emptySnapshot() {
		return new Snapshot(null);
	}

	/** The progress a profile folder's file holds of the list; the start of a new profile without one. */
	public static Snapshot readSnapshot(final File profileFolder, final CampaignList list) {
		CSaveStorage.finishSmallWrites();
		final Snapshot read = KeptFile.read(new File(profileFolder, STORE_FILE), in -> readSnapshot(in, list));
		return read != null ? read : emptySnapshot();
	}

	public static Snapshot readSnapshot(final DataInputStream in, final CampaignList list) throws IOException {
		return new Snapshot(parse(in, list).get(list));
	}

	private static void writeMissions(final DataOutputStream out, final Set<Long> missions) throws IOException {
		out.writeInt(missions.size());
		for (final long mission : missions) {
			out.writeLong(mission);
		}
	}

	private static void readMissions(final DataInputStream in, final Set<Long> missions) throws IOException {
		final int count = in.readInt();
		for (int i = 0; i < count; i++) {
			missions.add(in.readLong());
		}
	}

	private static void writeFlags(final DataOutputStream out, final Set<Integer> flags) throws IOException {
		out.writeInt(flags.size());
		for (final int flag : flags) {
			out.writeInt(flag);
		}
	}

	private static void readFlags(final DataInputStream in, final Set<Integer> flags) throws IOException {
		flags.clear();
		final int count = in.readInt();
		for (int i = 0; i < count; i++) {
			flags.add(in.readInt());
		}
	}

	private static long missionKey(final int campaign, final int mission) {
		return (((long) campaign) << 32) | (mission & 0xFFFFFFFFL);
	}

	public static void setMissionAvailable(final int campaign, final int mission, final boolean available) {
		final Set<Long> missions = current().missions;
		if (available) {
			missions.add(missionKey(campaign, mission));
		}
		else {
			missions.remove(missionKey(campaign, mission));
		}
		save();
	}

	public static boolean isMissionAvailable(final int campaign, final int mission) {
		return allMissionsOpen || current().missions.contains(missionKey(campaign, mission));
	}

	/** The player won a campaign's mission, as the campaign screens mark it. */
	public static void setMissionWon(final int campaign, final int mission, final int difficulty) {
		final Progress progress = current();
		final long key = missionKey(campaign, mission);
		boolean changed = progress.wonMissions.add(key);
		if ((difficulty >= 0) && (difficulty > progress.wonDifficulties.getOrDefault(key, -1))) {
			progress.wonDifficulties.put(key, difficulty);
			changed = true;
		}
		if (changed) {
			save();
		}
	}

	/** The player won a mission of the custom campaign being played, by its button and the map it plays. */
	public static void setCustomMissionWon(final int campaign, final int mission, final String map,
			final int difficulty) {
		final Progress progress = current();
		final MapWin earlier = progress.wonMaps.get(mapKey(map));
		final long key = missionKey(campaign, mission);
		// A win from before the maps were kept is taken to be this map's.
		final int before = earlier != null ? earlier.difficulty
				: isButtonsWinUntold(progress, mission) ? progress.wonDifficulties.getOrDefault(key, -1) : -1;
		progress.wonMaps.put(mapKey(map), new MapWin(mission, Math.max(before, difficulty)));
		save();
		setMissionWon(campaign, mission, difficulty);
	}

	private static boolean isButtonsWinUntold(final Progress progress, final int button) {
		for (final MapWin won : progress.wonMaps.values()) {
			if (won.button == button) {
				return false;
			}
		}
		return true;
	}

	private static String mapKey(final String map) {
		return map.replace('/', '\\').toLowerCase(Locale.ROOT);
	}

	public static void setCampaignAvailable(final int campaign, final boolean available) {
		setFlag(current().campaigns, campaign, available);
		save();
	}

	public static boolean isCampaignAvailable(final int campaign) {
		return allMissionsOpen || current().campaigns.contains(campaign);
	}

	public static void setOpeningCinematicAvailable(final int campaign, final boolean available) {
		setFlag(current().openingCinematics, campaign, available);
		save();
	}

	public static void setEndingCinematicAvailable(final int campaign, final boolean available) {
		setFlag(current().endingCinematics, campaign, available);
		save();
	}

	private static void setFlag(final Set<Integer> flags, final int index, final boolean flag) {
		if (flag) {
			flags.add(index);
		}
		else {
			flags.remove(index);
		}
	}

	public static void setTutorialCleared(final boolean cleared) {
		current().tutorialCleared = cleared;
		save();
	}

	public static void setMenuCampaignIndex(final int campaignIndex) {
		final Progress progress = current();
		progress.menuCampaignIndex = campaignIndex;
		progress.lastMenuChoice = MENU_EXPANSION;
		save();
	}

	/**
	 * SetCampaignMenuRace: Reign of Chaos missions pick their campaign on the classic campaign screen by race; the
	 * expansion screen keeps its own choice (SetCampaignMenuRaceEx).
	 */
	public static void setClassicMenuCampaignIndex(final int campaignIndex) {
		final Progress progress = current();
		progress.classicMenuCampaignIndex = campaignIndex;
		progress.lastMenuChoice = MENU_CLASSIC;
		save();
	}

	/** The campaign difficulty the menu starts on, as an ordinal of the difficulties; -1 when scripts never set one. */
	public static int getDefaultDifficulty() {
		return current().defaultDifficulty;
	}

	public static void setDefaultDifficulty(final int difficulty) {
		current().defaultDifficulty = difficulty;
		save();
	}

	public static boolean isCustomCampaignButtonVisible(final int button) {
		return current().customCampaignButtons.contains(button);
	}

	public static void setCustomCampaignButtonVisible(final int button, final boolean visible) {
		setFlag(current().customCampaignButtons, button, visible);
		save();
	}
}
