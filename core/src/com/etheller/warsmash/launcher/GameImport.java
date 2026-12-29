package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.ProgramLock;

/**
 * "Import your game": the launcher makes the game data package from the player's own Warcraft III files. This is the
 * flow both launchers walk, without any platform: the source is read and planned, the plan says what the build needs
 * (space, memory, time), the build runs (and pauses by itself while the phone is hot or low on battery), and a
 * finished build is put in place of the game data. A cancelled or killed build keeps what it wrote,
 * so the next start offers to continue it. The work itself is done by a {@link Backend}; this class only keeps the
 * state and the numbers, and is safe to read from any thread.
 */
public final class GameImport {
	/** Where the flow stands. */
	public enum Phase {
		/** Nothing chosen yet. */
		IDLE,
		/** The source is read and the package planned. */
		PLANNING,
		/** The plan is shown; the build can start when the space and memory allow it. */
		PLANNED,
		RUNNING,
		/** Stopped for a while by the device: hot or low on battery; goes on by itself. */
		PAUSED,
		/** The finished package is put in place of the game data. */
		COMMITTING,
		DONE,
		/** Stopped by the player; what was written is kept for the next build. */
		CANCELLED,
		FAILED
	}

	/** Why a build pauses. */
	public enum Pause {
		NONE, HOT, LOW_BATTERY
	}

	/** Why the flow stopped, as the player is told. */
	public enum Failure {
		NONE,
		/** The folder holds no game this launcher can import. */
		NOT_A_GAME,
		/** An installed Reforged game: read in place, not imported (yet) on this device. */
		INSTALLED_GAME,
		/** The game's files could not be read or are of an unknown kind. */
		SOURCE_UNREADABLE,
		/** The game holds none of the files a Classic package needs. */
		NO_CLASSIC_FILES,
		/** An old game without The Frozen Throne: only The Frozen Throne is supported. */
		TFT_REQUIRED,
		/** The game has another blocking problem (files missing, a version the launcher does not read). */
		BLOCKED,
		NO_SPACE,
		/** Too little free memory for even one worker: the package is made on a computer. */
		LOW_MEMORY,
		/** A file of the game could not be read during the build. */
		READ_FAILED,
		/** A file of the package could not be written. */
		WRITE_FAILED,
		/** The finished package was not taken as game data. */
		NO_GAME_DATA,
		/** The game's files changed during the build. */
		SOURCE_CHANGED,
		/** Another launcher, or another window of this one, writes the game data folder. */
		TARGET_BUSY,
		IO
	}

	/** Thrown by a backend with the failure the player is told and the detail the report keeps. */
	public static final class Failed extends Exception {
		private static final long serialVersionUID = 1L;
		public final Failure failure;
		/** The file concerned, or empty. */
		public final String file;
		/** What is wrong with a game that is {@link Failure#BLOCKED}. */
		public final List<GameSetup.Problem> problems;

		public Failed(final Failure failure, final String file, final String message, final Throwable cause) {
			this(failure, file, Collections.emptyList(), message, cause);
		}

		/** A game with problems that stop it from being used. */
		public Failed(final Failure failure, final List<GameSetup.Problem> problems, final String message) {
			this(failure, "", problems, message, null);
		}

		private Failed(final Failure failure, final String file, final List<GameSetup.Problem> problems,
				final String message, final Throwable cause) {
			super(message, cause);
			this.failure = failure;
			this.file = file == null ? "" : file;
			this.problems = problems;
		}

		public Failed(final Failure failure, final String file) {
			this(failure, file, failure + (file == null || file.isEmpty() ? "" : ": " + file), null);
		}
	}

	/** A build stopped by cancel(), by the player or a pause. */
	public static final class Stopped extends Exception {
		private static final long serialVersionUID = 1L;
	}

	/** What the backend found and planned. */
	public static final class Plan {
		/** "mpq" or "casc". */
		public final String kind;
		/** "1.27.1.7085", or "unknown". */
		public final String gameVersion;
		/** "esES", or empty when the game does not say. */
		public final String locale;
		/** "roc", "roc+tft" or another edition the packer names, or empty when it does not say. */
		public final String edition;
		public final int files;
		public final long bytes;
		/** Files and bytes a stopped build of this plan already wrote. */
		public final int doneFiles;
		public final long doneBytes;
		/** Free space the build still needs beside the target. */
		public final long neededBytes;

		public Plan(final String kind, final String gameVersion, final String locale, final int files,
				final long bytes, final int doneFiles, final long doneBytes, final long neededBytes) {
			this(kind, gameVersion, locale, null, files, bytes, doneFiles, doneBytes, neededBytes);
		}

		public Plan(final String kind, final String gameVersion, final String locale, final String edition,
				final int files, final long bytes, final int doneFiles, final long doneBytes, final long neededBytes) {
			this.kind = kind;
			this.gameVersion = gameVersion;
			this.locale = locale == null ? "" : locale;
			this.edition = edition == null ? "" : edition;
			this.files = files;
			this.bytes = bytes;
			this.doneFiles = doneFiles;
			this.doneBytes = doneBytes;
			this.neededBytes = neededBytes;
		}

		/** Whether the game names its version; the plan then shows it, else the edition. */
		public boolean versionKnown() {
			return (this.gameVersion != null) && !this.gameVersion.isEmpty() && !"unknown".equals(this.gameVersion);
		}

		/** Whether a stopped build of this plan can go on. */
		public boolean continues() {
			return this.doneFiles > 0;
		}
	}

	/** Where a running build is. */
	public static final class Progress {
		public static final int COPY = 0;
		public static final int VERIFY = 1;
		/** {@link #COPY} or {@link #VERIFY}. */
		public final int part;
		public final double fraction;
		public final int files;
		public final long bytes;
		public final String currentFile;

		public Progress(final int part, final double fraction, final int files, final long bytes,
				final String currentFile) {
			this.part = part;
			this.fraction = fraction;
			this.files = files;
			this.bytes = bytes;
			this.currentFile = currentFile == null ? "" : currentFile;
		}
	}

	/** The packer behind the flow. Every call but {@link #stop} and {@link #progress} blocks. */
	public interface Backend {
		/** Opens the game in the folder and plans its Classic package into the target. */
		default Plan plan(final File source, final File target) throws Failed {
			return plan(com.nikoltu.w3prep.FolderAccess.of(source.toPath()), target);
		}

		/** The same for a game read through any folder access, such as a picked document tree on a phone. */
		Plan plan(com.nikoltu.w3prep.FolderAccess source, File target) throws Failed;

		/** Workers for this much free memory, 0 when too little for one. */
		int workers(long freeMemoryBytes);

		/** Throws away what a stopped build of another try wrote; the plan is made again afterwards. */
		void startOver(File target) throws Failed;

		/** Writes the planned package beside the target, going on from what a stopped build wrote. */
		void write(int workers) throws Failed, Stopped;

		/** Asks a running write to stop after the files in hand; any thread. */
		void stop();

		/** The running write's progress, or null before it starts; any thread. */
		Progress progress();

		/** Puts the written package in place of the target and closes the game. */
		void commit(File target) throws Failed;

		/** Closes the game; the written files stay. */
		void close();
	}

	/** Bytes the phone writes per second with one, two and three workers (from the packer's own runs, scaled). */
	private static final long[] PHONE_RATE = { 8L << 20, 13L << 20, 17L << 20 };
	private static final long[] DESKTOP_RATE = { 20L << 20, 30L << 20, 35L << 20 };
	/** Reading every file back costs about this much on top of the writing. */
	private static final double VERIFY_SHARE = 0.15;
	/** Above this battery temperature the build pauses, and goes on once it is down to {@link #COOL_CELSIUS}. */
	public static final float HOT_CELSIUS = 42f;
	public static final float COOL_CELSIUS = 40f;
	/** Below this battery level and without a charger the build pauses. */
	public static final int LOW_BATTERY_PERCENT = 15;
	/** The progress is trusted for the time left once this much is done. */
	private static final double MEASURED_FRACTION = 0.03;
	/** Beside the target: the folder the build reads, so a killed build can be continued. */
	public static final String SOURCE_SUFFIX = ".import-source";
	public static final String STAGING_SUFFIX = ".importing";

	private final boolean phone;
	private Phase phase = Phase.IDLE;
	private Pause pause = Pause.NONE;
	private Failure failure = Failure.NONE;
	private String failedFile = "";
	private List<GameSetup.Problem> problems = Collections.emptyList();
	private File source;
	private Plan plan;
	private long freeBytes;
	private long freeMemoryBytes;
	private int workers;
	private Progress progress;
	/** Milliseconds of building, pauses left out, and when the running stretch began (or -1). */
	private long builtMillis;
	private long runningSince = -1;
	private float temperature = Float.NaN;
	private boolean charging;
	private int batteryPercent = -1;
	private final List<String> log = new ArrayList<>();

	/** @param phone whether the build runs on a phone, which watches the battery and its heat */
	public GameImport(final boolean phone) {
		this.phone = phone;
	}

	public synchronized Phase phase() {
		return this.phase;
	}

	public synchronized Pause pause() {
		return this.pause;
	}

	public synchronized Failure failure() {
		return this.failure;
	}

	/** What is wrong with a game that is {@link Failure#BLOCKED}. */
	public synchronized List<GameSetup.Problem> problems() {
		return this.problems;
	}

	public synchronized String failedFile() {
		return this.failedFile;
	}

	public synchronized File source() {
		return this.source;
	}

	public synchronized Plan plan() {
		return this.plan;
	}

	public synchronized long freeBytes() {
		return this.freeBytes;
	}

	public synchronized long freeMemoryBytes() {
		return this.freeMemoryBytes;
	}

	public synchronized int workers() {
		return this.workers;
	}

	public synchronized Progress progress() {
		return this.progress;
	}

	public synchronized float temperature() {
		return this.temperature;
	}

	public synchronized boolean charging() {
		return this.charging;
	}

	public synchronized int batteryPercent() {
		return this.batteryPercent;
	}

	/** Whether a build is under way: running, paused, or being put in place. */
	public synchronized boolean busy() {
		return (this.phase == Phase.PLANNING) || (this.phase == Phase.RUNNING) || (this.phase == Phase.PAUSED)
				|| (this.phase == Phase.COMMITTING);
	}

	/** Whether a build has been chosen and not yet ended: from the plan being made until it is done, failed or cancelled. */
	public synchronized boolean active() {
		return busy() || (this.phase == Phase.PLANNED);
	}

	/** The source was chosen; its plan is being made. */
	public synchronized void planning(final File source) {
		this.source = source;
		this.plan = null;
		this.progress = null;
		this.failure = Failure.NONE;
		this.failedFile = "";
		this.problems = Collections.emptyList();
		this.pause = Pause.NONE;
		this.builtMillis = 0;
		this.runningSince = -1;
		this.phase = Phase.PLANNING;
		log("source " + source);
	}

	/**
	 * The plan, with what the device has: the free space where the package goes and the free memory, which decides the
	 * workers. A Reforged install is not imported here: it is read in place.
	 */
	public synchronized void planned(final Plan plan, final long freeBytes, final long freeMemoryBytes,
			final int workers) {
		this.plan = plan;
		this.freeBytes = freeBytes;
		this.freeMemoryBytes = freeMemoryBytes;
		this.workers = workers;
		log("plan " + plan.kind + " " + plan.gameVersion + " " + plan.locale + " files=" + plan.files + " bytes="
				+ plan.bytes + " done=" + plan.doneFiles + " needed=" + plan.neededBytes + " free=" + freeBytes
				+ " memory=" + freeMemoryBytes + " workers=" + workers);
		if (!"mpq".equals(plan.kind)) {
			fail(Failure.INSTALLED_GAME, "");
			return;
		}
		this.phase = Phase.PLANNED;
	}

	/** Whether the free space takes what the build still writes. */
	public synchronized boolean spaceOk() {
		return (this.plan != null) && (this.freeBytes >= this.plan.neededBytes);
	}

	/** Whether the plan can start: space for it and memory for a worker. */
	public synchronized boolean canStart() {
		return (this.phase == Phase.PLANNED) && spaceOk() && (this.workers > 0);
	}

	/** The time the whole build is expected to take on this kind of device with the planned workers, in seconds. */
	public synchronized long estimateSeconds() {
		if (this.plan == null) {
			return 0;
		}
		return estimateSeconds(Math.max(0, this.plan.bytes - this.plan.doneBytes), this.workers, this.phone);
	}

	/** Seconds to write and read back this many bytes with this many workers. */
	public static long estimateSeconds(final long bytes, final int workers, final boolean phone) {
		final long[] rates = phone ? PHONE_RATE : DESKTOP_RATE;
		final long rate = rates[Math.max(0, Math.min(rates.length, workers) - 1)];
		return Math.max(1, Math.round(((double) bytes / rate) * (1 + VERIFY_SHARE)));
	}

	/** The plan starts: the build runs, and a phone pauses it by itself while it is hot or low on battery. */
	public synchronized void start() {
		if (canStart()) {
			running();
		}
	}

	private void running() {
		this.phase = Phase.RUNNING;
		this.pause = Pause.NONE;
		this.runningSince = System.currentTimeMillis();
		log("start workers=" + this.workers);
	}

	/** The build's progress, as the runner reads it from the backend. */
	public synchronized void progressed(final Progress progress) {
		if (progress != null) {
			this.progress = progress;
		}
	}

	/**
	 * What the device says of itself while the build runs. A hot phone, or a low battery without the charger, pauses
	 * the build; it goes on by itself once the phone has cooled and the battery is charged or charging.
	 *
	 * @param celsius the battery temperature, or NaN when unknown
	 * @param percent the battery level, or -1 when unknown
	 * @return whether the build must stop now for a pause (the runner stops the backend)
	 */
	public synchronized boolean device(final float celsius, final boolean charging, final int percent) {
		this.temperature = celsius;
		this.charging = charging;
		this.batteryPercent = percent;
		if (!this.phone) {
			return false;
		}
		final boolean hot = !Float.isNaN(celsius) && (celsius > HOT_CELSIUS);
		final boolean low = !charging && (percent >= 0) && (percent < LOW_BATTERY_PERCENT);
		if (this.phase == Phase.RUNNING && (hot || low)) {
			stretchEnds();
			this.phase = Phase.PAUSED;
			this.pause = hot ? Pause.HOT : Pause.LOW_BATTERY;
			log("pause " + this.pause + " " + celsius + "C " + percent + "% charging=" + charging);
			return true;
		}
		if (this.phase == Phase.PAUSED) {
			final boolean cool = Float.isNaN(celsius) || (celsius <= COOL_CELSIUS);
			if (cool && !low) {
				log("resume " + celsius + "C " + percent + "%");
				running();
			}
			else {
				this.pause = hot || !cool ? Pause.HOT : Pause.LOW_BATTERY;
			}
		}
		return false;
	}

	private void stretchEnds() {
		if (this.runningSince >= 0) {
			this.builtMillis += System.currentTimeMillis() - this.runningSince;
			this.runningSince = -1;
		}
	}

	/** Milliseconds spent building so far, the pauses left out. */
	public synchronized long elapsedMillis() {
		return this.builtMillis + (this.runningSince >= 0 ? System.currentTimeMillis() - this.runningSince : 0);
	}

	/**
	 * Seconds the build has still to go: measured from its pace once a little of it is done, from the plan's estimate
	 * before.
	 */
	public synchronized long remainingSeconds() {
		final Progress now = this.progress;
		final double fraction = now == null ? 0 : now.fraction;
		final long elapsed = elapsedMillis();
		if ((fraction >= MEASURED_FRACTION) && (elapsed > 0)) {
			return Math.max(0, Math.round(((elapsed / 1000.0) * (1 - fraction)) / fraction));
		}
		return Math.max(0, estimateSeconds() - (elapsed / 1000));
	}

	/** The player cancels: what was written stays for "Continue". */
	public synchronized void cancel() {
		if ((this.phase == Phase.RUNNING) || (this.phase == Phase.PAUSED) || (this.phase == Phase.PLANNING)) {
			stretchEnds();
			this.phase = Phase.CANCELLED;
			log("cancelled");
		}
		else if (this.phase == Phase.PLANNED) {
			this.phase = Phase.CANCELLED;
		}
	}

	/** The package is written; it is now put in place. */
	public synchronized void written() {
		if (this.phase == Phase.RUNNING) {
			stretchEnds();
			this.phase = Phase.COMMITTING;
			log("written in " + (this.builtMillis / 1000) + " s");
		}
	}

	/** The package is the game data now. */
	public synchronized void committed() {
		if (this.phase == Phase.COMMITTING) {
			this.phase = Phase.DONE;
			log("committed");
		}
	}

	public synchronized void fail(final Failure failure, final String file) {
		stretchEnds();
		this.failure = failure;
		this.failedFile = file == null ? "" : file;
		this.phase = Phase.FAILED;
		log("failed " + failure + (this.failedFile.isEmpty() ? "" : " " + this.failedFile));
	}

	public synchronized void fail(final Failed failed) {
		this.problems = failed.problems;
		fail(failed.failure, failed.file);
	}

	/** Ends the build because its files do not fit, with the space that is free now. */
	public synchronized void failForSpace(final long freeBytes) {
		this.freeBytes = freeBytes;
		fail(Failure.NO_SPACE, "");
	}

	/** Back to the start, as after the player closed the flow. */
	public synchronized void reset() {
		this.phase = Phase.IDLE;
		this.pause = Pause.NONE;
		this.failure = Failure.NONE;
		this.failedFile = "";
		this.plan = null;
		this.progress = null;
		this.builtMillis = 0;
		this.runningSince = -1;
	}

	public synchronized void log(final String line) {
		this.log.add(line);
	}

	/** What the build did, for a problem report: versions, plan, failing path; no game content. */
	public synchronized List<String> logLines() {
		return Collections.unmodifiableList(new ArrayList<>(this.log));
	}

	// ---------------------------------------------------------------- the source and the originals

	private static final int SEARCH_DEPTH = 2;

	/**
	 * The folder of the game at or near a chosen one: itself, the nearest folder below it with war3.mpq, the first by
	 * name of several, or one the chosen folder lies in (its "Maps"); null when none.
	 */
	public static File findOldGame(final File folder) {
		if (folder == null) {
			return null;
		}
		for (int depth = 0; depth <= SEARCH_DEPTH; depth++) {
			final File found = findOldGame(folder, depth);
			if (found != null) {
				return found;
			}
		}
		File above = folder.getAbsoluteFile().getParentFile();
		for (int up = 0; (above != null) && (up < SEARCH_DEPTH); up++) {
			if (findOldGame(above, 0) != null) {
				return above;
			}
			above = above.getParentFile();
		}
		return null;
	}

	private static File findOldGame(final File folder, final int depth) {
		final File[] children = folder.listFiles();
		if (children == null) {
			return null;
		}
		Arrays.sort(children);
		for (final File child : children) {
			if (child.isFile() && "war3.mpq".equals(child.getName().toLowerCase(Locale.ROOT))) {
				return folder;
			}
		}
		if (depth > 0) {
			for (final File child : children) {
				if (child.isDirectory()) {
					final File found = findOldGame(child, depth - 1);
					if (found != null) {
						return found;
					}
				}
			}
		}
		return null;
	}

	/** The folder a build writes into before it is put in place of the target. */
	public static File staging(final File target) {
		final File absolute = target.getAbsoluteFile();
		return new File(absolute.getParentFile(), absolute.getName() + STAGING_SUFFIX);
	}

	private static File sourceNote(final File target) {
		final File absolute = target.getAbsoluteFile();
		return new File(absolute.getParentFile(), absolute.getName() + SOURCE_SUFFIX);
	}

	/** Notes beside the target which game the build reads, so a build the system killed can be continued. */
	public static void rememberSource(final File target, final File source) throws IOException {
		rememberSource(target, source.getAbsolutePath() + "\n" + sourceState(source));
	}

	/**
	 * What tells the game a build reads from the same game changed since: its archives and programs, with their sizes
	 * and times. A build is continued for the names and sizes of the files in it, which an update can leave the same.
	 */
	static String sourceState(final File source) {
		final List<String> files = new ArrayList<>();
		final File[] children = source == null ? null : source.listFiles();
		if (children != null) {
			for (final File child : children) {
				final String name = child.getName().toLowerCase(Locale.ROOT);
				if ((name.endsWith(".mpq") || name.endsWith(".exe") || name.endsWith(".dll")) && child.isFile()) {
					files.add(name + ":" + child.length() + ":" + child.lastModified());
				}
			}
		}
		Collections.sort(files);
		return String.join("|", files);
	}

	/** Whether a stopped build read this folder, and the game in it is another one now. */
	static boolean sourceChanged(final File target, final File source) {
		final String note = stoppedBuildNote(target);
		final int line = note == null ? -1 : note.indexOf('\n');
		return (line > 0) && note.substring(0, line).equals(source.getAbsolutePath())
				&& isListed(source) && !note.substring(line + 1).equals(sourceState(source));
	}

	/** Whether what a stopped build wrote may be used for a build that reads this folder. */
	static boolean continuesFrom(final File target, final File source) {
		final String note = stoppedBuildNote(target);
		final int line = note == null ? -1 : note.indexOf('\n');
		return (line <= 0) || !isListed(source) || note.substring(line + 1).equals(sourceState(source));
	}

	/** A folder on a card that is not there yet has not changed. */
	private static boolean isListed(final File source) {
		return (source != null) && (source.listFiles() != null);
	}

	/**
	 * The same for a game that has no folder path: the reference (a document tree's address) is noted as it is, and
	 * {@link #stoppedBuildReference} gives it back.
	 */
	public static void rememberSource(final File target, final String reference) throws IOException {
		final File note = sourceNote(target);
		note.getParentFile().mkdirs();
		AtomicFileWrite.sweep(note, ".tmp");
		AtomicFileWrite.write(note, reference.getBytes(StandardCharsets.UTF_8));
	}

	/** The game folder a stopped build into the target was reading, while its written files are still there; else null. */
	public static File stoppedBuild(final File target) {
		final String note = stoppedBuildNote(target);
		if ((note == null) || isReference(note)) {
			return null;
		}
		final int line = note.indexOf('\n');
		return new File(line < 0 ? note : note.substring(0, line));
	}

	/** What a stopped build read through a reference instead of a folder path; null for a folder or no stopped build. */
	public static String stoppedBuildReference(final File target) {
		final String note = stoppedBuildNote(target);
		return (note != null) && isReference(note) ? note : null;
	}

	private static boolean isReference(final String note) {
		return note.startsWith("content://");
	}

	private static String stoppedBuildNote(final File target) {
		final File note = sourceNote(target);
		// A build that another program is writing is not a stopped one.
		if (!note.isFile() || !staging(target).isDirectory() || ProgramLock.isHeldElsewhere(target)) {
			return null;
		}
		try {
			final String text = new String(Files.readAllBytes(note.toPath()), StandardCharsets.UTF_8).trim();
			return text.isEmpty() ? null : text;
		}
		catch (final IOException e) {
			return null;
		}
	}

	/** Forgets the build: its note, and with discard also the files it wrote. */
	public static void forget(final File target, final boolean discard) {
		sourceNote(target).delete();
		if (discard) {
			DataPackage.deleteTree(staging(target));
		}
	}

	/**
	 * The player's original files the package now replaces, which may be deleted to free the space: the game's archives
	 * directly in its folder. Its maps, saves and other files stay. None when the folder is or holds the target.
	 */
	public static List<File> originals(final File source, final File target) {
		final List<File> found = new ArrayList<>();
		final File[] children = source == null ? null : source.listFiles();
		if (children == null) {
			return found;
		}
		final String sourcePath = source.getAbsolutePath() + File.separator;
		final String targetPath = target.getAbsolutePath() + File.separator;
		if (targetPath.startsWith(sourcePath) || sourcePath.startsWith(targetPath)) {
			return found;
		}
		for (final File child : children) {
			if (child.isFile() && child.getName().toLowerCase(Locale.ROOT).endsWith(".mpq")) {
				found.add(child);
			}
		}
		Collections.sort(found);
		return found;
	}

	public static long bytesOf(final List<File> files) {
		long bytes = 0;
		for (final File file : files) {
			bytes += file.length();
		}
		return bytes;
	}

	/** Deletes the originals; returns the bytes freed. Only ever on the player's word. */
	public static long deleteOriginals(final List<File> files) {
		long freed = 0;
		for (final File file : files) {
			final long size = file.length();
			if (file.delete()) {
				freed += size;
			}
		}
		return freed;
	}
}
