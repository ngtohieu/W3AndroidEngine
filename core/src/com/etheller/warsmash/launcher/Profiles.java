package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/**
 * The single player profiles. Their names and the current one stay where the engine keeps them (its libGDX
 * preferences, read by PlayerProfileManager), so the engine's own menu sees the same list; what only the launcher
 * shows (portrait, creation time, a fixed id) is kept beside them in the launcher's preferences. A profile's saves,
 * campaign progress and statistics are in Save/&lt;profile&gt;, as the engine has them.
 */
public class Profiles {
	/** The libGDX preferences the engine keeps its profiles in. */
	public static final String ENGINE_PREFERENCES = "WarsmashWC3Engine";
	private static final String CURRENT_PROFILE = "CurrentProfile";
	private static final String PROFILE_COUNT = "ProfileCount";
	/** The profile the engine makes for itself when it finds none. */
	public static final String ENGINE_DEFAULT = "WorldEdit";
	public static final int MAX_NAME = 15;
	private static final String STATS_FILE = "stats";
	/** What the launcher keeps of a profile in its own preferences, by field. */
	static final String[] FIELDS = { "id", "portrait", "created", "used", "campaignmaps", "icon", "unseen", "icontier" };

	/** Why a typed name cannot be used. */
	public enum NameProblem {
		NONE, EMPTY, TAKEN, CHARACTERS
	}

	/** The launcher's choices among what the current profile has; another profile's save or mission is none of its. */
	private static final String[] CHOSEN = { LauncherKeys.KEY_SAVE, LauncherKeys.KEY_CAMPAIGN,
		LauncherKeys.KEY_CUSTOM_CAMPAIGN, LauncherKeys.KEY_MISSION };
	/** Held while a profile's folder moves or goes, and while a thread writes in one. */
	private static final Object FOLDERS = new Object();

	private final LauncherStore engine;
	private final LauncherStore launcher;
	private final File saves;
	/** Whether the engine's own profile has a folder, as last looked; null until then. */
	private volatile Boolean defaultUsed;
	/** The games the match log could not take, for a disk that was full. */
	private final List<Unlogged> unlogged = new ArrayList<>();
	/** The profiles whose folders are being renamed, and the names they are about to have. */
	private final Map<String, String> renaming = new LinkedHashMap<>();

	/** The profiles whose folders have their next name already while the list still has the old one. */
	private final Set<String> moved = ConcurrentHashMap.newKeySet();
	/** The deleted profiles whose files are still there. */
	private final Map<String, Going> going = new ConcurrentHashMap<>();

	/**
	 * @param engine   the engine's preferences, with its profile list
	 * @param launcher the launcher's preferences
	 * @param saves    the engine's Save folder, which has a folder per profile
	 */
	public Profiles(final LauncherStore engine, final LauncherStore launcher, final File saves) {
		this.engine = engine;
		this.launcher = launcher;
		this.saves = saves;
	}

	/** The hidden prefix of the folder a deleted profile's saves are kept in; a profile name never starts with a dot. */
	public static final String RETIRED_PREFIX = ".deleted-";
	/** What an earlier profile of a name deleted again is kept as; no name after the mark's prefix reads as this. */
	private static final String EARLIER_PREFIX = ".deleted.";

	/**
	 * Marks a profile as deleted where it cannot come back by itself: its folder of saves, if any, is renamed to a hidden
	 * one (nothing is erased), and an empty hidden folder stands for a profile that had none. Restoring a lost list
	 * skips marked profiles.
	 */
	public static boolean retire(final File saves, final String name) {
		final String safe = CSaveStorage.safeName(name);
		if (safe.isEmpty()) {
			return false;
		}
		final File from = new File(saves, safe);
		final File mark = new File(saves, RETIRED_PREFIX + safe);
		final File to = mark.exists() ? earlierFolder(saves, safe) : mark;
		if (from.isDirectory()) {
			return from.renameTo(to);
		}
		return to.mkdirs();
	}

	private static File earlierFolder(final File saves, final String safe) {
		int n = 2;
		while (new File(saves, EARLIER_PREFIX + n + "-" + safe).exists()) {
			n++;
		}
		return new File(saves, EARLIER_PREFIX + n + "-" + safe);
	}

	/** Whether the profile was deleted, so that a lost list must not bring it back. */
	public static boolean retired(final File saves, final String name) {
		final String safe = CSaveStorage.safeName(name);
		return !safe.isEmpty() && new File(saves, RETIRED_PREFIX + safe).exists();
	}

	/** The folder of a profile's saves and progress below the engine's Save folder. */
	public static File folder(final File saves, final String name) {
		final String safe = CSaveStorage.safeName(name);
		return new File(saves, safe.isEmpty() ? "Player" : safe);
	}

	public List<String> names() {
		return names(this.engine);
	}

	private static List<String> names(final LauncherStore engine) {
		final List<String> names = new ArrayList<>();
		// The disk's thread reads the list as well, which is several values of the store.
		synchronized (engine) {
			final int count = engine.getInt(PROFILE_COUNT, 0);
			for (int i = 0; i < count; i++) {
				final String name = engine.getString("Profile" + i + "_Name", null);
				if ((name != null) && !name.isEmpty()) {
					names.add(name);
				}
			}
		}
		return names;
	}

	/**
	 * Whether the player has a profile of their own. The one the engine makes for itself does not count while it
	 * holds nothing and the launcher never showed it.
	 */
	public boolean any() {
		final List<String> names = names();
		if (names.isEmpty()) {
			return false;
		}
		return (names.size() > 1) || !isPlaceholder(names.get(0));
	}

	private boolean isPlaceholder(final String name) {
		if (!ENGINE_DEFAULT.equals(name) || this.launcher.contains(key(name, "id"))) {
			return false;
		}
		final Boolean used = this.defaultUsed;
		return used != null ? !used : !folder(name).exists();
	}

	/** Looks whether the engine's own profile was played, which the list asks from then on; not on the interface thread. */
	public void look() {
		this.defaultUsed = folder(ENGINE_DEFAULT).exists();
	}

	/** The current profile, as the engine starts with it; the first of the list when that one is gone. */
	public String current() {
		return current(this.engine);
	}

	static String current(final LauncherStore engine) {
		final List<String> names = names(engine);
		final String current = engine.getString(CURRENT_PROFILE, ENGINE_DEFAULT);
		if (names.contains(current) || names.isEmpty()) {
			return current;
		}
		return names.get(0);
	}

	public void select(final String name) {
		final LauncherStore.Edit editor = this.launcher.edit();
		if (!name.equals(this.engine.getString(CURRENT_PROFILE, null))) {
			for (final String choice : CHOSEN) {
				editor.remove(choice);
			}
		}
		this.engine.edit().putString(CURRENT_PROFILE, name).commit();
		editor.putLong(key(name, "used"), System.currentTimeMillis()).apply();
		changed();
	}

	public NameProblem check(final String typed, final String renaming) {
		final String name = typed.trim();
		if (name.isEmpty()) {
			return NameProblem.EMPTY;
		}
		if ((name.length() > MAX_NAME) || !CSaveStorage.safeName(name).equals(name)) {
			return NameProblem.CHARACTERS;
		}
		for (final String next : this.renaming.values()) {
			if (name.equalsIgnoreCase(next)) {
				return NameProblem.TAKEN;
			}
		}
		for (final String other : names()) {
			if (!other.equals(renaming) && CSaveStorage.safeName(other).equalsIgnoreCase(name)) {
				return NameProblem.TAKEN;
			}
		}
		// A profile takes its folder along: one that is there already and in no list is not to be mixed with it.
		if ((renaming != null) && !CSaveStorage.safeName(renaming).equalsIgnoreCase(name) && folder(name).exists()) {
			return NameProblem.TAKEN;
		}
		return NameProblem.NONE;
	}

	/** A new profile; the engine's untouched placeholder gives way to the first one, which becomes current. */
	public void create(final String typed, final int portrait, final boolean current) {
		final String name = typed.trim();
		final List<String> names = names();
		boolean select = current;
		if ((names.size() == 1) && isPlaceholder(names.get(0))) {
			names.clear();
			select = true;
		}
		makeRoom(name);
		names.add(name);
		writeNames(names);
		final byte[] id = new byte[8];
		new SecureRandom().nextBytes(id);
		final StringBuilder hex = new StringBuilder();
		for (final byte b : id) {
			hex.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
		}
		final long now = System.currentTimeMillis();
		clearFields(name);
		unretire(name);
		this.launcher.edit().putString(key(name, "id"), hex.toString()).putInt(key(name, "portrait"), portrait)
				.putLong(key(name, "created"), now).apply();
		if (select) {
			select(name);
		}
		changed();
	}

	/** Renames the profile and its folder; the folder keeps its saves and progress under the new name. */
	public boolean rename(final String old, final String typed) {
		if (typed.trim().equals(old)) {
			return true;
		}
		if (!renameFolder(old, typed)) {
			return false;
		}
		renamed(old, typed);
		return true;
	}

	/** {@link #rename} away from the interface: the folder first, then what the list shows of it. */
	public void rename(final String old, final String typed, final DiskWork disk, final Consumer<Boolean> done) {
		final String next = this.renaming.get(old);
		if (next != null) {
			disk.then(() -> rename(names().contains(old) ? old : next, typed, disk, done));
			return;
		}
		if (typed.trim().equals(old)) {
			done.accept(true);
			return;
		}
		this.renaming.put(old, typed.trim());
		disk.run(() -> renameFolder(old, typed), moved -> {
			this.renaming.remove(old);
			final boolean made = Boolean.TRUE.equals(moved);
			if (made) {
				renamed(old, typed);
			}
			done.accept(made);
		});
	}

	private boolean renameFolder(final String old, final String typed) {
		final String name = typed.trim();
		synchronized (FOLDERS) {
			// A save still being written would make the old folder again and be lost to the profile.
			CSaveStorage.leaveProfile(old);
			final File from = folder(old);
			if (sharesFolder(old) || (from.exists() && !from.renameTo(folder(name)))) {
				LauncherLog.w("Unable to rename " + from);
				return false;
			}
			this.moved.add(old);
		}
		unretire(name);
		return true;
	}

	private void renamed(final String old, final String typed) {
		final String name = typed.trim();
		final List<String> names = names();
		names.set(names.indexOf(old), name);
		writeNames(names);
		this.moved.remove(old);
		clearFields(name);
		final LauncherStore.Edit editor = this.launcher.edit();
		for (final String field : FIELDS) {
			final String oldKey = key(old, field);
			if (!this.launcher.contains(oldKey)) {
				continue;
			}
			final Object value = this.launcher.get(oldKey);
			if (value instanceof String) {
				editor.putString(key(name, field), (String) value);
			}
			else if (value instanceof Integer) {
				editor.putInt(key(name, field), (Integer) value);
			}
			else if (value instanceof Long) {
				editor.putLong(key(name, field), (Long) value);
			}
			editor.remove(oldKey);
		}
		editor.apply();
		if (old.equals(this.engine.getString(CURRENT_PROFILE, null))) {
			this.engine.edit().putString(CURRENT_PROFILE, name).commit();
		}
		changed();
	}

	/** Deletes the profile with its saves, campaign progress and statistics; the last one cannot go. */
	public void delete(final String name) {
		if (forget(name)) {
			deleteFiles(name);
		}
	}

	/** {@link #delete} away from the interface: the list has the profile no more at once, its files go after. */
	public void delete(final String name, final DiskWork disk, final Runnable done) {
		final String next = this.renaming.get(name);
		if (next != null) {
			disk.then(() -> delete(names().contains(name) ? name : next, disk, done));
			return;
		}
		if (forget(name)) {
			final Going going = new Going(folder(name));
			this.going.put(keyOf(name), going);
			disk.run(() -> {
				deleteFiles(name, going);
				return null;
			}, nothing -> done.run());
		}
	}

	/** The files of a deleted profile that wait to go. */
	private static final class Going {
		private final File folder;
		/** Where they went for a new profile of the name. */
		private File aside;

		private Going(final File folder) {
			this.folder = folder;
		}
	}

	/** Names that differ only in case have one folder on most disks. */
	private static String keyOf(final String name) {
		return CSaveStorage.safeName(name).toLowerCase(Locale.ROOT);
	}

	private void deleteFiles(final String name, final Going going) {
		synchronized (FOLDERS) {
			final boolean still;
			synchronized (going) {
				still = this.going.remove(keyOf(name), going);
			}
			if (still) {
				deleteFiles(name);
			}
			else if (going.aside != null) {
				deleteTree(going.aside);
			}
		}
	}

	/** Before a profile is made: the files of a deleted one of the name that did not go yet are none of the new one's. */
	private void makeRoom(final String name) {
		final Going earlier = this.going.get(keyOf(name));
		if (earlier == null) {
			return;
		}
		synchronized (earlier) {
			if ((this.going.get(keyOf(name)) != earlier) || sharesFolder(name)) {
				return;
			}
			if (earlier.folder.exists()) {
				final File aside = earlierFolder(this.saves, CSaveStorage.safeName(name));
				if (!earlier.folder.renameTo(aside)) {
					LauncherLog.w("Unable to put " + earlier.folder + " aside");
					return;
				}
				earlier.aside = aside;
			}
			this.going.remove(keyOf(name));
		}
	}

	private void deleteFiles(final String name) {
		synchronized (FOLDERS) {
			CSaveStorage.leaveProfile(name);
			if (sharesFolder(name)) {
				return;
			}
			deleteTree(folder(name));
			retire(this.saves, name);
			if (names().contains(name)) {
				// Made anew before the files of the earlier one were gone.
				unretire(name);
			}
		}
	}

	private boolean forget(final String name) {
		final boolean current = name.equals(current());
		final List<String> names = names();
		if ((names.size() <= 1) || !names.remove(name)) {
			return false;
		}
		writeNames(names);
		clearFields(name);
		if (current) {
			select(names.get(0));
		}
		changed();
		return true;
	}

	/**
	 * Whether another profile of the list keeps its files in the same folder: the engine's own menu lets two names
	 * through that differ only in case or in letters a file name cannot have.
	 */
	private boolean sharesFolder(final String name) {
		for (final String other : names()) {
			if (!other.equals(name) && folder(other).exists() && sameFile(folder(other), folder(name))) {
				return true;
			}
		}
		return false;
	}

	private static boolean sameFile(final File a, final File b) {
		try {
			return b.exists() && Files.isSameFile(a.toPath(), b.toPath());
		}
		catch (final IOException e) {
			return a.equals(b);
		}
	}

	/** What the launcher kept of an earlier profile of the name is not the new one's. */
	private void clearFields(final String name) {
		final LauncherStore.Edit editor = this.launcher.edit();
		for (final String field : FIELDS) {
			editor.remove(key(name, field));
		}
		editor.apply();
	}

	/** A name in use again is no deleted profile's; the mark is an empty folder, one that keeps saves stays. */
	private void unretire(final String name) {
		new File(this.saves, RETIRED_PREFIX + CSaveStorage.safeName(name)).delete();
	}

	/**
	 * Writes the progress of a profile as it is now, by whoever runs the returned task; nothing when the profile was
	 * renamed or deleted since, whose folder would come back with this one file.
	 */
	public Runnable progressWriter(final String name, final ProfileProgress progress) {
		final Runnable write = progress.writerTo(new File(folder(name), ProfileProgress.FILE));
		return () -> whileListed(name, write);
	}

	void whileListed(final String name, final Runnable write) {
		synchronized (FOLDERS) {
			final boolean moved = this.moved.contains(name);
			final List<String> names = names();
			// The engine's own profile is in no list before its menu made one.
			if (!moved && (names.isEmpty() || names.contains(name))) {
				write.run();
			}
		}
	}

	public int portrait(final String name) {
		return this.launcher.getInt(key(name, "portrait"), 0);
	}

	public void setPortrait(final String name, final int portrait) {
		this.launcher.edit().putInt(key(name, "portrait"), portrait).apply();
		changed();
	}

	/** The key of the player icon the profile chose (see {@link PlayerIcons}), or an empty text before it chose one. */
	public String icon(final String name) {
		return this.launcher.getString(key(name, "icon"), "");
	}

	public void setIcon(final String name, final String icon) {
		this.launcher.edit().putString(key(name, "icon"), icon).apply();
		changed();
	}

	/** How many achievements the profile has not looked at yet, as the last reading of its progress found; 0 when unknown. */
	public int unseen(final String name) {
		return this.launcher.getInt(key(name, "unseen"), 0);
	}

	public void setUnseen(final String name, final int count) {
		if (unseen(name) != count) {
			this.launcher.edit().putInt(key(name, "unseen"), count).apply();
		}
	}

	/** The tier of the icon a profile without a chosen one shows, as the last reading of its progress found; 0 when unknown. */
	public int iconTier(final String name) {
		return this.launcher.getInt(key(name, "icontier"), 0);
	}

	public void setIconTier(final String name, final int tier) {
		if (iconTier(name) != tier) {
			this.launcher.edit().putInt(key(name, "icontier"), tier).apply();
		}
	}

	/** The version of the campaign maps the profile plays, as {@link LaunchContract#EXTRA_CAMPAIGN_MAPS} names it. */
	public String campaignMaps(final String name) {
		return this.launcher.getString(campaignMapsKey(name), DEFAULT_CAMPAIGN_MAPS);
	}

	/** What a profile plays the campaigns in until it chooses. */
	public static final String DEFAULT_CAMPAIGN_MAPS = LaunchRequest.CAMPAIGN_MAPS_REFORGED;

	/** The launcher preferences' key of a profile's campaign map version, which the engine's own menu reads too. */
	public static String campaignMapsKey(final String name) {
		return key(name, "campaignmaps");
	}

	public void setCampaignMaps(final String name, final String maps) {
		this.launcher.edit().putString(key(name, "campaignmaps"), maps).apply();
		changed();
	}

	/** When the profile was made; 0 for a profile the engine's menu made. */
	public long created(final String name) {
		return this.launcher.getLong(key(name, "created"), 0);
	}

	public File folder(final String name) {
		return folder(this.saves, name);
	}

	public int savedGames(final String name) {
		final File[] files = folder(name).listFiles();
		int count = 0;
		if (files != null) {
			for (final File file : files) {
				if (file.getName().toLowerCase(Locale.ROOT).endsWith(CSaveStorage.SAVE_EXTENSION)) {
					count++;
				}
			}
		}
		return count;
	}

	/** A finished game of the profile for its statistics: the race is the lobby's race index (0 random). */
	public void record(final String name, final String result, final int race) {
		final File file = new File(folder(name), STATS_FILE);
		final String line = System.currentTimeMillis() + "\t" + result + "\t" + race + "\n";
		try {
			file.getParentFile().mkdirs();
			Files.write(file.toPath(), line.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE,
					StandardOpenOption.APPEND);
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to record the game in the statistics", e);
		}
	}

	/**
	 * Whether a game's result has a place in the match log: it reached the game and was not a replay. A game of no
	 * campaign continued from a save counts as the custom game it was started as.
	 */
	public static boolean logs(final GameResult result) {
		return !((result == null) || (result.profile == null) || result.profile.isEmpty() || result.failed()
				|| (result.result == null) || "exit".equals(result.result) || "crash".equals(result.result)
				|| (LaunchRequest.SOURCE_LOAD.equals(result.source) && !continuedCustomGame(result))
				|| LaunchRequest.SOURCE_REPLAY.equals(result.source));
	}

	private static boolean continuedCustomGame(final GameResult result) {
		return GameResult.KIND_MELEE.equals(result.kind) || GameResult.KIND_CUSTOM.equals(result.kind);
	}

	/**
	 * A game that is over, for everything the profile keeps of its games.
	 *
	 * @param lobbyRace the race chosen in the lobby the launcher started last, 0 for a random one
	 * @param campaigns see {@link #recordMatch(GameResult, int, CampaignCatalog)}
	 * @return false when the match log could not be written
	 */
	public boolean recordGame(final GameResult result, final int lobbyRace, final CampaignCatalog campaigns) {
		if (!logs(result)) {
			return true;
		}
		final boolean lan = LaunchRequest.SOURCE_LAN.equals(result.source);
		if (!lan && !LaunchRequest.SOURCE_CUSTOM.equals(result.source)) {
			return recordMatch(result, result.race, campaigns);
		}
		// A LAN game counts too; a random race is counted as the race it drew.
		final int played = (result.race > 0) && (result.race < CustomGame.RACES.length) ? result.race : lan ? 0 : lobbyRace;
		if (!lan && !result.saveLoaded) {
			// The Random series of the achievements counts the lobby's choice, not the race the game drew.
			result.chosenRace = lobbyRace;
		}
		// The match log first: its first game takes over the older statistics, which must not hold this game yet.
		final boolean logged = recordMatch(result, played, campaigns);
		if (logged && !result.cheat) {
			// The older statistics, which an older launcher reads, count no game after a cheat.
			record(result.profile, result.result, played);
		}
		return logged;
	}

	/** {@link #recordMatch(GameResult, int, CampaignCatalog)} with the mission's key as the engine told it. */
	public boolean recordMatch(final GameResult result, final int race) {
		return recordMatch(result, race, null);
	}

	/**
	 * A game that reached the game, of any source, for the profile's match log; one that did not start, or that
	 * closed the program, has no place there. The race is the lobby's race index, a random one as it was drawn.
	 *
	 * @param campaigns the campaigns that name a mission of the game's campaigns by its key, or null to log the key as the
	 *                  engine told it (it is made again when the log is read)
	 * @return false when the log could not be written; the game is tried again with the next one then
	 */
	public boolean recordMatch(final GameResult result, final int race, final CampaignCatalog campaigns) {
		if (!logs(result)) {
			return true;
		}
		final MatchLog.Match match = matchOf(result, race, campaigns);
		synchronized (this.unlogged) {
			this.unlogged.add(new Unlogged(folder(result.profile), match));
			this.unlogged.removeIf(game -> new MatchLog(game.folder).append(game.match));
			return this.unlogged.stream().noneMatch(game -> game.match == match);
		}
	}

	private static final class Unlogged {
		private final File folder;
		private final MatchLog.Match match;

		private Unlogged(final File folder, final MatchLog.Match match) {
			this.folder = folder;
			this.match = match;
		}
	}

	/** The log's row of a game that {@link #logs}. */
	static MatchLog.Match matchOf(final GameResult result, final int race, final CampaignCatalog campaigns) {
		final MatchLog.Match match = MatchLog.Match.of(result, race,
				result.finished > 0 ? result.finished : System.currentTimeMillis());
		if (LaunchRequest.SOURCE_LOAD.equals(result.source)) {
			match.source = LaunchRequest.SOURCE_CUSTOM;
		}
		if (LaunchRequest.SOURCE_CAMPAIGN.equals(result.source)) {
			match.mapKey = CampaignKeys.canonical(campaigns, match.mapKey, result.campaign);
		}
		return match;
	}

	/** The profile's games, oldest first. */
	public List<MatchLog.Match> matches(final String name) {
		return new MatchLog(folder(name)).read();
	}

	/** The profile's games as its progress counts them, oldest first; see {@link ProfileGame#of}. */
	public List<ProfileGame> games(final String name, final CampaignCatalog campaigns) {
		return ProfileGame.of(matches(name), campaigns);
	}

	/** Games and wins per race index (0 random to 4 night elf) of the custom and LAN games played. */
	public int[][] statistics(final String name, final int races) {
		final int[][] counts = new int[races][2];
		final File file = new File(folder(name), STATS_FILE);
		if (!file.isFile()) {
			return counts;
		}
		try {
			for (final String line : MatchLog.lines(file)) {
				final String[] parts = line.split("\t");
				if (parts.length < 3) {
					continue;
				}
				final int race;
				try {
					race = Integer.parseInt(parts[2]);
				}
				catch (final NumberFormatException e) {
					// a damaged line
					continue;
				}
				if ((race < 0) || (race >= races)) {
					continue;
				}
				counts[race][0]++;
				if ("victory".equals(parts[1])) {
					counts[race][1]++;
				}
			}
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Unable to read the statistics", e);
		}
		return counts;
	}

	/** After every change to the list or to what the launcher keeps of a profile; the platform may copy it elsewhere. */
	protected void changed() {
	}

	LauncherStore engineStore() {
		return this.engine;
	}

	LauncherStore launcherStore() {
		return this.launcher;
	}

	void writeNames(final List<String> names) {
		final int old = this.engine.getInt(PROFILE_COUNT, 0);
		final LauncherStore.Edit editor = this.engine.edit();
		for (int i = 0; i < Math.max(old, names.size()); i++) {
			if (i < names.size()) {
				editor.putString("Profile" + i + "_Name", names.get(i));
			}
			else {
				editor.remove("Profile" + i + "_Name");
			}
		}
		editor.putInt(PROFILE_COUNT, names.size());
		synchronized (this.engine) {
			editor.commit();
		}
	}

	static String key(final String name, final String field) {
		return "profile." + field + "." + name;
	}

	private static void deleteTree(final File file) {
		final File[] children = file.listFiles();
		if (children != null) {
			for (final File child : children) {
				deleteTree(child);
			}
		}
		if (file.exists() && !file.delete()) {
			LauncherLog.w("Unable to delete " + file);
		}
	}
}
