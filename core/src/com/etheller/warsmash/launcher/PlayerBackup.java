package com.etheller.warsmash.launcher;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.HiddenFiles;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/**
 * The profiles, saved games, replays, what maps saved, the player's hotkeys and the settings in one ZIP file, and the
 * way back. A backup takes the place of what is there. It is read through once before anything is written, then
 * unpacked beside the player's files, and only when all of it is on the disk are the folders exchanged by renaming;
 * one that was stopped in the middle of that is finished at the next start.
 */
public class PlayerBackup {
	public static final String TYPE = "application/zip";
	private static final String[] FILES = { CustomKeys.FILE, CustomKeys.FILE + KeptFile.COPY,
			CustomKeys.LAYOUT_FILE, CustomKeys.LAYOUT_FILE + KeptFile.COPY };
	private static final String[] LIST_FILES = { ProfileMirror.FILE, ProfileMirror.FILE + KeptFile.COPY };

	private static final String ABOUT = "backup.txt";
	private static final String SETTINGS = "settings.txt";
	private static final String END = "end.txt";
	private static final String FORMAT = "format";
	private static final String MADE = "made";
	private static final int CURRENT_FORMAT = 1;
	private static final int MOST_TEXT = 4 << 20;

	private static final String WORK = ".restore";
	private static final String NEW = "new";
	private static final String OLD = "old";
	private static final String READY = "ready";

	/** Why a backup cannot be put back. */
	public enum Problem {
		NOT_A_BACKUP("backup_problem_other"), DAMAGED("backup_problem_damaged"), NEWER("backup_problem_newer"),
		NO_SPACE("backup_problem_space"), FAILED("backup_problem_failed");

		/** The name of the launcher's text. */
		public final String text;

		Problem(final String text) {
			this.text = text;
		}
	}

	public static final class BackupException extends IOException {
		private static final long serialVersionUID = 1L;
		public final Problem problem;

		BackupException(final Problem problem, final String detail, final Throwable cause) {
			super(detail, cause);
			this.problem = problem;
		}
	}

	/** Held by the restore of this process, which a launcher that is opened anew meanwhile leaves alone. */
	private static final AtomicBoolean RESTORING = new AtomicBoolean();

	private final File root;
	private final Profiles profiles;
	private final File ini;
	private final String platform;

	/**
	 * @param root     the folder with Save and Replay
	 * @param ini      the engine configuration
	 * @param platform the kind of device, for the settings that are good on such a one only
	 */
	public PlayerBackup(final File root, final Profiles profiles, final File ini, final String platform) {
		this.root = root.getAbsoluteFile();
		this.profiles = profiles;
		this.ini = ini;
		this.platform = platform;
	}

	/** The name offered for the file, with the day it is made on. */
	public static String fileName(final LocalDate day) {
		return "W3-Backup-" + day + ".zip";
	}

	// ------------------------------------------------------------------ backup

	/** Writes the backup; the stream is left open. */
	public void write(final OutputStream target) throws IOException {
		finishWrites();
		final ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(target, 1 << 16));
		final Properties about = new Properties();
		about.setProperty(FORMAT, Integer.toString(CURRENT_FORMAT));
		about.setProperty(MADE, Long.toString(System.currentTimeMillis()));
		final long[] written = new long[2];
		put(zip, ABOUT, text(about), written);
		put(zip, SETTINGS, BackupSettings.content(this.profiles.launcherStore(), this.profiles.engineStore(), this.ini,
				this.platform), written);
		put(zip, ProfileMirror.FILE, ProfileMirror.content(this.profiles), written);
		for (final String name : FILES) {
			final File file = new File(this.root, name);
			if (file.isFile()) {
				put(zip, name, file, written);
			}
		}
		for (final String folder : ProfileStorage.FOLDERS) {
			putFolder(zip, folder, new File(this.root, folder), written);
		}
		final Properties end = new Properties();
		end.setProperty("files", Long.toString(written[0]));
		end.setProperty("bytes", Long.toString(written[1]));
		put(zip, END, text(end), written);
		zip.finish();
		zip.flush();
	}

	private static byte[] text(final Properties properties) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		properties.store(bytes, null);
		return bytes.toByteArray();
	}

	private void putFolder(final ZipOutputStream zip, final String path, final File folder, final long[] written)
			throws IOException {
		if (!folder.isDirectory()) {
			return;
		}
		final File[] children = folder.listFiles();
		if (children == null) {
			throw new IOException("Cannot be read: " + folder);
		}
		Arrays.sort(children);
		for (final File child : children) {
			final String name = child.getName();
			if (child.isDirectory()) {
				if (!name.startsWith(".deleted")) {
					putFolder(zip, path + "/" + name, child, written);
				}
			}
			else if (!isPassing(name)) {
				put(zip, path + "/" + name, child, written);
			}
		}
	}

	/** Files that are being written, hold a lock, mark a deleted profile or belong to another program. */
	private static boolean isPassing(final String name) {
		return name.endsWith(".lock") || name.startsWith(".deleted") || HiddenFiles.isHidden(name)
				|| AtomicFileWrite.isTemporary(name);
	}

	private static void put(final ZipOutputStream zip, final String name, final byte[] content, final long[] written)
			throws IOException {
		put(zip, name, new ByteArrayInputStream(content), 0, written);
	}

	private static void put(final ZipOutputStream zip, final String name, final File file, final long[] written)
			throws IOException {
		try (InputStream in = new FileInputStream(file)) {
			put(zip, name, in, file.lastModified(), written);
		}
	}

	private static void put(final ZipOutputStream zip, final String name, final InputStream in, final long time,
			final long[] written) throws IOException {
		final ZipEntry entry = new ZipEntry(name);
		if (time > 0) {
			// Lists of saved games and replays are ordered by it.
			entry.setLastModifiedTime(FileTime.fromMillis(time));
		}
		zip.putNextEntry(entry);
		written[1] += copy(in, zip, Long.MAX_VALUE);
		written[0]++;
		zip.closeEntry();
	}

	private static long copy(final InputStream in, final OutputStream out, final long most) throws IOException {
		final byte[] buffer = new byte[1 << 16];
		long copied = 0;
		int read;
		while ((read = in.read(buffer)) != -1) {
			copied += read;
			if (copied > most) {
				throw new BackupException(Problem.NO_SPACE, "More than " + most + " bytes", null);
			}
			if (out != null) {
				out.write(buffer, 0, read);
			}
		}
		return copied;
	}

	// ----------------------------------------------------------------- restore

	/**
	 * Whether a backup may be put back now: a game writes saves and progress into the folders that are exchanged, and
	 * the launcher is opened anew afterwards, which would cut off what still runs.
	 *
	 * @param game     whether a game is open, also in the background
	 * @param idle     whether nothing is built or imported and no network game or its lobby is open, as
	 *                 {@link UpdateCheck#mayInstall} says
	 * @param download whether a map or an update is being fetched or installed
	 */
	public static boolean mayRestore(final boolean game, final boolean idle, final boolean download) {
		return !game && idle && !download;
	}

	/** When a backup was made, or null when it does not say; reads only its beginning. */
	public static Date made(final CustomContent.Source backup) throws BackupException {
		try (InputStream in = new BufferedInputStream(backup.open());
				ZipInputStream zip = new ZipInputStream(in)) {
			first(zip);
			final String made = about(text(zip)).getProperty(MADE, "");
			return made.matches("[0-9]{1,15}") ? new Date(Long.parseLong(made)) : null;
		}
		catch (final ZipException | EOFException | IllegalArgumentException e) {
			throw new BackupException(Problem.DAMAGED, e.toString(), e);
		}
		catch (final IOException e) {
			throw problem(e);
		}
	}

	/** The title of the question before a restore. */
	public static String question(final Date made) {
		return made == null ? LauncherText.get("backup_ask")
				: LauncherText.get("backup_ask_dated", LauncherDates.full().format(made));
	}

	/**
	 * Puts a backup in the place of what is there. Until all of it is written nothing changes, and when it cannot be
	 * finished everything is as it was.
	 */
	public void restore(final CustomContent.Source backup) throws BackupException {
		if (!RESTORING.compareAndSet(false, true)) {
			throw new BackupException(Problem.FAILED, "Another restore is running", null);
		}
		try {
			putBack(backup);
		}
		finally {
			RESTORING.set(false);
		}
	}

	private void putBack(final CustomContent.Source backup) throws BackupException {
		finishWrites();
		final File work = new File(this.root, WORK);
		try {
			read(backup, null);
			clear(work);
			final File made = new File(work, NEW);
			Files.createDirectories(made.toPath());
			read(backup, made);
			writeSynced(new File(work, READY), String.join("\n", listed(made)).getBytes(StandardCharsets.UTF_8));
		}
		catch (final IOException | RuntimeException e) {
			clearQuietly(work);
			throw problem(e);
		}
		leaveProfiles();
		final List<File[]> moved = new ArrayList<>();
		try {
			exchange(work, moved);
		}
		catch (final IOException e) {
			if (takeBack(moved)) {
				clearQuietly(work);
			}
			throw problem(e);
		}
		try {
			settle(work);
		}
		catch (final IOException e) {
			// The files are exchanged; the rest is tried again at the next start.
			throw problem(e);
		}
	}

	/**
	 * For the start of the launcher, before the profiles are read: finishes a restore that was stopped while it
	 * exchanged the folders, and clears away one that was stopped before.
	 *
	 * @return whether a backup was put back
	 */
	public boolean recover() {
		final File work = new File(this.root, WORK);
		if (!work.isDirectory() || RESTORING.get()) {
			return false;
		}
		if (!new File(work, READY).isFile()) {
			clearQuietly(work);
			return false;
		}
		try {
			exchange(work, new ArrayList<>());
			settle(work);
			return true;
		}
		catch (final IOException e) {
			LauncherLog.e("The restore of a backup cannot be finished", e);
			return false;
		}
	}

	private static BackupException problem(final Exception e) {
		if (e instanceof BackupException) {
			return (BackupException) e;
		}
		return new BackupException(Problem.FAILED, e.toString(), e);
	}

	private void finishWrites() {
		CSaveStorage.finishSmallWrites();
		CSaveStorage.finishBackgroundWrites();
	}

	private void leaveProfiles() {
		for (final String name : this.profiles.names()) {
			CSaveStorage.leaveProfile(name);
		}
	}

	/** Reads the whole backup, into the folder unless it is null, and stops at anything that is not as it was made. */
	private void read(final CustomContent.Source backup, final File into) throws IOException {
		final long room = this.root.getUsableSpace();
		long files = 0;
		long bytes = 0;
		boolean ended = false;
		try (InputStream in = new BufferedInputStream(backup.open(), 1 << 16);
				ZipInputStream zip = new ZipInputStream(in)) {
			ZipEntry entry = first(zip);
			while (entry != null) {
				final String name = entry.getName();
				if (ended) {
					throw damaged("After the end: " + name);
				}
				if (name.equals(END)) {
					final Properties end = properties(text(zip));
					if (!Long.toString(files).equals(end.getProperty("files"))
							|| !Long.toString(bytes).equals(end.getProperty("bytes"))) {
						throw damaged("Files are missing");
					}
					ended = true;
				}
				else {
					bytes += read(zip, entry, into, room - bytes);
					files++;
				}
				entry = zip.getNextEntry();
			}
		}
		catch (final ZipException | EOFException | IllegalArgumentException e) {
			throw new BackupException(Problem.DAMAGED, e.toString(), e);
		}
		if (!ended) {
			throw damaged("The end is missing");
		}
	}

	private static BackupException damaged(final String detail) {
		return new BackupException(Problem.DAMAGED, detail, null);
	}

	private static ZipEntry first(final ZipInputStream zip) throws IOException {
		try {
			final ZipEntry entry = zip.getNextEntry();
			if ((entry != null) && entry.getName().equals(ABOUT)) {
				return entry;
			}
		}
		catch (final ZipException | IllegalArgumentException e) {
			throw new BackupException(Problem.NOT_A_BACKUP, e.toString(), e);
		}
		throw new BackupException(Problem.NOT_A_BACKUP, "No " + ABOUT, null);
	}

	/** Reads one file of the backup; answers its length. */
	private long read(final ZipInputStream zip, final ZipEntry entry, final File into, final long room)
			throws IOException {
		final String name = entry.getName();
		if (name.equals(ABOUT)) {
			final byte[] text = text(zip);
			about(text);
			return text.length;
		}
		if (name.equals(SETTINGS) || name.equals(ProfileMirror.FILE)) {
			final byte[] text = text(zip);
			if (name.equals(SETTINGS) ? BackupSettings.read(text) == null : ProfileMirror.entries(text) == null) {
				throw damaged("Unreadable: " + name);
			}
			if (into != null) {
				writeSynced(new File(into.getParentFile(), name), text);
			}
			return text.length;
		}
		checkName(name);
		if (into == null) {
			return copy(zip, null, room);
		}
		final File file = new File(into, name);
		if (!isInside(into, file) || file.exists()) {
			throw damaged("Not a place of its own: " + name);
		}
		Files.createDirectories(file.getParentFile().toPath());
		final long length;
		try (FileOutputStream out = new FileOutputStream(file)) {
			length = copy(zip, out, room);
			out.getFD().sync();
		}
		if (entry.getLastModifiedTime() != null) {
			file.setLastModified(entry.getLastModifiedTime().toMillis());
		}
		return length;
	}

	private static Properties about(final byte[] text) throws IOException {
		final Properties about = properties(text);
		final String format = about.getProperty(FORMAT, "");
		if (!format.matches("[0-9]{1,9}")) {
			throw new BackupException(Problem.NOT_A_BACKUP, "No format", null);
		}
		if (Integer.parseInt(format) > CURRENT_FORMAT) {
			throw new BackupException(Problem.NEWER, "Format " + format, null);
		}
		return about;
	}

	/** Only the player's own folders and files, by a plain way down into them. */
	private static void checkName(final String name) throws BackupException {
		if (Arrays.asList(FILES).contains(name)) {
			return;
		}
		final String[] parts = name.split("/", -1);
		boolean good = (parts.length > 1) && Arrays.asList(ProfileStorage.FOLDERS).contains(parts[0])
				&& (name.indexOf('\\') < 0) && (name.indexOf('\0') < 0);
		for (final String part : parts) {
			good &= !part.isEmpty() && !part.equals(".") && !part.equals("..");
		}
		if (!good) {
			throw damaged("Not a file of a backup: " + name);
		}
	}

	private static boolean isInside(final File folder, final File file) throws BackupException {
		try {
			return file.toPath().normalize().startsWith(folder.toPath().normalize());
		}
		catch (final InvalidPathException e) {
			throw new BackupException(Problem.DAMAGED, e.toString(), e);
		}
	}

	private static byte[] text(final InputStream in) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try {
			copy(in, bytes, MOST_TEXT);
		}
		catch (final BackupException e) {
			throw damaged("A text without end");
		}
		return bytes.toByteArray();
	}

	private static Properties properties(final byte[] text) throws IOException {
		final Properties properties = new Properties();
		properties.load(new ByteArrayInputStream(text));
		return properties;
	}

	// ---------------------------------------------------------------- exchange

	private static List<String> listed(final File folder) {
		final String[] names = folder.list();
		return names == null ? new ArrayList<>() : Arrays.asList(names);
	}

	/**
	 * Moves each folder and file of the player's into the folder of the old ones and the one of the backup in its
	 * place. It can be stopped and begun again anywhere: what is no more among the new ones is in its place already.
	 */
	private void exchange(final File work, final List<File[]> moved) throws IOException {
		final List<String> made = Arrays
				.asList(new String(Files.readAllBytes(new File(work, READY).toPath()), StandardCharsets.UTF_8).split("\n"));
		final File old = new File(work, OLD);
		Files.createDirectories(old.toPath());
		final List<String> names = new ArrayList<>(Arrays.asList(ProfileStorage.FOLDERS));
		names.addAll(Arrays.asList(FILES));
		names.addAll(Arrays.asList(LIST_FILES));
		for (final String name : names) {
			final File present = new File(this.root, name);
			final File kept = new File(old, name);
			final File fresh = new File(new File(work, NEW), name);
			if (fresh.exists()) {
				if (present.exists() && kept.exists()) {
					// Made after the old one was moved away, before the start that finishes the restore.
					deleteTree(present);
				}
				else if (present.exists()) {
					move(present, kept, moved);
				}
				move(fresh, present, moved);
			}
			else if (!made.contains(name) && present.exists() && !kept.exists()) {
				move(present, kept, moved);
			}
		}
	}

	private void move(final File from, final File to, final List<File[]> moved) throws IOException {
		move(from, to);
		moved.add(new File[] { from, to });
	}

	/** Renames a file or folder; a test has it fail. */
	void move(final File from, final File to) throws IOException {
		Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE);
	}

	/** Undoes the moves, the last one first; false when one is stuck, which the next start then finishes instead. */
	private boolean takeBack(final List<File[]> moved) {
		for (int i = moved.size() - 1; i >= 0; i--) {
			try {
				move(moved.get(i)[1], moved.get(i)[0]);
			}
			catch (final IOException e) {
				LauncherLog.e("Unable to move back " + moved.get(i)[1], e);
				return false;
			}
		}
		return true;
	}

	/** The profile list and the settings, after the files; then the work folder with the old files goes. */
	private void settle(final File work) throws IOException {
		final File list = new File(work, ProfileMirror.FILE);
		if (list.isFile()) {
			final ProfileMirror.Entries entries = ProfileMirror.entries(Files.readAllBytes(list.toPath()));
			if (entries != null) {
				ProfileMirror.replace(this.profiles, entries);
			}
		}
		final File settings = new File(work, SETTINGS);
		if (settings.isFile()) {
			final Properties read = BackupSettings.read(Files.readAllBytes(settings.toPath()));
			if (read != null) {
				BackupSettings.apply(read, this.profiles.launcherStore(), this.profiles.engineStore(), this.ini,
						this.platform);
			}
		}
		Files.delete(new File(work, READY).toPath());
		clearQuietly(work);
	}

	private static void writeSynced(final File file, final byte[] content) throws IOException {
		AtomicFileWrite.writeSynced(file, content);
	}

	private static void clear(final File work) throws IOException {
		if (work.exists()) {
			// Without its mark first, so that a half cleared one is never taken for a whole one.
			Files.deleteIfExists(new File(work, READY).toPath());
			deleteTree(work);
		}
	}

	private static void clearQuietly(final File work) {
		try {
			clear(work);
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to clear " + work, e);
		}
	}

	private static void deleteTree(final File file) throws IOException {
		final File[] children = Files.isSymbolicLink(file.toPath()) ? null : file.listFiles();
		if (children != null) {
			for (final File child : children) {
				deleteTree(child);
			}
		}
		Files.delete(file.toPath());
	}
}
