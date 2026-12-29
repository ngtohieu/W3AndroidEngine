package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.MapsFolderDataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.HiddenFiles;
import com.etheller.warsmash.util.StoredName;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.MapListContainer;

import net.warsmash.util.FileReplace;

/**
 * The player's own content folder. Its Maps folder is read as part of the game data, so the maps in it are listed with
 * the game's own and need no copying; the other folders are for the campaigns, replays and saves the player keeps
 * there. The folder is named by the engine configuration's CustomContent section; without it nothing changes.
 */
public final class CustomContent {
	public static final String SECTION = "CustomContent";
	public static final String KEY_FOLDER = "Folder";
	/** The type of the data source that offers the folder's Maps folder, in the engine configuration. */
	public static final String SOURCE_TYPE = "Maps";
	/** The folders made inside the content folder: melee maps, other maps (subfolders allowed), campaigns, replays, saves. */
	public static final String[] FOLDERS = { "Maps/Melee", "Maps/Custom", "Campaigns", "Replays", "Saves" };
	/** Where an imported map is put. */
	public static final String IMPORT_FOLDER = "Maps/Custom";
	/** Where maps downloaded from the map sites are kept: a folder of its own in the custom maps. */
	public static final String DOWNLOAD_FOLDER = "Maps/Custom/Downloaded";
	/** Names that Windows takes for a device whatever follows the first dot. */
	private static final Pattern DEVICE = Pattern.compile("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])\\s*(\\..*)?");
	private static final int MAX_NAME = 120;
	private static final int MAX_NAME_BYTES = 255;

	/** Why a map was not imported. */
	public enum Problem {
		/** The folder cannot be written to. */
		NO_FOLDER("game_import_no_folder", "game_import_no_folder"),
		/** The file is not named like a map (.w3x or .w3m). */
		NOT_A_MAP_NAME("game_import_not_map", "campaign_import_unreadable"),
		/** The file is not a map archive, or it is damaged. */
		UNREADABLE("game_import_unreadable", "campaign_import_unreadable"),
		/** The archive has no map information. */
		NO_INFORMATION("game_import_no_information", "campaign_import_no_missions"),
		/** The file could not be copied. */
		IO("game_import_failed", "game_import_failed"),
		/** The folder's storage has less free space than the file needs; the launchers add how much. */
		NO_SPACE("game_import_failed", "game_import_failed");

		/** The names of the launcher's texts for a map and for a campaign; both take the file's name. */
		public final String mapText;
		public final String campaignText;

		Problem(final String mapText, final String campaignText) {
			this.mapText = mapText;
			this.campaignText = campaignText;
		}
	}

	public static final class ImportException extends IOException {
		private static final long serialVersionUID = 1L;
		public final Problem problem;
		/** For NO_SPACE: the bytes the file needs (0 when not known) and the bytes free. */
		public final long needed;
		public final long free;

		ImportException(final Problem problem, final Throwable cause) {
			this(problem, cause, 0, 0);
		}

		ImportException(final Problem problem, final Throwable cause, final long needed, final long free) {
			super(problem.toString(), cause);
			this.problem = problem;
			this.needed = needed;
			this.free = free;
		}
	}

	private CustomContent() {
	}

	/** The folder the configuration names, or null when it names none. */
	public static File folder(final DataTable ini) {
		final Element section = ini == null ? null : ini.get(SECTION);
		return section == null ? null : parse(section.getField(KEY_FOLDER));
	}

	/** A configuration value as a folder: quotes around the path are left off, an empty value is no folder. */
	public static File parse(final String value) {
		if (value == null) {
			return null;
		}
		String path = value.trim();
		if ((path.length() > 1) && path.startsWith("\"") && path.endsWith("\"")) {
			path = path.substring(1, path.length() - 1).trim();
		}
		return path.isEmpty() ? null : new File(path);
	}

	/**
	 * Makes the folders of the structure that are missing, without making the content folder itself.
	 *
	 * @return whether the structure is all there
	 */
	public static boolean ensureStructure(final File root) {
		if ((root == null) || !root.isDirectory()) {
			return false;
		}
		boolean all = true;
		for (final String folder : FOLDERS) {
			final File made = new File(root, folder);
			all &= made.isDirectory() || made.mkdirs() || made.isDirectory();
		}
		return all;
	}

	/**
	 * How many numbers of the data sources of a configuration are to be looked at: one more than the highest NN
	 * of a field (TypeNN, PathNN, PrefixesNN) with a value, as numbers may be left out. The element's size counts its
	 * fields, so it is no source count: more than there are, or fewer when many numbers are left out.
	 */
	public static int sourceCount(final Element sources) {
		int count = 0;
		for (final String field : sources.keySet()) {
			final int name = field.length() - 2;
			if ((name > 0) && !isDigit(field.charAt(name - 1)) && isDigit(field.charAt(name))
					&& isDigit(field.charAt(name + 1)) && !sources.getField(field).isEmpty()) {
				count = Math.max(count, Integer.parseInt(field.substring(name)) + 1);
			}
		}
		return count;
	}

	private static boolean isDigit(final char c) {
		return (c >= '0') && (c <= '9');
	}

	/**
	 * The game data sources of a configuration as a cache key: type and path of each, without the player's maps source
	 * and without the empty slots.
	 */
	public static String gameSourcesKey(final Element sources) {
		final StringBuilder key = new StringBuilder();
		final int count = sourceCount(sources);
		for (int i = 0; i < count; i++) {
			final String id = String.format(Locale.ROOT, "%02d", i);
			final String type = sources.getField("Type" + id);
			if (type.isEmpty() || SOURCE_TYPE.equals(type)) {
				continue;
			}
			key.append('|').append(type).append(':').append(sources.getField("Path" + id));
		}
		return key.toString();
	}

	/**
	 * Adds the content folder's maps to the data sources of a configuration just read, after the game data: the
	 * custom game list and the games read them like the game's own maps. A folder that is gone adds nothing.
	 */
	public static void apply(final DataTable ini) {
		final File root = folder(ini);
		final Element sources = ini.get("DataSources");
		if ((root == null) || (sources == null) || !root.isDirectory()) {
			return;
		}
		ensureStructure(root);
		final int count = sourceCount(sources);
		for (int i = 0; i < count; i++) {
			if (SOURCE_TYPE.equals(sources.getField(String.format(Locale.ROOT, "Type%02d", i)))) {
				return;
			}
		}
		final String id = String.format(Locale.ROOT, "%02d", count);
		sources.setField("Type" + id, SOURCE_TYPE);
		sources.setField("Path" + id, root.getAbsolutePath());
		sources.setField("Count", Integer.toString(count + 1));
	}

	/**
	 * Makes a content folder the one a running game uses, in the configuration as it was read and in the data sources
	 * built from it: the folder's Maps folder is read again at once, so nothing waits for a restart. The folder's
	 * structure is made first; a folder that cannot be used changes nothing.
	 *
	 * @param ini the configuration in memory, which later menus and restarts are built from
	 * @param data the game data of the running menu, or null when only the configuration is to change
	 * @param folder the folder, or null for no folder
	 * @return whether the folder was taken
	 */
	public static boolean use(final DataTable ini, final DataSource data, final File folder) {
		if ((folder != null) && (!folder.isDirectory() || !ensureStructure(folder))) {
			return false;
		}
		Element section = ini.get(SECTION);
		if (section == null) {
			section = new Element(SECTION, ini);
			ini.put(SECTION, section);
		}
		section.setField(KEY_FOLDER, folder == null ? "" : folder.getAbsolutePath());
		final Element sources = ini.get("DataSources");
		if (sources != null) {
			final int count = sourceCount(sources);
			int found = -1;
			for (int i = 0; i < count; i++) {
				if (SOURCE_TYPE.equals(sources.getField(String.format(Locale.ROOT, "Type%02d", i)))) {
					found = i;
				}
			}
			if (found >= 0) {
				final String id = String.format(Locale.ROOT, "%02d", found);
				sources.setField("Type" + id, folder == null ? "" : SOURCE_TYPE);
				sources.setField("Path" + id, folder == null ? "" : folder.getAbsolutePath());
			}
			else if (folder != null) {
				final String id = String.format(Locale.ROOT, "%02d", count);
				sources.setField("Type" + id, SOURCE_TYPE);
				sources.setField("Path" + id, folder.getAbsolutePath());
				sources.setField("Count", Integer.toString(count + 1));
			}
		}
		if (data != null) {
			attach(data, folder);
		}
		return true;
	}

	/**
	 * Points the maps source of the game data at a folder, or at none, and makes the data forget which source had
	 * which file. A game data without a maps source gets one when there is a folder.
	 */
	static void attach(final DataSource data, final File folder) {
		if (data instanceof SharedDataSource) {
			((SharedDataSource) data).attach(folder);
			return;
		}
		final Path path = folder == null ? null : folder.toPath();
		if (!repoint(data, path) && (path != null)) {
			final CompoundDataSource base = baseOf(data);
			if (base != null) {
				base.addSource(new MapsFolderDataSource(path));
			}
		}
		forget(data);
	}

	private static boolean repoint(final DataSource data, final Path path) {
		if (data instanceof MapsFolderDataSource) {
			((MapsFolderDataSource) data).setFolder(path);
			return true;
		}
		boolean found = false;
		if (data instanceof CompoundDataSource) {
			for (final DataSource source : ((CompoundDataSource) data).getSources()) {
				found |= repoint(source, path);
			}
		}
		return found;
	}

	private static void forget(final DataSource data) {
		if (data instanceof CompoundDataSource) {
			for (final DataSource source : ((CompoundDataSource) data).getSources()) {
				forget(source);
			}
			((CompoundDataSource) data).sourcesChanged();
		}
	}

	/** The source the configured sources were put together in: the last of a data made with prefixes, else the data. */
	private static CompoundDataSource baseOf(final DataSource data) {
		if (!(data instanceof CompoundDataSource)) {
			return null;
		}
		final List<DataSource> sources = ((CompoundDataSource) data).getSources();
		final DataSource last = sources.isEmpty() ? null : sources.get(sources.size() - 1);
		return last instanceof CompoundDataSource ? (CompoundDataSource) last : (CompoundDataSource) data;
	}

	/** The file name a picked file is kept under: its name without folders, or null when it is not named like a map. */
	public static String mapFileName(final String displayName) {
		if (displayName == null) {
			return null;
		}
		final String name = safeName(displayName);
		final String lower = name.toLowerCase(Locale.ROOT);
		if (((name.length() - 4) < 1) || !fitsFileSystem(name) || !(lower.endsWith(".w3x") || lower.endsWith(".w3m"))
				|| name.startsWith(".")) {
			return null;
		}
		return name;
	}

	/**
	 * The last part of a path as a name every file system of the engine takes: what Windows and a phone's shared
	 * storage refuse in a name, and half of a letter that takes two, becomes an underscore, and a name that Windows
	 * keeps for a device ("aux.w3x") gets one before it.
	 */
	static String safeName(final String path) {
		final String given = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
		final StringBuilder safe = new StringBuilder();
		for (int i = 0; i < given.length(); i++) {
			final char c = given.charAt(i);
			if (Character.isHighSurrogate(c) && ((i + 1) < given.length())
					&& Character.isLowSurrogate(given.charAt(i + 1))) {
				safe.append(c).append(given.charAt(++i));
			}
			else {
				safe.append((c < ' ') || (c == 0x7F) || Character.isSurrogate(c) || ("<>:\"|?*".indexOf(c) >= 0) ? '_'
						: c);
			}
		}
		final String name = safe.toString().trim();
		return DEVICE.matcher(name).matches() ? "_" + name : name;
	}

	/** Whether a file can have the name: 120 letters are a legal name, and in Asian writing more bytes than a name has. */
	static boolean fitsFileSystem(final String name) {
		return (name.length() <= MAX_NAME) && (name.getBytes(StandardCharsets.UTF_8).length <= MAX_NAME_BYTES);
	}

	/** Free space a copy of unknown size is expected to leave; with less, a failed copy is told as lack of space. */
	static final long MIN_FREE_UNKNOWN = 1L << 20;

	/** Whether a file of the size (negative when not known) fits in the free bytes; an unknown size always does. */
	public static boolean fits(final long size, final long free) {
		return (size < 0) || (free >= size);
	}

	/** The file a map of the picked name is kept as in the folder, or null when the name is not a map's. */
	public static File importedFile(final File root, final String displayName) {
		final String name = mapFileName(displayName);
		if ((name == null) || (root == null)) {
			return null;
		}
		final File folder = new File(root, IMPORT_FOLDER);
		return new File(folder, StoredName.of(folder, name));
	}

	/** The path the custom games list knows an imported map by; its file can be spelled in other case than the picked one. */
	public static String gamePath(final File imported) {
		return "Maps\\Custom\\" + imported.getName();
	}

	/** Whether importing the picked name would replace a map already in the folder. */
	public static boolean wouldReplace(final File root, final String displayName) {
		// A map that is kept unpacked is a folder.
		final File file = importedFile(root, displayName);
		return (file != null) && file.exists();
	}

	/** Opens a picked file, each time from its start. */
	public interface Source {
		InputStream open() throws IOException;
	}

	/**
	 * The path the custom games list knows a map of the content folder by that is the picked file: the one an import
	 * would replace, else the first of another name. Null without one, and for a picked name the import then asks about
	 * or refuses. The picked file is only read when a map of its size is there.
	 *
	 * @param size the size of the picked file, negative when not known
	 */
	public static String sameMap(final File root, final String displayName, final Source picked, final long size)
			throws IOException {
		final File own = importedFile(root, displayName);
		if (own == null) {
			return null;
		}
		final List<File> maps = new ArrayList<>();
		addMaps(new File(root, "Maps"), maps);
		maps.removeIf(map -> ((size >= 0) && (map.length() != size))
				|| !MapListContainer.isListedMap(pathOf(root, map)));
		if (maps.isEmpty()) {
			return null;
		}
		maps.sort(Comparator.comparing((File map) -> !map.equals(own)).thenComparing(Comparator.naturalOrder()));
		final byte[] content;
		try {
			content = digest(picked.open());
		}
		catch (final RuntimeException e) {
			// The app the file was picked from answers with whatever it threw: a sign-in or a right that is gone.
			throw new IOException("The picked file cannot be read", e);
		}
		for (final File map : maps) {
			if (Arrays.equals(content, digest(Files.newInputStream(map.toPath())))) {
				return pathOf(root, map);
			}
		}
		return null;
	}

	private static String pathOf(final File root, final File map) {
		return root.toPath().relativize(map.toPath()).toString().replace(File.separatorChar, '\\');
	}

	private static void addMaps(final File folder, final List<File> maps) {
		final File[] files = folder.listFiles();
		if (files != null) {
			for (final File file : files) {
				if (file.isFile() && (mapFileName(file.getName()) != null)) {
					maps.add(file);
				}
				else if (!HiddenFiles.isHidden(file.getName())) {
					addMaps(file, maps);
				}
			}
		}
	}

	private static byte[] digest(final InputStream opened) throws IOException {
		final MessageDigest digest;
		try (InputStream in = opened) {
			digest = MessageDigest.getInstance("SHA-256");
			final byte[] buffer = new byte[1 << 16];
			for (int read = in.read(buffer); read >= 0; read = in.read(buffer)) {
				digest.update(buffer, 0, read);
			}
		}
		catch (final NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		return digest.digest();
	}

	public static File importMap(final File root, final String displayName, final InputStream in)
			throws ImportException {
		return importMap(root, displayName, in, -1);
	}

	/**
	 * Copies a map into the content folder's Maps/Custom after checking it can be read as a map; a file that fails
	 * the check is not kept. A map of the same name is replaced. The source is closed once it is copied, before the
	 * copy is checked and put in place.
	 *
	 * @param displayName the name of the picked file
	 * @param size the size of the picked file, negative when not known
	 * @return the map's file in the folder
	 */
	public static File importMap(final File root, final String displayName, final InputStream in, final long size)
			throws ImportException {
		return importMap(root, IMPORT_FOLDER, displayName, in, size);
	}

	/** Like {@link #importMap(File, String, InputStream, long)}, into another folder of the content folder. */
	public static File importMap(final File root, final String into, final String displayName, final InputStream in,
			final long size) throws ImportException {
		final String picked = mapFileName(displayName);
		if (picked == null) {
			throw new ImportException(Problem.NOT_A_MAP_NAME, null);
		}
		if (!ensureStructure(root)) {
			throw new ImportException(Problem.NO_FOLDER, null);
		}
		final File folder = new File(root, into);
		if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) {
			throw new ImportException(Problem.NO_FOLDER, null);
		}
		// The map that the question before it named (wouldReplace), also where the disk tells names by their case.
		final String name = StoredName.of(folder, picked);
		final long free = folder.getUsableSpace();
		if (!fits(size, free)) {
			throw new ImportException(Problem.NO_SPACE, null, size, free);
		}
		// Not named like a map until it is checked, so that a list made meanwhile never offers half a file.
		final File partial = AtomicFileWrite.temporary(new File(folder, name), ".part");
		AtomicFileWrite.sweep(new File(folder, name), ".part");
		try {
			MapDownloads.restoreAside(new File(folder, name));
			try (InputStream source = in) {
				Files.copy(source, partial.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			check(partial);
			final File map = new File(folder, name);
			putInPlace(partial, map);
			return map;
		}
		catch (final ImportException e) {
			partial.delete();
			throw e;
		}
		catch (final IOException | RuntimeException e) {
			final ImportException failure = failure(e, partial, size);
			partial.delete();
			throw failure;
		}
	}

	/** Puts a checked copy in the place of the file of its name, which is there until the copy is. */
	static void putInPlace(final File partial, final File file) throws IOException {
		if (file.isDirectory()) {
			// A file cannot be moved over the folder of a map that is kept unpacked.
			final File before = MapDownloads.setAside(file);
			try {
				FileReplace.replace(partial, file);
			}
			finally {
				MapDownloads.dropOrRestore(before, file);
			}
			return;
		}
		if (file.exists()) {
			// It may be the player's only one, so the copy is on the disk before it goes.
			try (FileChannel copy = FileChannel.open(partial.toPath(), StandardOpenOption.WRITE)) {
				copy.force(true);
			}
		}
		AtomicFileWrite.replace(partial, file);
	}

	/** Why a copy ended: the storage is full, also when there was room for a file of the size before, or it failed. */
	static ImportException failure(final Exception e, final File partial, final long size) {
		final long left = partial.getAbsoluteFile().getParentFile().getUsableSpace();
		if (left < (size < 0 ? MIN_FREE_UNKNOWN : size - partial.length())) {
			return new ImportException(Problem.NO_SPACE, e, Math.max(0, size), left + partial.length());
		}
		return new ImportException(Problem.IO, e);
	}

	/** The maps put into the content folder's Maps/Custom by importing, the files directly in it named like maps. */
	public static List<File> importedMaps(final File root) {
		final List<File> maps = new ArrayList<>();
		final File[] files = root == null ? null : new File(root, IMPORT_FOLDER).listFiles();
		if (files != null) {
			for (final File file : files) {
				if (file.isFile() && (mapFileName(file.getName()) != null)) {
					maps.add(file);
				}
			}
		}
		return maps;
	}

	/**
	 * The file of a listed map that was put into the content folder by importing or downloading, or null for every other
	 * map: one of the game data, or of another folder of the player's.
	 */
	public static File importedMap(final File root, final String gamePath) {
		if (root == null) {
			return null;
		}
		for (final String folder : new String[] { DOWNLOAD_FOLDER, IMPORT_FOLDER }) {
			final String listed = folder.replace('/', '\\') + '\\';
			if (gamePath.regionMatches(true, 0, listed, 0, listed.length())) {
				final String name = gamePath.substring(listed.length());
				if (name.equals(mapFileName(name))) {
					final File file = new File(new File(root, folder), name);
					// a downloaded map can be kept unpacked, as a folder
					if (file.isFile() || (folder.equals(DOWNLOAD_FOLDER) && file.isDirectory())) {
						return file;
					}
				}
			}
		}
		return null;
	}

	/** Deletes a map that {@link #importedMap} named, whether it is a file or a folder. */
	public static boolean deleteMap(final File map) {
		if (map.isDirectory()) {
			DataPackage.deleteTree(map);
			return !map.exists();
		}
		return map.delete();
	}

	/**
	 * Deletes the imported maps of the content folder; nothing else in it is touched.
	 *
	 * @return how many maps were deleted
	 */
	public static int deleteImportedMaps(final File root) {
		int deleted = 0;
		for (final File map : importedMaps(root)) {
			if (map.delete()) {
				deleted++;
			}
		}
		return deleted;
	}

	/** Opens the file as the custom game list would and reads its information. */
	static void check(final File file) throws ImportException {
		final War3Map map;
		try {
			map = new War3Map(new CompoundDataSource(Collections.emptyList()), file);
		}
		catch (final RuntimeException e) {
			throw new ImportException(Problem.UNREADABLE, e);
		}
		try {
			final War3MapW3i info = map.readMapInformation();
			if (info.getPlayers().isEmpty()) {
				throw new ImportException(Problem.NO_INFORMATION, null);
			}
		}
		catch (final IOException | RuntimeException e) {
			throw new ImportException(Problem.NO_INFORMATION, e);
		}
		finally {
			try {
				map.close();
			}
			catch (final IOException e) {
				LauncherLog.w("Unable to close " + file, e);
			}
		}
	}
}
