package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.etheller.warsmash.util.AtomicFileWrite;

/**
 * A problem report made with Report a Bug: one zip for a GitHub issue with what the game ran on, the session logs, the
 * crash logs, the replay of the latest game with the moments the player marked in it and the screenshot of the last
 * one, and the player's map and newest save when they fit. The zip stays within {@link #LIMIT}, the size GitHub takes
 * as an attachment: what does not fit is left out, the largest optional parts first, and the report's own text says so.
 * Paths that name the player (a home folder, a phone's storage) are cut out of every text. Nothing is sent: the
 * platform hands the file to the player, who decides where it goes.
 */
public final class ProblemReport {
	/** The largest report; GitHub takes attachments up to 25 MB. */
	public static final long LIMIT = 24L << 20;
	/** Room kept for the report's own text, written last. */
	private static final long INFO_ROOM = 256 << 10;
	/** What one more entry of the zip costs beyond its data. */
	private static final long ENTRY_ROOM = 1 << 10;
	/** The end of a longer crash log is kept. */
	public static final int CRASH_LIMIT = 1 << 20;
	/** How many reports stay in the folder they are written to; the older ones are deleted. */
	public static final int KEEP = 3;
	public static final String INFO = "report.txt";
	public static final String REPLAY = "replay.wsr";
	public static final String MARKS = "marks.txt";
	public static final String AI_TRACE = "ai-trace.txt";
	public static final String UNRECORDED_MARKS = "marks-unrecorded.txt";
	public static final String SCREENSHOT = "screenshot.jpg";
	public static final String SESSION_FOLDER = "sessions/";
	public static final String CRASH_FOLDER = "crash/";
	public static final String SCRIPT_FOLDER = "script/";
	public static final String MAP_FOLDER = "map/";
	public static final String SAVE_FOLDER = "save/";
	private static final String PREFIX = "bug-report-";
	private static final String SUFFIX = ".zip";
	private static final DateTimeFormatter NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);
	private static final DateTimeFormatter TEXT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z",
			Locale.ROOT);
	private static final Pattern WINDOWS_HOME = Pattern.compile("(?i)\\b[a-z]:[\\\\/]+(?:users|documents and settings)[\\\\/]+[^\\\\/\\r\\n\"'<>|:*?]+");
	private static final Pattern UNIX_HOME = Pattern.compile("(?<![\\w.])/(?:home|Users)/[^/\\s\"']+");
	private static final Pattern PHONE_STORAGE = Pattern.compile("(?<![\\w.])/(?:storage/emulated/\\d+|sdcard|mnt/sdcard|storage/self/primary)(?=/|\\b)");
	private static final Pattern CARD_STORAGE = Pattern.compile("(?<![\\w.])/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}");
	private static final Pattern APP_FILES = Pattern.compile("(?<![\\w.])/data/(?:user/\\d+|data)/[^/\\s\"']+");
	private static final Pattern MAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");

	/** What goes into a report; any file may be null when there is none. */
	public static final class Request {
		public long time;
		/** Facts about the build, the device and the game, in the order they are listed: name to value. */
		public final Map<String, String> facts = new LinkedHashMap<>();
		public File replay;
		/** The moments marked in the replay's game. */
		public File marks;
		/** The moments marked in a later game that has no replay (a campaign mission). */
		public File unrecordedMarks;
		/** The screenshot of the moment marked last. */
		public File screenshot;
		/** What the game's computer players did up to the moment marked last. */
		public File aiTrace;
		/** The session logs, newest first. */
		public final List<File> sessionLogs = new ArrayList<>();
		/** The crash logs, newest first. */
		public final List<File> crashLogs = new ArrayList<>();
		/** The logs of the map scripts' errors, newest first; the newest goes in. */
		public final List<File> scriptLogs = new ArrayList<>();
		public File map;
		/** The file name of the game's map when it is one of the game data, which is not sent; else null. */
		public String dataMap;
		/** The newest save: of the game's map when the game was chosen or marked, else of any. */
		public File save;
	}

	/** A written report: the zip and, for the player, what went in and what stayed out. */
	public static final class Result {
		public final File file;
		public final long size;
		public final List<String> included;
		public final List<String> leftOut;
		/** A short text to paste into a GitHub issue, with the questions it should answer. */
		public final String issueText;

		Result(final File file, final List<String> included, final List<String> leftOut, final String issueText) {
			this.file = file;
			this.size = file.length();
			this.included = included;
			this.leftOut = leftOut;
			this.issueText = issueText;
		}
	}

	private ProblemReport() {
	}

	/** The name of a report written at this time, which sorts by time. */
	public static String fileName(final long timeMillis, final ZoneId zone) {
		return PREFIX + NAME_TIME.format(Instant.ofEpochMilli(timeMillis).atZone(zone)) + SUFFIX;
	}

	/** Whether the name is one of a report, with no folder in it (a share provider serves only these). */
	public static boolean isReport(final String name) {
		return (name != null) && name.startsWith(PREFIX) && name.endsWith(SUFFIX) && (name.indexOf('/') < 0)
				&& (name.indexOf('\\') < 0) && (name.length() > (PREFIX.length() + SUFFIX.length()));
	}

	/**
	 * Writes the report into the folder, beside the newest {@link #KEEP} - 1 earlier ones; the zip appears under its
	 * name only when it is complete.
	 */
	public static Result write(final Request request, final File folder, final ZoneId zone) throws IOException {
		if (!folder.isDirectory() && !folder.mkdirs()) {
			throw new IOException("The folder " + folder + " cannot be made");
		}
		final File file = new File(folder, fileName(request.time, zone));
		final File part = AtomicFileWrite.temporary(file, ".part");
		final List<String> included = new ArrayList<>();
		final List<String> leftOut = new ArrayList<>();
		try (OutputStream out = new FileOutputStream(part)) {
			write(request, out, zone, included, leftOut);
		}
		catch (final IOException | RuntimeException e) {
			part.delete();
			throw e;
		}
		file.delete();
		if (!part.renameTo(file)) {
			part.delete();
			throw new IOException("The report could not be named " + file.getName());
		}
		final List<String> reports = new ArrayList<>();
		final String[] names = folder.list();
		if (names != null) {
			for (final String name : names) {
				if (isReport(name)) {
					reports.add(name);
				}
			}
		}
		reports.sort(null);
		for (int i = 0; i < (reports.size() - KEEP); i++) {
			new File(folder, reports.get(i)).delete();
		}
		return new Result(file, included, leftOut, issueText(request, file.getName(), file.length(), leftOut));
	}

	/**
	 * Writes the zip.
	 *
	 * @param included gets a line for each part that went in
	 * @param leftOut  gets a line for each part that was found but stayed out, with the reason
	 */
	public static void write(final Request request, final OutputStream output, final ZoneId zone,
			final List<String> included, final List<String> leftOut) throws IOException {
		write(request, output, zone, included, leftOut, LIMIT);
	}

	static void write(final Request request, final OutputStream output, final ZoneId zone,
			final List<String> included, final List<String> leftOut, final long limit) throws IOException {
		final Counted counted = new Counted(output);
		final Zip zip = new Zip(new ZipOutputStream(counted), counted, limit - INFO_ROOM, included, leftOut);
		int crashes = 0;
		for (final File crash : request.crashLogs) {
			if (crash.isFile()) {
				zip.text(CRASH_FOLDER + safeName(crash.getName()), tail(read(crash), CRASH_LIMIT),
						"Crash log " + crash.getName());
				crashes++;
			}
		}
		if (crashes == 0) {
			leftOut.add("Crash logs: none were written");
		}
		for (final File script : request.scriptLogs) {
			if (script.isFile()) {
				zip.text(SCRIPT_FOLDER + safeName(script.getName()), tail(read(script), CRASH_LIMIT),
						"Script log " + script.getName());
				break;
			}
		}
		final List<File> sessions = new ArrayList<>();
		for (final File session : request.sessionLogs) {
			if (session.isFile()) {
				sessions.add(session);
			}
		}
		if (sessions.isEmpty()) {
			leftOut.add("Session logs: none are kept (Keep session logs is off, or nothing was logged yet)");
		}
		else {
			// The newest session is the one the bug was seen in; the earlier ones follow the game's own parts.
			zip.text(SESSION_FOLDER + safeName(sessions.get(0).getName()), read(sessions.get(0)),
					"Session log " + sessions.get(0).getName() + " (newest)");
		}
		if ((request.marks != null) && request.marks.isFile()) {
			zip.text(MARKS, read(request.marks), "Marked moments");
		}
		if ((request.unrecordedMarks != null) && request.unrecordedMarks.isFile()) {
			zip.text(UNRECORDED_MARKS, read(request.unrecordedMarks), "Marked moments of a game without a replay");
		}
		if ((request.aiTrace != null) && request.aiTrace.isFile()) {
			zip.text(AI_TRACE, read(request.aiTrace), "AI trace of the last marked moment");
		}
		if ((request.screenshot != null) && request.screenshot.isFile()) {
			zip.file(SCREENSHOT, request.screenshot, "Screenshot of the last marked moment");
		}
		if (request.replay == null) {
			leftOut.add("Replay: no replay was found (campaign missions and loaded saves are not recorded)");
		}
		else if (!request.replay.isFile()) {
			leftOut.add("Replay: " + request.replay.getName() + " is gone");
		}
		else {
			zip.file(REPLAY, request.replay, "Replay " + request.replay.getName());
		}
		for (int i = 1; i < sessions.size(); i++) {
			zip.text(SESSION_FOLDER + safeName(sessions.get(i).getName()), read(sessions.get(i)),
					"Session log " + sessions.get(i).getName());
		}
		// The player's own files go in last, the smaller first, so that the larger is the one left out.
		final List<File> own = new ArrayList<>();
		final List<String> ownFolders = new ArrayList<>();
		final List<String> ownLabels = new ArrayList<>();
		if ((request.map != null) && request.map.isFile()) {
			own.add(request.map);
			ownFolders.add(MAP_FOLDER);
			ownLabels.add("Map");
		}
		else if (request.dataMap != null) {
			leftOut.add("Map: " + request.dataMap + " is part of the game data, not included");
		}
		if ((request.save != null) && request.save.isFile()) {
			final int at = own.isEmpty() || (request.save.length() >= own.get(0).length()) ? own.size() : 0;
			own.add(at, request.save);
			ownFolders.add(at, SAVE_FOLDER);
			ownLabels.add(at, "Latest save");
		}
		for (int i = 0; i < own.size(); i++) {
			zip.file(ownFolders.get(i) + safeName(own.get(i).getName()), own.get(i),
					ownLabels.get(i) + " " + own.get(i).getName());
		}
		zip.zip.putNextEntry(new ZipEntry(INFO));
		zip.zip.write(info(request, zone, included, leftOut).getBytes(StandardCharsets.UTF_8));
		zip.zip.closeEntry();
		zip.zip.finish();
		output.flush();
	}

	/** The zip as it is written, with the room it has left. */
	private static final class Zip {
		final ZipOutputStream zip;
		private final Counted counted;
		private final long room;
		private final List<String> included;
		private final List<String> leftOut;

		Zip(final ZipOutputStream zip, final Counted counted, final long room, final List<String> included,
				final List<String> leftOut) {
			this.zip = zip;
			this.counted = counted;
			this.room = room;
			this.included = included;
			this.leftOut = leftOut;
		}

		/** Whether a part this large surely fits: the zip never stores it larger than it is. */
		private boolean fits(final long length, final String label) throws IOException {
			this.zip.flush();
			if ((this.counted.count + length + ENTRY_ROOM) <= this.room) {
				return true;
			}
			this.leftOut.add(label + ": " + megabytes(length) + ", would make the report larger than "
					+ megabytes(LIMIT));
			return false;
		}

		void text(final String name, final byte[] bytes, final String label) throws IOException {
			final byte[] clean = scrub(new String(bytes, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
			if (!fits(clean.length, label)) {
				return;
			}
			this.zip.putNextEntry(new ZipEntry(name));
			this.zip.write(clean);
			this.zip.closeEntry();
			this.included.add(label);
		}

		void file(final String name, final File file, final String label) throws IOException {
			if (!fits(file.length(), label)) {
				// Size and hash let us find the very same version of the file ourselves.
				final int last = this.leftOut.size() - 1;
				this.leftOut.set(last, this.leftOut.get(last) + " (" + file.length() + " bytes, SHA-1 " + sha1(file)
						+ ")");
				return;
			}
			this.zip.putNextEntry(new ZipEntry(name));
			try (InputStream in = new FileInputStream(file)) {
				final byte[] buffer = new byte[1 << 16];
				int read;
				while ((read = in.read(buffer)) != -1) {
					this.zip.write(buffer, 0, read);
				}
			}
			this.zip.closeEntry();
			this.included.add(label);
		}
	}

	/** Counts what reaches the file. */
	private static final class Counted extends FilterOutputStream {
		long count;

		Counted(final OutputStream out) {
			super(out);
		}

		@Override
		public void write(final int b) throws IOException {
			this.out.write(b);
			this.count++;
		}

		@Override
		public void write(final byte[] b, final int off, final int len) throws IOException {
			this.out.write(b, off, len);
			this.count += len;
		}
	}

	/**
	 * The text with what could name the player cut out: home folders, a phone's storage and the app's own folder become
	 * placeholders, mail addresses go.
	 */
	public static String scrub(final String text) {
		String clean = text;
		final String home = System.getProperty("user.home");
		if ((home != null) && (home.length() > 3)) {
			clean = clean.replace(home, "<HOME>");
		}
		clean = WINDOWS_HOME.matcher(clean).replaceAll("<HOME>");
		clean = UNIX_HOME.matcher(clean).replaceAll("<HOME>");
		clean = PHONE_STORAGE.matcher(clean).replaceAll("<STORAGE>");
		clean = CARD_STORAGE.matcher(clean).replaceAll("<CARD>");
		clean = APP_FILES.matcher(clean).replaceAll("<APP>");
		clean = MAIL.matcher(clean).replaceAll("<mail>");
		return clean;
	}

	/** A folder as the player may be shown it: the home folder as ~ (the user's name stays out of a screenshot). */
	public static String shownPath(final File file) {
		final String path = file.getAbsolutePath();
		final String home = System.getProperty("user.home");
		if ((home != null) && (home.length() > 3) && path.startsWith(home)) {
			return "~" + path.substring(home.length());
		}
		return path;
	}

	/** The text to paste into a GitHub issue: what the report is about, and what the player is asked to add. */
	static String issueText(final Request request, final String fileName, final long size,
			final List<String> leftOut) {
		final StringBuilder out = new StringBuilder(512);
		out.append("**Version:** ").append(fact(request, "App version")).append(" (")
				.append(fact(request, "Commit")).append(")\n");
		out.append("**Device:** ").append(fact(request, "Device"));
		final String android = request.facts.get("Android");
		if (android != null) {
			out.append(", Android ").append(android);
		}
		out.append('\n');
		out.append("**Map:** ").append(scrub(fact(request, "Map"))).append('\n');
		out.append("**Report:** ").append(fileName).append(" (").append(String.format(Locale.ROOT, "%.1f MB",
				size / (double) (1 << 20))).append(")\n");
		if (!leftOut.isEmpty()) {
			out.append("**Left out:** ").append(leftOut.size()).append(" part(s), see report.txt\n");
		}
		out.append("\n**What happened:**\n\n**What I expected:**\n\n**How to make it happen again:**\n");
		return out.toString();
	}

	private static String fact(final Request request, final String name) {
		final String value = request.facts.get(name);
		return (value == null) || value.isEmpty() ? "unknown" : value;
	}

	static String info(final Request request, final ZoneId zone, final List<String> included,
			final List<String> leftOut) {
		final StringBuilder out = new StringBuilder(2048);
		out.append("Warsmash bug report\n");
		line(out, "Time", TEXT_TIME.format(Instant.ofEpochMilli(request.time).atZone(zone)));
		for (final Map.Entry<String, String> fact : request.facts.entrySet()) {
			line(out, fact.getKey(), fact.getValue());
		}
		out.append("\nIncluded\n");
		for (final String part : included) {
			out.append("- ").append(part).append('\n');
		}
		if (!leftOut.isEmpty()) {
			out.append("\nLeft out\n");
			for (final String part : leftOut) {
				out.append("- ").append(part).append('\n');
			}
		}
		return scrub(out.toString());
	}

	private static void line(final StringBuilder out, final String name, final String value) {
		out.append(name).append(": ").append((value == null) || value.isEmpty() ? "unknown" : value).append('\n');
	}

	private static String sha1(final File file) {
		try (InputStream in = new FileInputStream(file)) {
			final java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");
			final byte[] buffer = new byte[1 << 16];
			int read;
			while ((read = in.read(buffer)) > 0) {
				digest.update(buffer, 0, read);
			}
			final StringBuilder hex = new StringBuilder();
			for (final byte value : digest.digest()) {
				hex.append(String.format(Locale.ROOT, "%02x", value & 0xFF));
			}
			return hex.toString();
		}
		catch (final IOException | java.security.NoSuchAlgorithmException e) {
			return "unreadable";
		}
	}

	private static String megabytes(final long bytes) {
		return String.format(Locale.ROOT, "%.1f MB", bytes / (double) (1 << 20));
	}

	/** A file name the zip can hold in a folder of its own. */
	private static String safeName(final String name) {
		final String safe = name.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "_");
		return safe.isEmpty() ? "file" : safe;
	}

	private static byte[] read(final File file) throws IOException {
		return java.nio.file.Files.readAllBytes(file.toPath());
	}

	/** The last {@code limit} bytes, from a line's start. */
	static byte[] tail(final byte[] bytes, final int limit) {
		if (bytes.length <= limit) {
			return bytes;
		}
		int from = bytes.length - limit;
		while ((from < bytes.length) && (bytes[from - 1] != '\n')) {
			from++;
		}
		final byte[] kept = new byte[bytes.length - from];
		System.arraycopy(bytes, from, kept, 0, kept.length);
		return kept;
	}
}
