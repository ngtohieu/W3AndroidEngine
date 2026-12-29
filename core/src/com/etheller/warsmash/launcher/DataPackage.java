package com.etheller.warsmash.launcher;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipException;

import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.ProgramLock;
import com.etheller.warsmash.util.StoredName;

/**
 * A game data package as the data packer hands it out: a zip of an extracted game data folder with the packer's marker
 * file, which says the tool, the game version and how many files the package holds. Importing unpacks it next to the
 * target folder, checks every file against the zip's checksums and the count against the marker, and only then puts
 * it in place of the target, so a cancelled or failed import leaves the old data as it was.
 * <p>
 * The packer hands a graphics set (the DE or HD package) out as a zip of its own, without a marker, whose files all lie
 * in the package folders. Such a zip is added to Classic data already in the target rather than replacing it, and the
 * graphics sets of the target are kept when a newer Classic package replaces it.
 * <p>
 * A language pack has a marker of its own and all its files in one "_locales/xx.w3mod" folder. It is added to the
 * Classic data like a graphics set, and the "_locales" folder of the target is kept like the sets are.
 */
public final class DataPackage implements Closeable {
	/** The packer's marker file, the last file it writes into a folder it made. */
	public static final String MARKER = "w3-datapacker.txt";
	/** The marker of a language pack, whose files all lie in one "_locales/xx.w3mod" folder. */
	public static final String LANGUAGE_MARKER = "w3-datapacker-language.txt";
	/** The folder of the language layers inside the Classic data. */
	private static final String LOCALES = "_locales";
	private static final Pattern LANGUAGE_FOLDER = Pattern.compile("(?i)_locales/([a-z]{4})\\.w3mod/.+");
	/** The folders of the graphics sets inside the Classic data, as the engine reads them. */
	private static final String[] SET_FOLDERS = { LayeredDataSource.DE_PACKAGE, LayeredDataSource.HD_PACKAGE };
	/** The packer puts this into the folder of the set a set zip is made for, and only there. */
	private static final String NOMEDIA = ".nomedia";
	/** Kept free beside the unpacked files, for the engine's own files and the system. */
	public static final long SPARE_BYTES = 64L << 20;
	private static final int BUFFER = 1 << 16;
	/** What an import has beside the target: the package as it is unpacked. */
	private static final String UNPACKING = ".import-unpacking";
	private static final String NOTE = ".import-note";
	/** The data a new package replaces, whose graphics sets and languages go into the new one. */
	private static final String OLD = ".import-old";
	/** The same in older builds; also a name players give, so what has it is never removed. */
	private static final String OLDER_OLD = ".old";
	/** The data a new package replaces, of which nothing is kept. */
	private static final String REPLACED = ".import-replaced";
	/** The files of a graphics set or language pack that is going into the target; there while it is not whole. */
	private static final String MERGING = ".import-merging";
	/** The files such a set replaced. */
	private static final String UNDO = ".import-undo";
	/** Left over and being removed. */
	private static final String REMOVING = ".import-removing-";
	/** The packer's file in a build of the player's own game that can be continued. */
	private static final String BUILD_PLAN = ".w3-build-plan";

	public enum Problem {
		/** Not a zip, or a damaged one. */
		NOT_ZIP,
		/** A zip without the packer's marker. */
		NO_MARKER,
		/** The marker counts other files than the zip holds: a package that was cut short. */
		INCOMPLETE,
		/** A file would land outside the folder. */
		UNSAFE_PATH,
		/** A file uses a compression this reader does not have. */
		UNSUPPORTED,
		NO_SPACE,
		/** A file does not match the zip's checksum. */
		DAMAGED,
		/** The unpacked folder is not game data. */
		NO_GAME_DATA,
		/** A graphics set, and the target has no Classic data to add it to. */
		NO_CLASSIC,
		/** A language pack, and the target has no Classic data to add it to. */
		NO_CLASSIC_LANGUAGE,
		/** A graphics set or language pack, and the Classic folder in use cannot be written to. */
		NOT_WRITABLE,
		/** A file could not be read or written. */
		IO,
		CANCELLED
	}

	/** Why an import stopped, with the file or the sizes it is about. */
	public static final class ImportException extends IOException {
		private static final long serialVersionUID = 1L;
		public final Problem problem;
		/** The file concerned, or empty. */
		public final String file;

		public ImportException(final Problem problem, final String file, final Throwable cause) {
			super(problem + (file.isEmpty() ? "" : ": " + file), cause);
			this.problem = problem;
			this.file = file;
		}

		public ImportException(final Problem problem, final String file) {
			this(problem, file, null);
		}
	}

	/** Called while unpacking, from the unpacking thread. */
	public interface Progress {
		void update(long bytes, long totalBytes, int files, int totalFiles);
	}

	private final ZipFile zip;
	/** A folder the whole package lies in ("w3-data-classic/"), or empty. */
	private final String root;
	private final List<ZipArchiveEntry> files = new ArrayList<>();
	/** Null for a graphics set. */
	private final ZipArchiveEntry marker;
	/** The package folder of the graphics set this zip holds ("_de.w3mod"); null for a Classic package. */
	public final String graphicsSet;
	/** The code of the language a language pack holds ("esES"); empty for the other kinds. */
	public final String language;
	/** Bytes of the unpacked files. */
	public final long totalBytes;
	public final String tool;
	public final String gameVersion;
	public final String profile;
	public final String locale;
	/** The version to show: the manifest's, or for a package that names none the one the game's version history ends at. */
	public final String shownVersion;

	/**
	 * A summary line without the parts that came out empty, as the version of a package that names none does.
	 */
	public static String withoutEmptyParts(final String summary) {
		return summary.replace(" ·  · ", " · ");
	}

	private String notesVersion() {
		String best = "";
		for (final ZipArchiveEntry entry : this.files) {
			final String name = entry.getName().replace('\\', '/').substring(this.root.length());
			if (PatchNotesVersion.isNotes(name)) {
				try (java.io.InputStream in = this.zip.getInputStream(entry)) {
					best = PatchNotesVersion.newest(in, best);
				}
				catch (final IOException e) {
					// A history that cannot be read says nothing; the version stays unknown.
				}
			}
		}
		return PatchNotesVersion.shown(best);
	}

	private DataPackage(final ZipFile zip) throws IOException {
		this.zip = zip;
		ZipArchiveEntry found = null;
		boolean languageMarker = false;
		final List<ZipArchiveEntry> all = Collections.list(zip.getEntriesInPhysicalOrder());
		for (final ZipArchiveEntry entry : all) {
			final String name = entry.getName().replace('\\', '/');
			final String lower = name.toLowerCase(Locale.ROOT);
			final boolean isLanguage = lower.endsWith(LANGUAGE_MARKER);
			if (!entry.isDirectory() && (lower.endsWith(MARKER) || isLanguage)
					&& (name.indexOf('/') == name.lastIndexOf('/'))
					&& ((found == null) || (name.length() < found.getName().length()))) {
				found = entry;
				languageMarker = isLanguage;
			}
		}
		if (found == null) {
			this.marker = null;
			this.root = setRoot(all);
			this.graphicsSet = setFolder(all, this.root);
			this.language = "";
		}
		else {
			this.marker = found;
			this.graphicsSet = null;
			final String markerName = found.getName().replace('\\', '/');
			this.root = markerName.substring(0,
					markerName.length() - (languageMarker ? LANGUAGE_MARKER : MARKER).length());
			if (!this.root.isEmpty() && !this.root.endsWith("/")) {
				throw new ImportException(Problem.NO_MARKER, "");
			}
			this.language = languageMarker ? languageCode(all, this.root, markerName) : "";
		}
		long bytes = 0;
		final Set<String> names = new HashSet<>();
		for (final ZipArchiveEntry entry : all) {
			final String name = entry.getName().replace('\\', '/');
			if (entry.isDirectory()) {
				continue;
			}
			if (!name.startsWith(this.root) || !isSafe(name.substring(this.root.length()))) {
				throw new ImportException(Problem.UNSAFE_PATH, name);
			}
			if (!names.add(name)) {
				// One of the two would be lost, and nothing tells which is meant.
				throw new ImportException(Problem.DAMAGED, name);
			}
			if (!zip.canReadEntryData(entry)) {
				throw new ImportException(Problem.UNSUPPORTED, name);
			}
			this.files.add(entry);
			bytes += Math.max(0, entry.getSize());
		}
		this.totalBytes = bytes;
		if (found == null) {
			this.tool = "";
			this.gameVersion = "";
			this.profile = "";
			this.locale = "";
			this.shownVersion = "";
			return;
		}
		final List<String> lines = new ArrayList<>();
		try (BufferedReader reader = new BufferedReader(
				new InputStreamReader(zip.getInputStream(found), StandardCharsets.UTF_8))) {
			for (String line = reader.readLine(); line != null; line = reader.readLine()) {
				lines.add(line);
			}
		}
		this.tool = field(lines, "tool");
		this.gameVersion = field(lines, "gameVersion");
		this.profile = field(lines, "profile");
		this.locale = field(lines, "locale");
		this.shownVersion = PatchNotesVersion.isUnknown(this.gameVersion) ? notesVersion() : this.gameVersion;
		if (this.tool.isEmpty() || (!this.language.isEmpty() && !this.locale.isEmpty()
				&& !this.language.equals(GameLanguage.canonical(this.locale)))) {
			throw new ImportException(Problem.NO_MARKER, "");
		}
		final String entries = field(lines, "entries");
		try {
			if (!entries.isEmpty() && (Integer.parseInt(entries) != this.files.size())) {
				throw new ImportException(Problem.INCOMPLETE, this.files.size() + " / " + entries);
			}
		}
		catch (final NumberFormatException e) {
			throw new ImportException(Problem.NO_MARKER, "");
		}
	}

	/** Reads a package from a seekable channel, such as a file a document picker opened; closed with the package. */
	public static DataPackage open(final SeekableByteChannel channel) throws IOException {
		final ZipFile zip;
		try {
			zip = new ZipFile(channel);
		}
		catch (final IOException e) {
			channel.close();
			throw new ImportException(Problem.NOT_ZIP, "", e);
		}
		return open(zip);
	}

	public static DataPackage open(final File file) throws IOException {
		final ZipFile zip;
		try {
			zip = new ZipFile(file);
		}
		catch (final IOException e) {
			throw new ImportException(Problem.NOT_ZIP, file.getName(), e);
		}
		return open(zip);
	}

	private static DataPackage open(final ZipFile zip) throws IOException {
		try {
			return new DataPackage(zip);
		}
		catch (final IOException | RuntimeException e) {
			zip.close();
			if (e instanceof ImportException) {
				throw (ImportException) e;
			}
			throw new ImportException(Problem.NOT_ZIP, "", e);
		}
	}

	public int fileCount() {
		return this.files.size();
	}

	/** Bytes the import needs free where the target lies. */
	public long neededBytes() {
		return this.totalBytes + SPARE_BYTES;
	}

	/** Bytes free where the target would be unpacked; the nearest existing folder above it is asked. */
	public static long freeBytesFor(final File target) {
		File folder = target.getAbsoluteFile().getParentFile();
		while ((folder != null) && !folder.exists()) {
			folder = folder.getParentFile();
		}
		return folder == null ? 0 : folder.getUsableSpace();
	}

	private static String field(final List<String> lines, final String name) {
		for (final String line : lines) {
			final int equals = line.indexOf('=');
			if ((equals > 0) && name.equalsIgnoreCase(line.substring(0, equals).trim())) {
				return line.substring(equals + 1).trim();
			}
		}
		return "";
	}

	private static String setFolderOf(final String path) {
		final int slash = path.indexOf('/');
		if (slash > 0) {
			final String first = path.substring(0, slash);
			for (final String folder : SET_FOLDERS) {
				if (folder.equalsIgnoreCase(first)) {
					return folder;
				}
			}
		}
		return null;
	}

	/**
	 * The folder a zip without a marker lies in when all its files are in graphics set folders, either at its top or in
	 * one folder it was zipped with; a zip of anything else is not a package.
	 */
	private static String setRoot(final List<ZipArchiveEntry> all) throws ImportException {
		String root = null;
		for (final ZipArchiveEntry entry : all) {
			if (entry.isDirectory()) {
				continue;
			}
			final String name = entry.getName().replace('\\', '/');
			if (root == null) {
				final int slash = name.indexOf('/');
				root = (setFolderOf(name) != null) || (slash < 0) ? "" : name.substring(0, slash + 1);
			}
			if (!name.startsWith(root) || (setFolderOf(name.substring(root.length())) == null)) {
				throw new ImportException(Problem.NO_MARKER, "");
			}
		}
		if (root == null) {
			throw new ImportException(Problem.NO_MARKER, "");
		}
		return root;
	}

	/**
	 * The set a set zip is made for. The zip of one set also carries the few files of the other set that its graphics
	 * take, so the set is the one with the packer's .nomedia file, or else the one with the most files.
	 */
	private static String setFolder(final List<ZipArchiveEntry> all, final String root) {
		final int[] counts = new int[SET_FOLDERS.length];
		for (final ZipArchiveEntry entry : all) {
			if (entry.isDirectory()) {
				continue;
			}
			final String name = entry.getName().replace('\\', '/').substring(root.length());
			final String folder = setFolderOf(name);
			for (int i = 0; i < SET_FOLDERS.length; i++) {
				if (SET_FOLDERS[i].equals(folder)) {
					if (name.substring(folder.length() + 1).equalsIgnoreCase(NOMEDIA)) {
						return folder;
					}
					counts[i]++;
				}
			}
		}
		int best = 0;
		for (int i = 1; i < counts.length; i++) {
			if (counts[i] > counts[best]) {
				best = i;
			}
		}
		return SET_FOLDERS[best];
	}

	/** The language every file of a language pack lies in, but for the marker; a pack of two languages is none. */
	private static String languageCode(final List<ZipArchiveEntry> all, final String root, final String markerName)
			throws ImportException {
		String code = null;
		for (final ZipArchiveEntry entry : all) {
			final String name = entry.getName().replace('\\', '/');
			if (entry.isDirectory() || name.equals(markerName)) {
				continue;
			}
			final Matcher matcher = LANGUAGE_FOLDER.matcher(name.startsWith(root) ? name.substring(root.length()) : name);
			if (!matcher.matches()) {
				throw new ImportException(Problem.NO_MARKER, "");
			}
			final String found = GameLanguage.canonical(matcher.group(1));
			if ((code != null) && !code.equals(found)) {
				throw new ImportException(Problem.NO_MARKER, "");
			}
			code = found;
		}
		if (code == null) {
			throw new ImportException(Problem.NO_MARKER, "");
		}
		return code;
	}

	/** Whether the package is added to the Classic data of the target: a graphics set or a language pack. */
	public boolean addsToClassic() {
		return (this.graphicsSet != null) || !this.language.isEmpty();
	}

	/** "DE" or "HD" for a graphics set, empty for a Classic package. */
	public String setName() {
		if (this.graphicsSet == null) {
			return "";
		}
		final String name = this.graphicsSet.startsWith("_") ? this.graphicsSet.substring(1) : this.graphicsSet;
		final int dot = name.indexOf('.');
		return (dot < 0 ? name : name.substring(0, dot)).toUpperCase(Locale.ROOT);
	}

	/** A relative path that stays inside the folder it is unpacked into. */
	private static boolean isSafe(final String name) {
		if (name.isEmpty() || name.startsWith("/") || (name.indexOf(':') >= 0) || (name.indexOf('\0') >= 0)) {
			return false;
		}
		if ((name.indexOf('\n') >= 0) || (name.indexOf('\r') >= 0)) {
			return false;
		}
		for (final String part : name.split("/")) {
			if (part.equals("..")) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Unpacks the package and puts it in place of the target folder; the old folder is removed afterwards. The marker is
	 * written last, as the packer does, so a folder with it is whole. The caller chooses a target that may be replaced.
	 * The graphics sets of the old folder are kept. A graphics set is added to the Classic data of the target instead.
	 * A build of the player's own game that was stopped is given up once the package is in place, or before when the
	 * package needs its space.
	 *
	 * @param cancelled asked between blocks; true stops the import and removes what was unpacked
	 * @return the target folder
	 */
	public File importInto(final File target, final Progress progress, final BooleanSupplier cancelled)
			throws ImportException {
		final File parent = target.getAbsoluteFile().getParentFile();
		if (parent == null) {
			throw new ImportException(Problem.NOT_WRITABLE, target.getPath());
		}
		parent.mkdirs();
		try (ProgramLock lock = lock(target)) {
			final File staging = beside(target, UNPACKING);
			deleteAll(finishStopped(target));
			checkWhole(target);
			if (addsToClassic()) {
				return importSet(target, staging, progress, cancelled);
			}
			final File stoppedBuild = GameImport.staging(target);
			if ((parent.getUsableSpace() < neededBytes()) && stoppedBuild.isDirectory()
					&& ((parent.getUsableSpace() + bytesIn(stoppedBuild)) >= neededBytes())) {
				GameImport.forget(target, true);
			}
			checkSpace(parent);
			try {
				unpack(staging, progress, cancelled);
				commitStaged(staging, target, true);
			}
			finally {
				deleteTree(staging);
			}
			GameImport.forget(target, true);
			return target;
		}
	}

	private void checkSpace(final File folder) throws ImportException {
		final long free = folder.getUsableSpace();
		if (free < neededBytes()) {
			throw new ImportException(Problem.NO_SPACE, free + " / " + neededBytes());
		}
	}

	/** An earlier graphics set that could be neither added nor taken out again still needs its files. */
	private static void checkWhole(final File target) throws ImportException {
		if (beside(target, MERGING).exists()) {
			throw new ImportException(Problem.IO, target.getName());
		}
	}

	private static long bytesIn(final File file) {
		final File[] children = file.listFiles();
		if (children == null) {
			return file.length();
		}
		long bytes = 0;
		for (final File child : children) {
			bytes += bytesIn(child);
		}
		return bytes;
	}

	/** One import into a folder at a time, whichever kind it is and whichever program runs it. */
	private static ProgramLock lock(final File target) throws ImportException {
		final ProgramLock lock = ProgramLock.tryTake(target);
		if (lock == null) {
			throw new ImportException(Problem.IO, target.getName());
		}
		return lock;
	}

	/** Whether a folder has the name of what an import writes or puts aside beside its target. */
	static boolean isUnfinished(final String name) {
		return name.endsWith(GameImport.STAGING_SUFFIX) || name.contains(".import-");
	}

	private static File beside(final File target, final String suffix) {
		return new File(target.getAbsoluteFile().getParentFile(), target.getName() + suffix);
	}

	/**
	 * The end of a build by the launcher's packer from the player's own game: the package folder made beside the target
	 * takes the target's place and is all the target holds afterwards, so nothing of the package it replaces (such as
	 * the graphics sets of a Reforged one) stays to be loaded over the new files.
	 *
	 * @return the target folder
	 * @see #commitStaged(File, File, boolean)
	 */
	public static File commitStaged(final File staging, final File target) throws ImportException {
		return commitStaged(staging, target, false);
	}

	/**
	 * Finishes what an import that was cut off left, so that the folder is whole and the player is not left without a
	 * game; the launcher does this when it starts, before it looks at the folder. Data moved aside is given back when
	 * nothing took its place, a graphics set that was being added is added to its end or taken out again, and what is
	 * left over is removed in the background. A build of the player's own game that can be continued stays. An import
	 * under way, here or in another program, is left alone.
	 */
	public static void recover(final File target) {
		if (target.getAbsoluteFile().getParentFile() == null) {
			// Nothing is ever unpacked beside a drive.
			return;
		}
		final List<File> leftovers;
		try (ProgramLock lock = ProgramLock.tryTake(target)) {
			if (lock == null) {
				return;
			}
			leftovers = new ArrayList<>();
			for (final File left : finishStopped(target)) {
				// Under a name of its own the next import has nothing to wait for.
				final File removing = beside(target, REMOVING + UUID.randomUUID());
				leftovers.add(left.renameTo(removing) ? removing : left);
			}
		}
		if (!leftovers.isEmpty()) {
			final Thread thread = new Thread(() -> deleteAll(leftovers), "ImportLeftovers");
			thread.setDaemon(true);
			thread.start();
		}
	}

	/**
	 * Notes beside the target which package goes into it. The note outlives only a process that died before the import's
	 * files were in place, so it is all that can tell the player afterwards: what was unpacked is removed silently. While
	 * another import into the target runs, the note is that one's; this one is refused.
	 */
	public static void noteImport(final File target, final String name) {
		final File parent = target.getAbsoluteFile().getParentFile();
		if (parent == null) {
			// Nothing is ever unpacked beside a drive.
			return;
		}
		parent.mkdirs();
		try (ProgramLock lock = ProgramLock.tryTake(target)) {
			if (lock == null) {
				return;
			}
			final File note = beside(target, NOTE);
			try {
				Files.write(note.toPath(), name.getBytes(StandardCharsets.UTF_8));
			}
			catch (final IOException e) {
				// The import goes on; only the message after a killed process is lost.
				note.delete();
			}
		}
	}

	private static final String KEY_LAST_TARGET = "lastImportTarget";

	/**
	 * As {@link #noteImport(File, String)}, for a launcher whose import can go anywhere: the store keeps where, so that
	 * a later start can ask.
	 */
	public static void noteImport(final LauncherStore store, final File target, final String name) {
		store.edit().putString(KEY_LAST_TARGET, target.getAbsolutePath()).apply();
		noteImport(target, name);
	}

	/** {@link #interruptedImport(File)} of the target the store kept. */
	public static String interruptedImport(final LauncherStore store) {
		final String target = store.getString(KEY_LAST_TARGET, null);
		return target == null ? null : interruptedImport(new File(target));
	}

	/** The import that {@link #noteImport} announced is over, however it ended. */
	public static void forgetImport(final File target) {
		if (target.getAbsoluteFile().getParentFile() == null) {
			return;
		}
		try (ProgramLock lock = ProgramLock.tryTake(target)) {
			if (lock != null) {
				beside(target, NOTE).delete();
			}
		}
	}

	/** The name of a package whose import into the target was cut off, told once; null when there is none. */
	public static String interruptedImport(final File target) {
		if (target.getAbsoluteFile().getParentFile() == null) {
			return null;
		}
		final File note = beside(target, NOTE);
		if (!note.isFile()) {
			return null;
		}
		try (ProgramLock lock = ProgramLock.tryTake(target)) {
			if ((lock == null) || beside(target, MERGING).isFile()) {
				// Under way, or a set whose files are all unpacked, which recover adds to its end.
				return null;
			}
			final String name = new String(Files.readAllBytes(note.toPath()), StandardCharsets.UTF_8);
			note.delete();
			return name;
		}
		catch (final IOException e) {
			return null;
		}
	}

	/** Makes the folder whole after an import that was cut off, and names what is then left over beside it. */
	private static List<File> finishStopped(final File target) {
		final File old = beside(target, OLD);
		final File replaced = beside(target, REPLACED);
		if (DataFolderCheck.detect(target) == DataFolderCheck.Kind.NONE) {
			// The newest first: an older one can still lie here for its graphics sets.
			for (final File aside : new File[] { replaced, old, beside(target, OLDER_OLD) }) {
				if (DataFolderCheck.detect(aside) != DataFolderCheck.Kind.NONE) {
					// An empty folder in its place goes; one with files in it stays, and so does what is aside.
					if ((!target.exists() || target.delete()) && aside.renameTo(target)) {
						DataFolderCheck.forget(target);
					}
					break;
				}
			}
			// Whatever else is aside is the player's too.
			for (final File aside : new File[] { replaced, old, beside(target, OLDER_OLD) }) {
				if (aside.isDirectory() && (!target.exists() || target.delete())) {
					aside.renameTo(target);
				}
			}
		}
		final List<File> leftovers = new ArrayList<>();
		if (finishMerge(target)) {
			leftovers.add(beside(target, UNPACKING));
			leftovers.add(beside(target, UNDO));
		}
		if (DataFolderCheck.detect(target) != DataFolderCheck.Kind.NONE) {
			// The graphics sets of an import that stopped before taking them over are taken over now.
			if (keepGraphicsSets(old, target)) {
				leftovers.add(old);
			}
			leftovers.add(replaced);
		}
		final File staging = GameImport.staging(target);
		if (!new File(staging, BUILD_PLAN).isFile()) {
			leftovers.add(staging);
			GameImport.forget(target, false);
		}
		final File[] listed = target.getAbsoluteFile().getParentFile().listFiles();
		if (listed != null) {
			for (final File file : listed) {
				if (file.getName().startsWith(target.getName() + REMOVING)) {
					leftovers.add(file);
				}
			}
		}
		leftovers.removeIf(file -> !file.exists());
		return leftovers;
	}

	private static void deleteAll(final List<File> files) {
		for (final File file : files) {
			deleteTree(file);
		}
	}

	/**
	 * The end of every import: a complete package folder made beside the target (unpacked from a zip, or written by the
	 * launcher's packer from the player's own game) takes the target's place. It must be game data; the old folder is
	 * moved aside first and removed only after the swap, and what the engine knew of the folder is read again. A
	 * failed swap gives the old folder back and leaves the package where it was; a swap that stopped between its two
	 * renames is finished by {@link #recover}, which gives the old folder back.
	 *
	 * @param keepSets whether the graphics sets and language layers of the old folder move into the new one (a Classic
	 *            zip is replaced by a newer Classic zip, and the sets added to it are still good); false leaves the
	 *            target exactly what the new package lists
	 * @return the target folder
	 */
	public static File commitStaged(final File staging, final File target, final boolean keepSets)
			throws ImportException {
		try (ProgramLock lock = lock(target)) {
			final List<File> leftovers = finishStopped(target);
			leftovers.removeIf(file -> file.equals(staging.getAbsoluteFile()));
			deleteAll(leftovers);
			checkWhole(target);
			if (DataFolderCheck.detect(staging) == DataFolderCheck.Kind.NONE) {
				throw new ImportException(Problem.NO_GAME_DATA, "");
			}
			// The name tells an import that is cut off now whether anything of the old folder is still wanted.
			final File aside = beside(target, keepSets ? OLD : REPLACED);
			// Beside a folder without a game in it, what an earlier import set aside is still there.
			final File earlier = aside.exists() ? beside(target, REMOVING + UUID.randomUUID()) : null;
			if ((earlier != null) && !aside.renameTo(earlier)) {
				throw new ImportException(Problem.IO, target.getName());
			}
			if (target.exists() && !target.renameTo(aside)) {
				if (earlier != null) {
					earlier.renameTo(aside);
				}
				throw new ImportException(Problem.IO, target.getName());
			}
			if (!staging.renameTo(target)) {
				aside.renameTo(target);
				if (earlier != null) {
					earlier.renameTo(aside);
				}
				throw new ImportException(Problem.IO, target.getName());
			}
			// Imported from here on: a process that dies while the old files are removed has nothing to tell.
			forgetImport(target);
			if (!keepSets || keepGraphicsSets(aside, target)) {
				deleteTree(aside);
			}
			if ((earlier != null) && (!keepSets || keepGraphicsSets(earlier, target) || !earlier.renameTo(aside))) {
				deleteTree(earlier);
			}
			DataFolderCheck.forget(target);
			FolderDataSource.reindex(target);
			return target;
		}
	}

	/**
	 * Unpacks a graphics set beside the target and then moves its files into the Classic data of the target, over the
	 * files of the same names; the files of the target that the set does not have stay. A set that cannot be added to
	 * its end is taken out again.
	 */
	private File importSet(final File target, final File staging, final Progress progress,
			final BooleanSupplier cancelled) throws ImportException {
		if (DataFolderCheck.detect(target) == DataFolderCheck.Kind.NONE) {
			throw this.language.isEmpty() ? new ImportException(Problem.NO_CLASSIC, setName())
					: new ImportException(Problem.NO_CLASSIC_LANGUAGE, this.language);
		}
		final File stagingParent = staging.getAbsoluteFile().getParentFile();
		if (!target.canWrite() || !stagingParent.canWrite()) {
			throw new ImportException(Problem.NOT_WRITABLE, target.getName());
		}
		checkSpace(stagingParent);
		// What was kept of the folder is checked now, while nothing of the import is in it yet.
		DataFolderCheck.beforeImport(target);
		final DataFolderCheck.Tally added = new DataFolderCheck.Tally();
		final File undo = beside(target, UNDO);
		boolean done = false;
		try {
			unpack(staging, progress, cancelled);
			final List<String> paths = new ArrayList<>();
			for (final ZipArchiveEntry entry : this.files) {
				final String path = entry.getName().replace('\\', '/').substring(this.root.length());
				// The marker of a language pack says what the pack is; the Classic marker of the target stays.
				if (path.indexOf('/') > 0) {
					paths.add(path);
				}
			}
			final File list = beside(target, MERGING);
			try {
				AtomicFileWrite.writeSynced(list, String.join("\n", paths).getBytes(StandardCharsets.UTF_8));
			}
			catch (final IOException e) {
				throw new ImportException(Problem.IO, list.getName(), e);
			}
			if (merge(staging, target, undo, added)) {
				forgetImport(target);
				list.delete();
			}
			else {
				if (undoMerge(staging, target, undo, paths)) {
					list.delete();
				}
				throw new ImportException(Problem.IO, target.getName());
			}
			done = true;
		}
		finally {
			// Files that could be neither added nor taken out again stay for the next start.
			if (!beside(target, MERGING).exists()) {
				deleteTree(staging);
				deleteTree(undo);
			}
			if (!done) {
				DataFolderCheck.forget(target);
				FolderDataSource.dropIndex(target);
			}
		}
		// What was read of the target stays; it is not counted over again for the few files added to it.
		DataFolderCheck.added(target, added);
		// The list of its files is made anew: the files added are few, but the list is a file of its own.
		FolderDataSource.reindex(target);
		return target;
	}

	/** Moves the folders of an unpacked set into the target; the files they replace are put into the undo folder. */
	private static boolean merge(final File staging, final File target, final File undo,
			final DataFolderCheck.Tally added) {
		final File[] folders = staging.listFiles();
		if (folders != null) {
			for (final File folder : folders) {
				if (folder.isDirectory()) {
					final File into = existingChild(target, folder.getName());
					if (!move(folder, into, new File(undo, into.getName()), added)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	/**
	 * Takes the files of a set out of the target again and gives back those they replaced. It can be cut off and done
	 * over: a file the target got from the set is the one that is missing from the unpacked set.
	 */
	private static boolean undoMerge(final File staging, final File target, final File undo, final List<String> paths) {
		boolean undone = true;
		for (final String path : paths) {
			final File staged = new File(staging, path);
			if (staged.exists()) {
				continue;
			}
			final File merged = new File(target, StoredName.of(target, path));
			if (merged.isFile()) {
				staged.getParentFile().mkdirs();
				undone &= merged.renameTo(staged);
			}
			// Folders the set brought are empty now; the system does not delete one that is not.
			for (File folder = merged.getParentFile(); !folder.equals(target) && folder.delete();) {
				folder = folder.getParentFile();
			}
		}
		final File[] replaced = undo.listFiles();
		if (undone && (replaced != null)) {
			for (final File child : replaced) {
				undone &= move(child, new File(target, child.getName()), null, null);
			}
		}
		return undone;
	}

	/** @return whether no set is left half in the target */
	private static boolean finishMerge(final File target) {
		final File list = beside(target, MERGING);
		if (!list.isFile()) {
			return true;
		}
		if (!target.isDirectory()) {
			// Nothing is left to add the set to.
			return list.delete();
		}
		final List<String> paths;
		try {
			paths = Files.readAllLines(list.toPath(), StandardCharsets.UTF_8);
		}
		catch (final IOException e) {
			LauncherLog.w("The list of a graphics set that was being added cannot be read: " + list, e);
			return false;
		}
		final File staging = beside(target, UNPACKING);
		final File undo = beside(target, UNDO);
		final boolean merged = merge(staging, target, undo, null);
		if (merged) {
			forgetImport(target);
		}
		final boolean finished = merged || undoMerge(staging, target, undo, paths);
		DataFolderCheck.forget(target);
		FolderDataSource.dropIndex(target);
		return finished && list.delete();
	}

	/**
	 * Moves the graphics set folders and the language layers of old data into the data that replaces it, without the
	 * files it has itself.
	 *
	 * @return whether nothing of them is left in the old data
	 */
	private static boolean keepGraphicsSets(final File old, final File target) {
		final File[] children = old.isDirectory() && target.isDirectory() ? old.listFiles() : null;
		if (children == null) {
			return true;
		}
		boolean moved = true;
		for (final File child : children) {
			boolean kept = child.isDirectory() && LOCALES.equalsIgnoreCase(child.getName());
			for (final String folder : SET_FOLDERS) {
				kept |= child.isDirectory() && folder.equalsIgnoreCase(child.getName());
			}
			if (kept) {
				moved &= move(child, existingChild(target, child.getName()), null, null);
			}
		}
		return moved;
	}

	/** The child of that name in any case, as the engine finds it, or a new one with the name as given. */
	private static File existingChild(final File folder, final String name) {
		final File[] children = folder.listFiles();
		if (children != null) {
			for (final File child : children) {
				if (child.getName().equalsIgnoreCase(name)) {
					return child;
				}
			}
		}
		return new File(folder, name);
	}

	/**
	 * Moves a file or a folder; a folder that is there already gets the files moved into it one by one, and a file
	 * that is there already stays, or is put aside where the undo says.
	 *
	 * @param undo where what is there already is put; null to keep it in its place
	 * @return whether everything that was to be moved was moved
	 */
	private static boolean move(final File from, final File to, final File undo,
			final DataFolderCheck.Tally added) {
		if (!to.exists()) {
			// Counted before the move, while the files are still where they were unpacked.
			final DataFolderCheck.Tally moving = added == null ? null : DataFolderCheck.tally(from, to);
			if (from.renameTo(to)) {
				if (moving != null) {
					added.add(moving);
					added.touch(to.getParentFile());
				}
				return true;
			}
			if (!from.isDirectory()) {
				return false;
			}
		}
		if (from.isDirectory() && to.isDirectory()) {
			boolean moved = true;
			final File[] children = from.listFiles();
			if (children != null) {
				for (final File child : children) {
					final File into = existingChild(to, child.getName());
					moved &= move(child, into, undo == null ? null : new File(undo, into.getName()), added);
					if (!moved && (undo != null)) {
						return false;
					}
				}
			}
			return moved;
		}
		if (from.isDirectory() && !to.exists()) {
			// The rename failed; the folder's files are moved one by one.
			if (!to.mkdirs()) {
				return false;
			}
			if (added != null) {
				added.entries++;
				added.touch(to);
				added.touch(to.getParentFile());
			}
			return move(from, to, undo, added);
		}
		if ((undo == null) || from.isDirectory() || to.isDirectory()) {
			return undo == null;
		}
		if (added != null) {
			added.touch(to.getParentFile());
		}
		undo.getParentFile().mkdirs();
		return to.renameTo(undo) && from.renameTo(to);
	}

	private void unpack(final File staging, final Progress progress, final BooleanSupplier cancelled)
			throws ImportException {
		final byte[] buffer = new byte[BUFFER];
		final CRC32 crc = new CRC32();
		final List<ZipArchiveEntry> ordered = new ArrayList<>(this.files);
		if (this.marker != null) {
			ordered.remove(this.marker);
			ordered.add(this.marker);
		}
		long bytes = 0;
		int count = 0;
		progress.update(0, this.totalBytes, 0, ordered.size());
		for (final ZipArchiveEntry entry : ordered) {
			final String name = entry.getName().replace('\\', '/').substring(this.root.length());
			final File file = new File(staging, name);
			file.getParentFile().mkdirs();
			crc.reset();
			long written = 0;
			try (InputStream in = this.zip.getInputStream(entry); OutputStream out = new FileOutputStream(file)) {
				for (int read = read(in, buffer, name); read != -1; read = read(in, buffer, name)) {
					if (cancelled.getAsBoolean()) {
						throw new ImportException(Problem.CANCELLED, "");
					}
					written += read;
					// The space was checked for the sizes the zip states.
					if ((entry.getSize() != ArchiveEntry.SIZE_UNKNOWN) && (written > entry.getSize())) {
						throw new ImportException(Problem.DAMAGED, name);
					}
					out.write(buffer, 0, read);
					crc.update(buffer, 0, read);
					bytes += read;
					progress.update(bytes, this.totalBytes, count, ordered.size());
				}
			}
			catch (final ImportException e) {
				throw e;
			}
			catch (final IOException | RuntimeException e) {
				final long free = staging.getUsableSpace();
				if (free < Math.max(BUFFER, this.totalBytes - bytes)) {
					// What was unpacked is removed, and is free again.
					throw new ImportException(Problem.NO_SPACE, (free + bytes) + " / " + neededBytes(), e);
				}
				throw new ImportException(Problem.IO, name, e);
			}
			if ((entry.getCrc() != -1) && (crc.getValue() != entry.getCrc())) {
				throw new ImportException(Problem.DAMAGED, name);
			}
			count++;
			progress.update(bytes, this.totalBytes, count, ordered.size());
		}
	}

	/** Reads on in a file of the zip; what goes wrong here is the zip's fault and not the target's. */
	private static int read(final InputStream in, final byte[] buffer, final String name) throws ImportException {
		try {
			return in.read(buffer);
		}
		catch (final ZipException | EOFException e) {
			throw new ImportException(Problem.DAMAGED, name, e);
		}
		catch (final IOException | RuntimeException e) {
			throw new ImportException(Problem.IO, name, e);
		}
	}

	/** Removes a folder and everything in it; what cannot be removed stays. Links are removed, not followed. */
	public static void deleteTree(final File file) {
		final File[] children = file.isDirectory() && !Files.isSymbolicLink(file.toPath()) ? file.listFiles() : null;
		if (children != null) {
			for (final File child : children) {
				deleteTree(child);
			}
		}
		file.delete();
	}

	/**
	 * The zip files directly in a folder that hold a data package, by name, the Classic packages before the graphics
	 * sets and language packs, which need them; empty when there are none.
	 */
	public static List<File> packagesIn(final File folder) {
		final List<File> found = new ArrayList<>();
		final List<File> sets = new ArrayList<>();
		final File[] children = folder == null ? null : folder.listFiles();
		if (children == null) {
			return found;
		}
		for (final File child : children) {
			if (child.isFile() && child.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
				try (DataPackage dataPackage = open(child)) {
					(dataPackage.addsToClassic() ? sets : found).add(child);
				}
				catch (final IOException e) {
					// Not a data package.
				}
			}
		}
		Collections.sort(found);
		Collections.sort(sets);
		found.addAll(sets);
		return found;
	}

	@Override
	public void close() throws IOException {
		this.zip.close();
	}
}
