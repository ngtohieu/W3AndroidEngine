package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderSignature;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapObjectData;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.ManyFiles;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.MapListContainer;

/**
 * The custom game list kept on disk between runs. The launcher and the engine's own menu keep and read the same
 * file, so a map is opened only once for both. The list is used while the map files are the same, by name, size and
 * time, and made again when a map was added, replaced or removed.
 */
public final class MapListCache {
	// 2: test maps are no longer listed, so lists kept by format 1 are made again.
	// 3: the header also holds a fingerprint of the map files, so added, removed and changed maps are noticed.
	// 4: maps that cannot be read in the player's own folders are kept with their reason.
	// 5: every map also holds the issue that keeps it from being played.
	// 6: a map whose script calls functions the game data lacks is held back too; the campaigns' maps are left out.
	// 7: every map also holds the size and time of its file, so only added or changed maps are opened again.
	// 8: the zones of a campaign hub (OrcX01_02) are left out too, so lists that still hold them are made again.
	// 9: map information without a player is no map, a name that cannot be read is the file's: lists that hold such
	// entries are made again.
	// 10: a map whose information is cleared but that has a script is listed: lists that left it out are made again.
	// 11: a map without a terrain file is held back too.
	// 12: a map whose name is only its file's has the title of its loading screen.
	// 13: a name of nothing but invisible characters is the file's too.
	private static final int FORMAT = 13;
	/** The files of a map kept unpacked that its place in the list is read from. */
	private static final String[] UNPACKED_FILES = { "war3map.w3i", "war3map.j", "war3map.lua" };
	private static final String SKIPPED = "!";
	/** Stands for the header of a list made while the map files changed: it is used in part only. */
	private static final String CHANGING = "changing";
	/** Starts the second line of a kept list, which says what the list was made for. */
	private static final String IDENTITY = "=";

	/** Where the launcher and the engine keep the list; set by the platform before either reads it. */
	private static volatile File shared;

	/** Why a map of the player's own folders is not in the list. */
	public enum Problem {
		/** The file is not a map archive, or it is damaged. */
		UNREADABLE,
		/** The archive has no map information. */
		NO_INFORMATION
	}

	/** A map of the player's own folders that was left out of the list, and why. */
	public static final class Skipped {
		public final String path;
		public final Problem problem;

		Skipped(final String path, final Problem problem) {
			this.path = path;
			this.problem = problem;
		}
	}

	/** The maps of the list in their order, and the ones left out with a reason. */
	public static final class Listing {
		public final List<GameCatalog.MapEntry> maps;
		public final List<Skipped> skipped;
		/** What each map's file looked like when it was read, by path; a map without one is always read again. */
		final Map<String, String> stamps;
		/** False when the map files changed while they were read: the list is right for the next opening only in part. */
		boolean settled = true;

		Listing(final List<GameCatalog.MapEntry> maps, final List<Skipped> skipped) {
			this(maps, skipped, new HashMap<>());
		}

		Listing(final List<GameCatalog.MapEntry> maps, final List<Skipped> skipped, final Map<String, String> stamps) {
			this.maps = maps;
			this.skipped = skipped;
			this.stamps = stamps;
		}
	}

	private MapListCache() {
	}

	public static void setShared(final File file) {
		shared = file;
	}

	/** The file the launcher and the engine share, or null when the platform did not name one. */
	public static File shared() {
		return shared;
	}

	/**
	 * The list for the game data, read from the file while it is for the same data and map files, else made by
	 * opening the maps and kept again.
	 */
	public static Listing load(final File file, final DataTable ini, final DataSource data) {
		final String header = header(GameCatalog.dataKey(ini), ini);
		GameLanguage.useInGame(ini);
		Listing listing = read(file, header);
		if (listing == null) {
			listing = refresh(file, header, GameCatalog.dataKey(ini), ini, data);
		}
		return listing;
	}

	/**
	 * Makes the list again after the map files changed: a map whose file is as it was when the kept list was made is
	 * not opened, only the maps added or replaced are. The list is kept again, unless the storage of a folder is taken
	 * out: its maps need not be opened once more when it is back.
	 */
	public static Listing refresh(final File file, final String header, final String dataKey, final DataTable ini,
			final DataSource data) {
		final String identity = identity(dataKey, ini);
		final Listing kept = previous(file, identity);
		final Listing listing = scan(data, kept, archiveStamp(ini));
		listing.settled = header.equals(header(dataKey, ini));
		if ((kept == null) || listing.stamps.keySet().containsAll(kept.stamps.keySet()) || !isFolderGone(ini)) {
			// Files that changed meanwhile can be back as the header has them; each map's own stamp tells of it.
			write(file, listing.settled ? header : CHANGING, identity, listing);
		}
		return listing;
	}

	/** Whether a folder the maps are read from is not there. */
	private static boolean isFolderGone(final DataTable ini) {
		final Element sources = ini.get("DataSources");
		final int count = sources == null ? 0 : CustomContent.sourceCount(sources);
		for (int i = 0; i < count; i++) {
			final String id = String.format(Locale.ROOT, "%02d", i);
			final String path = sources.getField("Path" + id);
			final String type = sources.getField("Type" + id);
			if ((path == null) || path.isEmpty()) {
				continue;
			}
			final File folder = CustomContent.SOURCE_TYPE.equals(type) ? new File(path, "Maps")
					: "Folder".equals(type) ? new File(path) : null;
			if ((folder != null) && !folder.isDirectory()) {
				return true;
			}
		}
		return false;
	}

	/** What a kept list must have been made for to be used in part: the format, the data sources and the language. */
	static String identity(final String dataKey, final DataTable ini) {
		return FORMAT + "|" + dataKey + "|" + GameLanguage.effective(ini);
	}

	static String header(final String dataKey, final DataTable ini) {
		// The titles are read in the game's language, so a list kept for another language is made again.
		final String language = GameLanguage.mapFolder(GameLanguage.effective(ini)) == null ? ""
				: "|" + GameLanguage.effective(ini);
		return FORMAT + "|" + dataKey + "|" + fingerprint(ini) + language;
	}

	/**
	 * Tells when the maps of the game data may have changed without opening the data: the map files of the folder
	 * sources and the files the other sources are kept in, by name, size and time. Folder times are left out: a language or graphics pack
	 * changes them without touching any map, and an added, removed or renamed map shows in the file names.
	 */
	static String fingerprint(final DataTable ini) {
		final Element sources = ini.get("DataSources");
		final StringBuilder facts = new StringBuilder();
		final int count = sources == null ? 0 : CustomContent.sourceCount(sources);
		for (int i = 0; i < count; i++) {
			final String id = String.format(Locale.ROOT, "%02d", i);
			final String path = sources.getField("Path" + id);
			if ((path == null) || path.isEmpty()) {
				continue;
			}
			final File root = new File(path);
			final String type = sources.getField("Type" + id);
			facts.append('#').append(i).append('\n');
			if ("Folder".equals(type)) {
				addMapFacts(facts, root, "", 0, false);
			}
			else if (CustomContent.SOURCE_TYPE.equals(type)) {
				addMapFacts(facts, new File(root, "Maps"), "/Maps", 1, true);
			}
			else {
				addArchiveFacts(facts, root);
			}
		}
		return checksum(facts);
	}

	private static String checksum(final StringBuilder facts) {
		final CRC32 crc = new CRC32();
		crc.update(facts.toString().getBytes(StandardCharsets.UTF_8));
		return Long.toHexString(crc.getValue()) + "-" + facts.length();
	}

	private static void addArchiveFacts(final StringBuilder facts, final File root) {
		// A directory's own time changes with any file added beside the maps, so only a file source counts.
		final ManyFiles.Facts found = ManyFiles.Facts.of(root);
		if (found.isFile) {
			addFileFacts(facts, found, "");
		}
		// A CASC storage is updated through its build information.
		addFileFacts(facts, ManyFiles.Facts.of(new File(root, ".build.info")), ".build.info");
	}

	/**
	 * Tells when the game data other than the map folders changed: a map is read again then, since what its script
	 * calls is checked against that data.
	 */
	static String archiveStamp(final DataTable ini) {
		final Element sources = ini.get("DataSources");
		final StringBuilder facts = new StringBuilder();
		final int count = sources == null ? 0 : CustomContent.sourceCount(sources);
		for (int i = 0; i < count; i++) {
			final String id = String.format(Locale.ROOT, "%02d", i);
			final String path = sources.getField("Path" + id);
			final String type = sources.getField("Type" + id);
			if ((path == null) || path.isEmpty() || "Folder".equals(type) || CustomContent.SOURCE_TYPE.equals(type)) {
				continue;
			}
			facts.append('#').append(i).append('\n');
			addArchiveFacts(facts, new File(path));
		}
		return checksum(facts);
	}

	private static void addFileFacts(final StringBuilder facts, final ManyFiles.Facts file, final String name) {
		facts.append(name).append('\t').append(file.length).append('\t').append(file.modified).append('\n');
	}

	/**
	 * A folder source can hold maps in its root, in the folder of a game data layer and below Maps at any depth;
	 * nothing else is looked into, since the data folders hold tens of thousands of files. As in the listing of the
	 * data, a folder that is only a link to another one is left out: it may lead back to a folder it lies in.
	 */
	private static void addMapFacts(final StringBuilder facts, final File folder, final String name, final int depth,
			final boolean inMaps) {
		final File[] children = folder.listFiles();
		if (children == null) {
			return;
		}
		Arrays.sort(children);
		for (final ManyFiles.Facts found : ManyFiles.look(Arrays.asList(children))) {
			final File child = found.file;
			final String childName = name + "/" + child.getName();
			if (found.isDirectory) {
				if (isMapName(child.getName())) {
					addUnpackedFacts(facts, child, childName);
				}
				final boolean maps = child.getName().equalsIgnoreCase("Maps");
				if ((inMaps || maps || (depth == 0)) && !Files.isSymbolicLink(child.toPath())) {
					addMapFacts(facts, child, childName, depth + 1, inMaps || maps);
				}
			}
			else if (isMapName(child.getName())) {
				addFileFacts(facts, found, childName);
			}
		}
	}

	private static boolean isMapName(final String name) {
		final String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".w3x") || lower.endsWith(".w3m");
	}

	/** A map kept as a folder of its files; the folder's own time tells nothing of a file written over. */
	private static void addUnpackedFacts(final StringBuilder facts, final File folder, final String name) {
		facts.append(name).append('\n');
		final File[] children = folder.listFiles();
		if (children == null) {
			return;
		}
		Arrays.sort(children);
		for (final File child : children) {
			for (final String file : UNPACKED_FILES) {
				if (file.equalsIgnoreCase(child.getName())) {
					final ManyFiles.Facts found = ManyFiles.Facts.of(child);
					if (found.isFile) {
						addFileFacts(facts, found, name + "/" + child.getName());
					}
				}
			}
		}
	}

	static Listing read(final File file, final String header) {
		return read(file, header, false);
	}

	/** The kept list made for what the header says, or, with the line of what it was made for, for the same data. */
	private static Listing read(final File file, final String expected, final boolean byIdentity) {
		if ((file == null) || !file.isFile()) {
			return null;
		}
		try {
			final List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
			final boolean hasIdentity = (lines.size() > 1) && lines.get(1).startsWith(IDENTITY);
			if (lines.isEmpty() || (byIdentity ? !(hasIdentity && lines.get(1).equals(IDENTITY + expected))
					: !lines.get(0).equals(expected))) {
				return null;
			}
			final List<GameCatalog.MapEntry> entries = new ArrayList<>();
			final List<Skipped> skipped = new ArrayList<>();
			final Map<String, String> stamps = new HashMap<>();
			for (int i = hasIdentity ? 2 : 1; i < lines.size(); i++) {
				final String[] parts = lines.get(i).split("\t", -1);
				if (((parts.length == 3) || (parts.length == 4)) && SKIPPED.equals(parts[0])) {
					skipped.add(new Skipped(parts[1], Problem.valueOf(parts[2])));
					if (parts.length == 4) {
						stamps.put(parts[1], parts[3]);
					}
				}
				else if ((parts.length == 5) || (parts.length == 6)) {
					entries.add(new GameCatalog.MapEntry(parts[0], Integer.parseInt(parts[1]), parts[2],
							"1".equals(parts[3]), MapIssue.valueOf(parts[4])));
					if (parts.length == 6) {
						stamps.put(parts[0], parts[5]);
					}
				}
			}
			return new Listing(entries, skipped, stamps);
		}
		catch (final IOException | RuntimeException e) {
			return null;
		}
	}

	static Listing previous(final File file, final String identity) {
		return read(file, identity, true);
	}

	static void write(final File file, final String header, final Listing listing) {
		write(file, header, null, listing);
	}

	static void write(final File file, final String header, final String identity, final Listing listing) {
		if (file == null) {
			return;
		}
		final StringBuilder text = new StringBuilder().append(header).append('\n');
		if (identity != null) {
			text.append(IDENTITY).append(identity).append('\n');
		}
		for (final GameCatalog.MapEntry entry : listing.maps) {
			// A name with a tab or a line end in it cannot be kept in lines; such a list is made anew at every start.
			if (!FolderSignature.plain(entry.path)) {
				return;
			}
			text.append(entry.path).append('\t').append(entry.players).append('\t')
					.append(entry.name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')).append('\t')
					.append(entry.melee ? '1' : '0').append('\t').append(entry.issue.name());
			appendStamp(text, listing, entry.path);
		}
		for (final Skipped skip : listing.skipped) {
			if (!FolderSignature.plain(skip.path)) {
				return;
			}
			text.append(SKIPPED).append('\t').append(skip.path).append('\t').append(skip.problem.name());
			appendStamp(text, listing, skip.path);
		}
		// Written beside the file first, since the launcher and a game can write the list at the same time.
		try {
			file.getAbsoluteFile().getParentFile().mkdirs();
			AtomicFileWrite.sweep(file, ".tmp");
			AtomicFileWrite.write(file, text.toString().getBytes(StandardCharsets.UTF_8));
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to keep the map list", e);
		}
	}

	private static void appendStamp(final StringBuilder text, final Listing listing, final String path) {
		final String stamp = listing.stamps.get(path);
		if (stamp != null) {
			text.append('\t').append(stamp);
		}
		text.append('\n');
	}

	/** Whether a map lies in the folders of the player's own content, whose unreadable maps are reported. */
	static boolean isOwnMap(final String path) {
		final String lower = path.replace('/', '\\').toLowerCase(Locale.ROOT);
		return lower.startsWith("maps\\custom\\") || lower.startsWith("maps\\melee\\");
	}

	/** Opens the maps of the data as the engine's list does, ordered by players, then by name. */
	static Listing scan(final DataSource data) {
		return scan(data, null, "");
	}

	/**
	 * As {@link #scan(DataSource)}, but a map whose file is as {@code kept} found it is taken from there and not
	 * opened. A map is opened only to read its information, from its file and not from a copy in memory, and closed.
	 */
	static Listing scan(final DataSource data, final Listing kept, final String archiveStamp) {
		final List<GameCatalog.MapEntry> entries = new ArrayList<>();
		final List<Skipped> skipped = new ArrayList<>();
		final Map<String, String> stamps = new HashMap<>();
		final Map<String, GameCatalog.MapEntry> keptEntries = new HashMap<>();
		final Map<String, Skipped> keptSkipped = new HashMap<>();
		if (kept != null) {
			for (final GameCatalog.MapEntry entry : kept.maps) {
				keptEntries.put(entry.path, entry);
			}
			for (final Skipped skip : kept.skipped) {
				keptSkipped.put(skip.path, skip);
			}
		}
		final List<String> listed = new ArrayList<>();
		final Map<String, String> seen = new HashMap<>();
		final Set<File> sameNames = new HashSet<>();
		final Set<String> campaignMaps = DataContentCheck.campaignMapFiles(data);
		for (final String path : MapListContainer.listedMaps(data)) {
			if (campaignMaps.contains(path.replace('/', '\\').toLowerCase(Locale.ROOT))
					|| DataContentCheck.isCampaignZone(campaignMaps, path)) {
				continue;
			}
			// Several data sources can list the same file, also spelled with other case or separators.
			final String first = seen.putIfAbsent(path.replace('\\', '/').toLowerCase(Locale.ROOT), path);
			if (first != null) {
				// Two files of a disk that tells names by their case are two maps.
				final File file = data.fileOnDisk(path);
				sameNames.add(data.fileOnDisk(first));
				if ((file == null) || !sameNames.add(file)) {
					continue;
				}
			}
			listed.add(path);
		}
		final List<String> found = ManyFiles.look(listed, path -> stampOf(data, path, archiveStamp));
		// Each at its place in the data's list, so that maps of one name keep their order whichever of them is read.
		final Object[] shown = new Object[listed.size()];
		final List<Integer> unread = new ArrayList<>();
		for (int i = 0; i < shown.length; i++) {
			final String path = listed.get(i);
			final String stamp = found.get(i);
			stamps.put(path, stamp);
			if ((kept != null) && stamp.equals(kept.stamps.get(path))) {
				shown[i] = keptEntries.get(path);
				if (shown[i] == null) {
					shown[i] = keptSkipped.get(path);
				}
			}
			if (shown[i] == null) {
				unread.add(i);
			}
		}
		final List<Object> read = ManyFiles.read(unread, i -> readMap(data, listed.get(i)));
		for (int i = 0; i < read.size(); i++) {
			shown[unread.get(i)] = read.get(i);
		}
		for (final Object map : shown) {
			if (map instanceof GameCatalog.MapEntry) {
				entries.add((GameCatalog.MapEntry) map);
			}
			else if (map != null) {
				skipped.add((Skipped) map);
			}
		}
		Collections.sort(entries, (a, b) -> a.players == b.players ? a.name.compareTo(b.name)
				: Integer.compare(a.players, b.players));
		Collections.sort(skipped, (a, b) -> a.path.compareToIgnoreCase(b.path));
		return new Listing(entries, skipped, stamps);
	}

	/**
	 * Opens a map for its place in the list: a {@link GameCatalog.MapEntry}, a {@link Skipped} for one of the player's
	 * own that cannot be read, or null for any other and for a file that was deleted since the maps were listed.
	 */
	private static Object readMap(final DataSource data, final String path) {
		Problem problem = Problem.UNREADABLE;
		War3Map map = null;
		try {
			map = new War3Map(data, path, true);
			problem = Problem.NO_INFORMATION;
			final War3MapW3i info = map.readMapInformation();
			if (!MapNames.isMap(map, info)) {
				throw new IOException("The map information names no player and there is no script");
			}
			final WTS wts = Warcraft3MapObjectData.loadWTS(map);
			return new GameCatalog.MapEntry(path, info.getPlayers().size(), MapNames.nameOf(info, wts, path),
					info.hasFlag(War3MapW3iFlags.MELEE_MAP), MapIssue.of(map, data));
		}
		catch (final IOException | RuntimeException e) {
			// The engine's list leaves out a map it cannot read, too.
			LauncherLog.w("Skipping map with unreadable info: " + path, e);
			final File file = data.fileOnDisk(path);
			return isOwnMap(path) && ((file == null) || file.exists()) ? new Skipped(path, problem) : null;
		}
		finally {
			closeQuietly(map);
		}
	}

	/** What the map's file looks like now; a map that is not a file of its own is as the data other than folders is. */
	private static String stampOf(final DataSource data, final String path, final String archiveStamp) {
		final File file = data.fileOnDisk(path);
		final ManyFiles.Facts found = file == null ? null : ManyFiles.Facts.of(file);
		final String own = (found != null) && found.isFile ? found.length + ":" + found.modified
				: unpackedStamp(data, path);
		return own + "@" + archiveStamp;
	}

	/**
	 * What the file of a map named by a replay looks like now, or null when it is no single file whose size and time
	 * tell a change (a map kept as a folder, or none at all).
	 */
	static String fileStamp(final DataSource data, final String path, final String archiveStamp) {
		File file = MapFiles.isAbsolute(path) ? null : data.fileOnDisk(path);
		if ((file == null) && (MapFiles.isAbsolute(path) || !data.has(path))) {
			file = MapFiles.find(path);
			if (file == null) {
				return null;
			}
		}
		if (file == null) {
			return "-@" + archiveStamp;
		}
		final ManyFiles.Facts found = ManyFiles.Facts.of(file);
		return found.isFile ? file.getPath() + "|" + found.length + ":" + found.modified : null;
	}

	/** The same of the files of a map kept as a folder; "-" when they are no files of their own either. */
	private static String unpackedStamp(final DataSource data, final String path) {
		final StringBuilder stamp = new StringBuilder();
		for (final String name : UNPACKED_FILES) {
			final File file = data.fileOnDisk(path + "\\" + name);
			final ManyFiles.Facts found = file == null ? null : ManyFiles.Facts.of(file);
			if ((found != null) && found.isFile) {
				stamp.append(name).append(':').append(found.length).append(':').append(found.modified).append(';');
			}
		}
		return stamp.length() == 0 ? "-" : stamp.toString();
	}

	private static void closeQuietly(final War3Map map) {
		if (map != null) {
			try {
				map.close();
			}
			catch (final IOException | RuntimeException e) {
				LauncherLog.w("Unable to close a map of the list", e);
			}
		}
	}
}
