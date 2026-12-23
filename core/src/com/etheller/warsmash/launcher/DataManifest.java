package com.etheller.warsmash.launcher;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.zip.CRC32;

import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.ProgramLock;

/**
 * What a game data package says of itself. A package of format 2 has "w3-package.txt" (format, packer, stage rules,
 * source, version, edition, language, features, file count and the checksum of its file list) beside
 * "w3-package-files.txt", which lists every file with its size and CRC; an older package has only the packer's marker,
 * which names the tool, the version, the language and the file count. Both are read the same way, so a folder from
 * either packer is described alike; the fields an old marker lacks are empty.
 */
public final class DataManifest {
	public static final String MANIFEST = "w3-package.txt";
	public static final String FILE_LIST = "w3-package-files.txt";
	/** The files of an old package still to be deleted; kept until the last one is gone. */
	public static final String PENDING_REMOVAL = "w3-package-old.txt";
	private static final Object REMOVAL_LOCK = new Object();
	/** The newest package format this engine reads; a package of a higher one needs a newer app. */
	public static final int KNOWN_FORMAT = 2;
	/** The format of a folder with only the old marker. */
	public static final int MARKER_FORMAT = 1;

	public static final String FEATURE_REFORGED_UI = "reforgedUI";
	public static final String FEATURE_ACHIEVEMENTS = "achievements";
	public static final String FEATURE_REFORGED_CAMPAIGN = "reforgedCampaign";
	public static final String FEATURE_MOVIES = "movies";
	/** A manifest of a package folder that holds the game data itself; what a manifest without a kind is. */
	public static final String KIND_PACKAGE = "package";
	/** A manifest that only points at the player's own CASC game, which the engine reads in place. */
	public static final String KIND_POINTER = "pointer";
	public static final String EDITION_ROC = "roc";
	public static final String EDITION_ROC_TFT = "roc+tft";

	/** What a check of the package against its files and this app found. */
	public enum State {
		/** The files are those the manifest lists, made by rules this app knows. */
		OK,
		/**
		 * Usable, but a stage of the app's packer writes other files now: the package can be made again. For a pointer
		 * (detail "game"): the game's launcher updated the game since it was checked, so check it again.
		 */
		STAGE_OUTDATED,
		/** Not usable: a format this app does not read, or files missing or changed. */
		UNUSABLE
	}

	/** Why a package is not usable. */
	public enum Problem {
		NONE,
		/** Made by a newer packer than this app reads. */
		FORMAT_TOO_NEW,
		/** The file list is missing or does not match the manifest's checksum or count. */
		FILE_LIST,
		/** A listed file is missing or has another size. */
		FILE_MISSING,
		/** A listed file has another CRC. */
		FILE_CHANGED,
		/** A pointer's game folder is gone or no longer holds a game. */
		GAME_MOVED,
		/** A pointer without a readable location. */
		POINTER_BROKEN
	}

	/** The outcome of {@link #check}. */
	public static final class Check {
		public final State state;
		public final Problem problem;
		/** The file concerned, or the stages that are out of date ("classic"), or empty. */
		public final String detail;

		Check(final State state, final Problem problem, final String detail) {
			this.state = state;
			this.problem = problem;
			this.detail = detail;
		}
	}

	private final Map<String, String> fields;
	public final int format;
	/** "w3-packer 0.1.0", or empty for an old marker. */
	public final String packer;
	public final String tool;
	/** The version of each stage the package was made with: "classic" to 1. */
	public final Map<String, Integer> rules;
	/** "mpq" or "casc", or empty when not said. */
	public final String source;
	public final String gameVersion;
	public final String sourceBuild;
	/** {@link #EDITION_ROC} or {@link #EDITION_ROC_TFT}, or empty when not said. */
	public final String edition;
	public final String locale;
	public final Set<String> features;
	public final String profile;
	/** Every file of the package, the list, the manifest and the marker included; -1 when not said. */
	public final int entries;
	/** "crc32:fbdea1c6", or empty. */
	public final String checksum;
	/** {@link #KIND_PACKAGE} or {@link #KIND_POINTER}. */
	public final String kind;
	/** Where the game is, for a pointer; empty otherwise. */
	public final String location;
	/** The CASC build key the game had when checked; empty when not said. */
	public final String buildKey;
	/** The languages whose files are on this device, as the game was checked. */
	public final List<String> locales;
	/** The graphics sets the game holds ("sd", "hd", "de"). */
	public final Set<String> sets;
	/** How far the game was verified ("quick", "sample", "full"), or empty. */
	public final String verified;

	private DataManifest(final Map<String, String> fields, final boolean markerOnly) {
		this.fields = fields;
		this.format = markerOnly ? MARKER_FORMAT : number(fields.get("format"), Integer.MAX_VALUE);
		this.packer = text(fields.get("packer"));
		this.tool = text(fields.get("tool"));
		this.rules = rules(text(fields.get("rules")));
		this.source = text(fields.get("source")).toLowerCase(Locale.ROOT);
		this.gameVersion = text(fields.get("gameVersion"));
		this.sourceBuild = text(fields.get("sourceBuild"));
		this.edition = text(fields.get("edition")).toLowerCase(Locale.ROOT);
		this.locale = text(fields.get("locale"));
		final Set<String> features = new LinkedHashSet<>();
		for (final String feature : text(fields.get("features")).split(",")) {
			if (!feature.trim().isEmpty()) {
				features.add(feature.trim());
			}
		}
		this.features = Collections.unmodifiableSet(features);
		this.profile = text(fields.get("profile"));
		this.entries = number(fields.get("entries"), -1);
		this.checksum = text(fields.get("checksum"));
		this.kind = KIND_POINTER.equalsIgnoreCase(text(fields.get("kind"))) ? KIND_POINTER : KIND_PACKAGE;
		this.location = text(fields.get("location"));
		this.buildKey = text(fields.get("buildKey"));
		this.locales = Collections.unmodifiableList(list(fields.get("locales")));
		this.sets = Collections.unmodifiableSet(new LinkedHashSet<>(list(fields.get("sets"))));
		this.verified = text(fields.get("verified")).toLowerCase(Locale.ROOT);
	}

	private static List<String> list(final String value) {
		final List<String> items = new ArrayList<>();
		for (final String item : text(value).split(",")) {
			if (!item.trim().isEmpty()) {
				items.add(item.trim());
			}
		}
		return items;
	}

	/** Whether the folder only points at the player's CASC game instead of holding game data. */
	public boolean isPointer() {
		return KIND_POINTER.equals(this.kind);
	}

	/** The manifest of a folder, or its old marker; null when the folder has neither. */
	public static DataManifest read(final File folder) {
		final File manifest = new File(folder, MANIFEST);
		try {
			if (manifest.isFile()) {
				try (InputStream in = new FileInputStream(manifest)) {
					return parse(in, false);
				}
			}
			final File marker = new File(folder, DataPackage.MARKER);
			if (marker.isFile()) {
				try (InputStream in = new FileInputStream(marker)) {
					return parse(in, true);
				}
			}
		}
		catch (final IOException e) {
			return null;
		}
		return null;
	}

	/** A manifest's text ("key=value" lines); markerOnly for the old marker, which says no format. */
	public static DataManifest parse(final InputStream in, final boolean markerOnly) throws IOException {
		final Map<String, String> fields = new LinkedHashMap<>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line = reader.readLine(); line != null; line = reader.readLine()) {
				final int equals = line.indexOf('=');
				if (equals > 0) {
					final String key = line.substring(0, equals).trim();
					if (!fields.containsKey(key)) {
						fields.put(key, line.substring(equals + 1).trim());
					}
				}
			}
		}
		return new DataManifest(fields, markerOnly);
	}

	private static String text(final String value) {
		return value == null ? "" : value;
	}

	private static int number(final String value, final int otherwise) {
		try {
			return value == null ? otherwise : Integer.parseInt(value.trim());
		}
		catch (final NumberFormatException e) {
			return otherwise;
		}
	}

	/** "classic=7,strings=3" as stage to number; a stage without a number is left out. */
	public static Map<String, Integer> rules(final String text) {
		final Map<String, Integer> rules = new LinkedHashMap<>();
		for (final String part : text.split(",")) {
			final int equals = part.indexOf('=');
			if (equals > 0) {
				final int number = number(part.substring(equals + 1), -1);
				if (number >= 0) {
					rules.put(part.substring(0, equals).trim(), number);
				}
			}
		}
		return Collections.unmodifiableMap(rules);
	}

	/** Any field by its name, as written; empty when it is not there. */
	public String field(final String name) {
		return text(this.fields.get(name));
	}

	public boolean hasFeature(final String feature) {
		return this.features.contains(feature);
	}

	/** Whether the package says it holds Reign of Chaos only, without the Frozen Throne. */
	public boolean isReignOfChaosOnly() {
		return EDITION_ROC.equals(this.edition);
	}

	/** Whether this engine reads packages of this format. */
	public boolean formatKnown() {
		return this.format <= KNOWN_FORMAT;
	}

	/**
	 * The stages the app's packer writes differently now: those whose number in the app's rules is higher than the
	 * package's, or that the package does not name. An old marker names none, so it is not judged by its stages.
	 */
	public List<String> outdatedStages(final String bundledRules) {
		final List<String> outdated = new ArrayList<>();
		if (this.format < KNOWN_FORMAT) {
			return outdated;
		}
		for (final Map.Entry<String, Integer> stage : rules(bundledRules).entrySet()) {
			final Integer made = this.rules.get(stage.getKey());
			if ((made == null) || (made < stage.getValue())) {
				outdated.add(stage.getKey());
			}
		}
		return outdated;
	}

	/**
	 * Checks the package against its files and the app's packer: the format, the file list against the manifest's
	 * checksum and count, every listed file's size, and with deep also its CRC; then the stage rules. An old marker has
	 * no file list and is checked by its format only.
	 */
	public Check check(final File folder, final String bundledRules, final boolean deep) {
		if (!formatKnown()) {
			return new Check(State.UNUSABLE, Problem.FORMAT_TOO_NEW, Integer.toString(this.format));
		}
		if (isPointer()) {
			final GamePointer.State state = GamePointer.check(folder);
			switch (state) {
			case OK:
				return new Check(State.OK, Problem.NONE, "");
			case UPDATED:
				return new Check(State.STAGE_OUTDATED, Problem.NONE, "game");
			case MOVED:
				return new Check(State.UNUSABLE, Problem.GAME_MOVED, this.location);
			default:
				return new Check(State.UNUSABLE, Problem.POINTER_BROKEN, MANIFEST);
			}
		}
		if (this.format >= KNOWN_FORMAT) {
			final Check files = checkFiles(folder, deep);
			if (files != null) {
				return files;
			}
		}
		final List<String> outdated = outdatedStages(bundledRules);
		if (!outdated.isEmpty()) {
			return new Check(State.STAGE_OUTDATED, Problem.NONE, String.join(",", outdated));
		}
		return new Check(State.OK, Problem.NONE, "");
	}

	private Check checkFiles(final File folder, final boolean deep) {
		final byte[] list;
		try {
			list = Files.readAllBytes(new File(folder, FILE_LIST).toPath());
		}
		catch (final IOException e) {
			return new Check(State.UNUSABLE, Problem.FILE_LIST, FILE_LIST);
		}
		final CRC32 crc = new CRC32();
		crc.update(list, 0, list.length);
		if (!this.checksum.isEmpty()
				&& !this.checksum.equalsIgnoreCase(String.format(Locale.ROOT, "crc32:%08x", crc.getValue()))) {
			return new Check(State.UNUSABLE, Problem.FILE_LIST, FILE_LIST);
		}
		int listed = 0;
		final String text = new String(list, StandardCharsets.UTF_8);
		for (final String raw : text.split("\n")) {
			final String line = raw.trim();
			if (line.isEmpty()) {
				continue;
			}
			// A path may hold spaces; the size and the CRC are the last two fields.
			final int crcAt = line.lastIndexOf(' ');
			final int sizeAt = crcAt > 0 ? line.lastIndexOf(' ', crcAt - 1) : -1;
			if (sizeAt <= 0) {
				return new Check(State.UNUSABLE, Problem.FILE_LIST, FILE_LIST);
			}
			final String path = line.substring(0, sizeAt);
			listed++;
			final File file = new File(folder, path);
			final long size;
			try {
				size = Long.parseLong(line.substring(sizeAt + 1, crcAt));
			}
			catch (final NumberFormatException e) {
				return new Check(State.UNUSABLE, Problem.FILE_LIST, FILE_LIST);
			}
			if (!file.isFile() || (file.length() != size)) {
				return new Check(State.UNUSABLE, Problem.FILE_MISSING, path);
			}
			if (deep && !line.substring(crcAt + 1).equalsIgnoreCase(crcOf(file))) {
				return new Check(State.UNUSABLE, Problem.FILE_CHANGED, path);
			}
		}
		// The count takes in the list, the manifest and the marker besides the listed files.
		if ((this.entries >= 0) && (this.entries != (listed + 3))) {
			return new Check(State.UNUSABLE, Problem.FILE_LIST, listed + 3 + " / " + this.entries);
		}
		return null;
	}

	/**
	 * The files a package folder's own list names (paths relative to the folder), read before something else is written
	 * over its manifest; empty for a folder without a package list, a pointer, or an old marker, which lists nothing.
	 */
	public static List<String> listedFiles(final File folder) {
		final DataManifest manifest = read(folder);
		final List<String> paths = new ArrayList<>();
		if ((manifest == null) || manifest.isPointer() || (manifest.format < KNOWN_FORMAT)) {
			return paths;
		}
		final String text;
		try {
			text = new String(Files.readAllBytes(new File(folder, FILE_LIST).toPath()), StandardCharsets.UTF_8);
		}
		catch (final IOException e) {
			return paths;
		}
		for (final String raw : text.split("\n")) {
			final String line = raw.trim();
			final int crcAt = line.lastIndexOf(' ');
			final int sizeAt = crcAt > 0 ? line.lastIndexOf(' ', crcAt - 1) : -1;
			if (sizeAt > 0) {
				paths.add(line.substring(0, sizeAt));
			}
		}
		return paths;
	}

	/**
	 * Deletes the listed files of a package folder, its file list and its old marker, and the folders that this leaves
	 * empty; anything else in the folder (graphics sets, the player's files) and anything a listed path would lead out of
	 * the folder to is left alone. The new manifest is kept.
	 *
	 * @return how many files were deleted
	 */
	public static int removePackageFiles(final File folder, final List<String> listed) {
		return removePackageFiles(folder, listed, line -> System.err.println("DataManifest: " + line));
	}

	/**
	 * The same, but the list is kept in the folder until the last file is gone, so a build the system kills in the
	 * middle of it is finished by {@link #resumePackageRemoval} at the next start; a symbolic link in the list is
	 * deleted itself and never followed out of the folder.
	 */
	public static int removePackageFiles(final File folder, final List<String> listed, final Consumer<String> log) {
		synchronized (REMOVAL_LOCK) {
			return removeListed(folder, listed, log);
		}
	}

	private static int removeListed(final File folder, final List<String> listed, final Consumer<String> log) {
		final Path root;
		try {
			root = folder.getCanonicalFile().toPath();
		}
		catch (final IOException e) {
			return 0;
		}
		final File pending = new File(folder, PENDING_REMOVAL);
		final List<String> own = new ArrayList<>(listed);
		try {
			AtomicFileWrite.sweep(pending, ".tmp");
			AtomicFileWrite.write(pending, String.join("\n", own).getBytes(StandardCharsets.UTF_8));
		}
		catch (final IOException e) {
			log.accept("the list of the old package could not be kept: " + e);
		}
		own.add(FILE_LIST);
		own.add(DataPackage.MARKER);
		int removed = 0;
		for (final String path : own) {
			if (MANIFEST.equals(path) || PENDING_REMOVAL.equals(path)) {
				continue;
			}
			final File file = new File(folder, path);
			final Path inside;
			try {
				// The folder the file is in is resolved, the file itself is not: a link is deleted, never what it points to.
				final File parent = file.getParentFile();
				inside = parent == null ? file.toPath() : parent.getCanonicalFile().toPath().resolve(file.getName());
			}
			catch (final IOException e) {
				continue;
			}
			final boolean isLink = Files.isSymbolicLink(inside);
			if (!inside.startsWith(root) || inside.equals(root) || !(isLink || Files.isRegularFile(inside))
					|| !inside.toFile().delete()) {
				continue;
			}
			removed++;
			for (File parent = inside.toFile().getParentFile(); (parent != null) && !parent.equals(root.toFile())
					&& parent.delete(); parent = parent.getParentFile()) {
				// an empty folder of the package is gone; the first one that is not empty ends the walk
			}
		}
		pending.delete();
		log.accept("old package files removed: " + removed + " of " + own.size());
		return removed;
	}

	/**
	 * Held while old package files are deleted. A build's planning waits on it before it reads the folder, so a removal
	 * that started before the build cannot delete what the build writes, and one that starts after it sees the build.
	 */
	public static void awaitRemoval() {
		synchronized (REMOVAL_LOCK) {
			// nothing to do: waiting for a running removal to end is the point
		}
	}

	/** Finishes a removal a killed process left: the files its kept list names, if the folder is no package's now. */
	public static int resumePackageRemoval(final File folder, final Consumer<String> log) {
		return resumePackageRemoval(folder, log, () -> false);
	}

	/**
	 * Finishes the removal on a thread of its own, when one is kept in the folder.
	 *
	 * @param importActive whether a build of the folder is under way; it is asked while no other removal runs
	 */
	public static void resumePackageRemovalInBackground(final File folder, final Consumer<String> log,
			final BooleanSupplier importActive) {
		if (!new File(folder, PENDING_REMOVAL).isFile()) {
			return;
		}
		final Thread thread = new Thread(() -> resumePackageRemoval(folder, log, importActive), "PackageRemoval");
		thread.setDaemon(true);
		thread.start();
	}

	/** The same, left alone when a build is under way: the build's files and the old package's may share names. */
	public static int resumePackageRemoval(final File folder, final Consumer<String> log,
			final BooleanSupplier importActive) {
		synchronized (REMOVAL_LOCK) {
			if (importActive.getAsBoolean()) {
				return 0;
			}
			try (ProgramLock lock = ProgramLock.tryTake(folder)) {
				return lock == null ? 0 : resumeListed(folder, log);
			}
		}
	}

	private static int resumeListed(final File folder, final Consumer<String> log) {
		final File pending = new File(folder, PENDING_REMOVAL);
		if (!pending.isFile()) {
			return 0;
		}
		final List<String> listed = new ArrayList<>();
		try {
			for (final String line : new String(Files.readAllBytes(pending.toPath()), StandardCharsets.UTF_8).split("\n")) {
				if (!line.trim().isEmpty()) {
					listed.add(line.trim());
				}
			}
		}
		catch (final IOException e) {
			return 0;
		}
		// A folder that holds a package again (its own list) is not the one the list was kept for.
		final DataManifest manifest = read(folder);
		if ((manifest != null) && !manifest.isPointer() && (manifest.format >= KNOWN_FORMAT)) {
			pending.delete();
			return 0;
		}
		log.accept("finishing an interrupted removal of the old package");
		return removeListed(folder, listed, log);
	}

	private static String crcOf(final File file) {
		final CRC32 crc = new CRC32();
		final byte[] buffer = new byte[1 << 16];
		try (InputStream in = new FileInputStream(file)) {
			for (int read = in.read(buffer); read != -1; read = in.read(buffer)) {
				crc.update(buffer, 0, read);
			}
		}
		catch (final IOException e) {
			return "";
		}
		return String.format(Locale.ROOT, "%08x", crc.getValue());
	}
}
