package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.FileOutputStream;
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
import java.util.TimeZone;
import java.util.zip.CRC32;

import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.ProgramLock;

/**
 * A profile's log of the games it played: one tab separated line per game, only ever appended to. The first line
 * names the version, the second the columns; a reader finds the columns by their names, so a later version may add
 * columns (an older reader ignores them, a newer one finds them empty in the older lines). A line that is cut short
 * or does not make sense is skipped, so a crash in the middle of a write costs that one game and nothing else. The
 * same lines are kept in a second file, which gives the games that are damaged in the first.
 */
public final class MatchLog {
	public static final String FILE = "matches.tsv";
	private static final String STATS_FILE = "stats";
	public static final int VERSION = 5;
	private static final String VERSION_LINE = "#v" + VERSION;
	private static final String COLUMNS_MARK = "#columns";
	/** The checksum of what is before it in the line; always the last column. */
	private static final String CHECK = "check";
	/** The digits of a time in milliseconds, from 2001 to 2286. */
	private static final int TIME_DIGITS = 13;
	/** The columns the first version wrote. */
	private static final int FIRST_COLUMNS = 29;
	/** The columns of this version, in the order they are written. New ones go before the checksum. */
	static final String[] COLUMNS = { "time", "source", "result", "race", "map", "mapName", "campaign",
			"customCampaign", "seconds", "difficulty", "totalScore", "heroScore", "unitScore", "resourceScore",
			"flags", "kind", "mapKey", "mapHash", "opponents", "actions", "replay", "chosenRace", "heroesKilled",
			"unitsKilled", "unitsTrained", "structuresBuilt", "structuresRazed", "team", "color", "game", "zone", CHECK };
	private static final String CURRENT = String.join("\t", COLUMNS);
	private static final List<String> KNOWN = Collections.unmodifiableList(Arrays.asList(COLUMNS));
	/** The flag of a game taken over from the older statistics, which have no more than a result and a race. */
	public static final String FLAG_LEGACY = "legacy";
	/** A cheat code took effect in the game. */
	public static final String FLAG_CHEAT = "cheat";
	/** The game was continued from a save the player loaded. */
	public static final String FLAG_SAVE_LOADED = "saveLoaded";
	/** The player watched the game. */
	public static final String FLAG_OBSERVER = "observer";
	/** A replay file was kept; its name is in the replay column. */
	public static final String FLAG_REPLAY = "replay";
	private static final int NONE = -1;
	static final int NO_ZONE = Integer.MIN_VALUE;
	/** The most minutes a clock is ahead of UTC or behind it. */
	private static final int MOST_ZONE = 18 * 60;

	/** One game. A number the log has no value of is {@link #NONE}. */
	public static final class Match {
		public long time;
		public String source = "";
		public String result = "";
		public int race;
		public String map = "";
		public String mapName = "";
		public int campaign = NONE;
		public String customCampaign = "";
		public int seconds = NONE;
		public String difficulty = "";
		public int totalScore = NONE;
		public int heroScore = NONE;
		public int unitScore = NONE;
		public int resourceScore = NONE;
		/** Comma separated markers such as {@link MatchLog#FLAG_LEGACY}; empty for none. */
		public String flags = "";
		/** melee, custom, campaign or lan; empty in a game logged before the column was added. */
		public String kind = "";
		public String mapKey = "";
		public String mapHash = "";
		/** The opponents as {@link GameResult.Opponent#token()}, comma separated; empty for none or not told. */
		public String opponents = "";
		/** The player's actions in the game; {@link MatchLog#NONE} when not told. */
		public int actions = NONE;
		/** The replay file's name, without its folder; empty for none. */
		public String replay = "";
		/** The race the player chose in the lobby, 0 for Random; {@link MatchLog#NONE} when not told. */
		public int chosenRace = NONE;
		/** What the score screen counts of the player's doing; {@link MatchLog#NONE} when not told. */
		public int heroesKilled = NONE;
		public int unitsKilled = NONE;
		public int unitsTrained = NONE;
		public int structuresBuilt = NONE;
		public int structuresRazed = NONE;
		/** The player's own team and colour, from 0; {@link MatchLog#NONE} when not told. */
		public int team = NONE;
		public int color = NONE;
		/** The game itself, the same in every row of a game left and continued from a save; empty when not told. */
		public String game = "";
		/** The minutes the player's clock was ahead of UTC as the game ended; {@link MatchLog#NO_ZONE} when not told. */
		public int zone = NO_ZONE;

		public boolean legacy() {
			return hasFlag(FLAG_LEGACY);
		}

		public boolean hasFlag(final String flag) {
			return Arrays.asList(this.flags.split(",")).contains(flag);
		}

		/** The opponents of the game; a token that is not one is left out. */
		public List<GameResult.Opponent> opponentList() {
			final List<GameResult.Opponent> list = new ArrayList<>();
			if (!this.opponents.isEmpty()) {
				for (final String token : this.opponents.split(",")) {
					final GameResult.Opponent opponent = GameResult.Opponent.ofToken(token);
					if (opponent != null) {
						list.add(opponent);
					}
				}
			}
			return list;
		}

		public boolean hasScore() {
			return this.totalScore != NONE;
		}

		public static Match of(final GameResult result, final int race, final long time) {
			final Match match = new Match();
			match.time = time;
			match.zone = TimeZone.getDefault().getOffset(time) / 60000;
			match.source = text(result.source);
			match.result = text(result.result);
			match.race = race;
			match.map = text(result.map);
			match.mapName = text(result.mapName);
			match.campaign = result.campaign >= 0 ? result.campaign : NONE;
			match.customCampaign = text(result.customCampaign);
			match.seconds = result.score != null ? Math.max(0, result.seconds) : NONE;
			match.difficulty = text(result.difficulty);
			if (result.score != null) {
				match.totalScore = result.score.totalScore;
				match.heroScore = result.score.heroScore;
				match.unitScore = result.score.unitScore;
				match.resourceScore = result.score.resourceScore;
				match.heroesKilled = result.score.heroesKilled;
				match.unitsKilled = result.score.unitsKilled;
				match.unitsTrained = result.score.unitsTrained;
				match.structuresBuilt = result.score.structuresBuilt;
				match.structuresRazed = result.score.structuresRazed;
			}
			match.kind = text(result.kind);
			match.mapKey = text(result.mapKey);
			match.mapHash = text(result.mapHash);
			final StringBuilder others = new StringBuilder();
			for (final GameResult.Opponent opponent : result.opponents) {
				others.append(others.length() > 0 ? "," : "").append(opponent.token());
			}
			match.opponents = others.toString();
			match.actions = result.actions > 0 ? result.actions : NONE;
			match.chosenRace = result.chosenRace >= 0 ? result.chosenRace : NONE;
			match.team = result.team >= 0 ? result.team : NONE;
			match.color = result.color >= 0 ? result.color : NONE;
			match.game = text(result.game);
			final List<String> marks = new ArrayList<>();
			if (result.cheat) {
				marks.add(FLAG_CHEAT);
			}
			if (result.saveLoaded) {
				marks.add(FLAG_SAVE_LOADED);
			}
			if (result.observer) {
				marks.add(FLAG_OBSERVER);
			}
			final String replay = text(result.replay);
			if (!replay.isEmpty()) {
				marks.add(FLAG_REPLAY);
				match.replay = replay.substring(Math.max(replay.lastIndexOf('/'), replay.lastIndexOf('\\')) + 1);
			}
			match.flags = String.join(",", marks);
			return match;
		}

		private static String text(final String text) {
			return text == null ? "" : text;
		}
	}

	private final File file;
	/** The same games again, for a log that is damaged. */
	private final File copy;
	private final File stats;

	/** @param folder the profile's folder below the engine's Save folder */
	public MatchLog(final File folder) {
		this.file = new File(folder, FILE);
		this.copy = new File(folder, FILE + KeptFile.COPY);
		this.stats = new File(folder, STATS_FILE);
	}

	public File file() {
		return this.file;
	}

	/**
	 * Adds a game, to the copy first and then to the log, so that one of the two is whole at any moment. The older
	 * statistics are taken over before it, so that they come first. A game that is there already (the program ended
	 * before it could note that the game is logged) is not added again.
	 */
	public synchronized boolean append(final Match match) {
		try (ProgramLock lock = KeptFile.lock(this.file)) {
			final String line = format(match);
			final byte[] bytes = bytesOf(this.file);
			if ((bytes != null) && Arrays.equals(bytes, bytesOf(this.copy))) {
				// Both are as the last game left them.
				if (!hasLine(bytes, line.getBytes(StandardCharsets.UTF_8))) {
					final byte[] added = added(bytes, line);
					write(this.copy, added);
					write(this.file, added);
				}
				return true;
			}
			final Rows rows = load();
			// A log begun without the older games would keep them out for good.
			if (rows.missing && !migrate()) {
				return false;
			}
			for (final Row row : rows.rows) {
				if ((row.match.time == match.time) && line.equals(row.text() + "\n")) {
					return true;
				}
			}
			if ((rows.damaged || rows.unsealed) && !rows.newer && !rows.rows.isEmpty()) {
				writeAgain(rows);
			}
			if (this.file.isFile() && !this.copy.isFile()) {
				AtomicFileWrite.copy(this.file, this.copy);
			}
			write(this.copy, added(bytesOf(this.copy), line));
			write(this.file, added(bytesOf(this.file), line));
			return true;
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Unable to record the game in the match log", e);
			return false;
		}
	}

	/** Every readable game, in the order they were written. */
	public synchronized List<Match> read() {
		migrate();
		return load().matches();
	}

	/** The log with what its copy has beside it; the copy goes in for a log that is lost altogether, too. */
	private Rows load() {
		final byte[] bytes = bytesOf(this.file);
		final byte[] copy = bytesOf(this.copy);
		if (bytes == null) {
			final Rows rows = copy == null ? new Rows() : Rows.of(copy);
			rows.damaged = copy != null;
			rows.missing = rows.rows.isEmpty();
			if (!rows.missing) {
				LauncherLog.w(this.file + " cannot be read, its copy is taken", null);
			}
			return rows;
		}
		final Rows own = Rows.of(bytes);
		if ((copy == null) || Arrays.equals(bytes, copy)) {
			if (own.skipped > 0) {
				LauncherLog.w(own.skipped + " damaged lines of " + this.file + " are left out", null);
			}
			return own;
		}
		final Rows kept = Rows.of(copy);
		final Rows all = own.with(kept);
		if (own.damaged || (all.rows.size() > own.rows.size())) {
			LauncherLog.w(this.file + " is damaged (" + own.skipped + " lines), " + (all.rows.size() - own.rows.size())
					+ " games are taken from its copy", null);
		}
		return all;
	}

	/**
	 * Writes the log and its copy again with every game there is of both, and with checksums for the lines of an older
	 * version; what a damaged file was is kept beside it.
	 */
	private void writeAgain(final Rows rows) throws IOException {
		final StringBuilder text = new StringBuilder(VERSION_LINE).append('\n');
		String columns = null;
		for (final Row row : rows.rows) {
			if (!row.columns.equals(columns)) {
				columns = row.columns;
				text.append(COLUMNS_MARK).append('\t').append(columns).append('\n');
			}
			text.append(row.text()).append('\n');
		}
		KeptFile.writeText(this.file, text.toString().getBytes(StandardCharsets.UTF_8), bytes -> !Rows.of(bytes).damaged);
		// The copy goes on line by line like the log, without a checksum at its end.
		AtomicFileWrite.copy(this.file, this.copy);
	}

	/** Null for a file that is not there or that the disk does not give. */
	private static byte[] bytesOf(final File file) {
		if (!file.isFile()) {
			return null;
		}
		try {
			return Files.readAllBytes(file.toPath());
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Unable to read " + file, e);
			return null;
		}
	}

	/**
	 * Makes the log from the older statistics (a line of time, result and race each) when the profile has no log yet.
	 * Those games count as played with no score; the older file stays, as an older launcher still reads it.
	 *
	 * @return false when the older games are there but could not be taken over
	 */
	synchronized boolean migrate() {
		if (this.file.exists() || this.copy.exists() || !this.stats.isFile()) {
			return true;
		}
		final List<Match> old = new ArrayList<>();
		try {
			for (final String line : lines(this.stats)) {
				final String[] parts = line.split("\t", -1);
				if (parts.length < 3) {
					continue;
				}
				try {
					final Match match = new Match();
					match.time = Long.parseLong(parts[0]);
					match.source = "custom";
					match.result = parts[1];
					match.race = Integer.parseInt(parts[2].trim());
					match.flags = FLAG_LEGACY;
					old.add(match);
				}
				catch (final NumberFormatException e) {
					// a cut or damaged line
				}
			}
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Unable to read the statistics to take them over", e);
			return false;
		}
		final StringBuilder text = new StringBuilder(header());
		for (final Match match : old) {
			text.append(format(match));
		}
		return ProfileStorage.writeAtomically(this.file, text.toString().getBytes(StandardCharsets.UTF_8));
	}

	/** What a game adds to a file that has these bytes, or is not there. */
	private static byte[] added(final byte[] bytes, final String line) {
		final StringBuilder text = new StringBuilder();
		if ((bytes == null) || (bytes.length == 0)) {
			text.append(header());
		}
		else {
			if (bytes[bytes.length - 1] != '\n') {
				// A write that was cut off leaves a line without its end; the new game must not join it.
				text.append('\n');
			}
			if (!currentColumns(bytes)) {
				// A log written with fewer columns goes on with the columns of this version from here.
				text.append(columnsLine());
			}
		}
		return text.append(line).toString().getBytes(StandardCharsets.UTF_8);
	}

	private static void write(final File file, final byte[] added) throws IOException {
		// One write in append mode, so that the lines of a game are never mixed with others.
		try (FileOutputStream out = new FileOutputStream(file, true)) {
			out.write(added);
			out.getFD().sync();
		}
	}

	private static boolean hasLine(final byte[] bytes, final byte[] line) {
		for (int start = bytes.length - line.length; start > 0; start--) {
			if ((bytes[start - 1] == '\n') && startsAt(bytes, start, line)) {
				return true;
			}
		}
		return false;
	}

	private static boolean startsAt(final byte[] bytes, final int start, final byte[] text) {
		if ((start + text.length) > bytes.length) {
			return false;
		}
		for (int i = 0; i < text.length; i++) {
			if (bytes[start + i] != text[i]) {
				return false;
			}
		}
		return true;
	}

	/** Characters that are no UTF-8 cost their own line, not the file. */
	static String[] lines(final File file) throws IOException {
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).split("\r\n|\r|\n");
	}

	private static String header() {
		return VERSION_LINE + "\n" + columnsLine();
	}

	private static String columnsLine() {
		return COLUMNS_MARK + "\t" + CURRENT + "\n";
	}

	/** Whether the last columns line of the file is the one of this version. */
	private static boolean currentColumns(final byte[] bytes) {
		final byte[] mark = (COLUMNS_MARK + "\t").getBytes(StandardCharsets.UTF_8);
		for (int start = bytes.length - 1; start >= 0; start--) {
			if ((bytes[start] == '#') && ((start == 0) || (bytes[start - 1] == '\n')) && startsAt(bytes, start, mark)) {
				return startsAt(bytes, start, columnsLine().getBytes(StandardCharsets.UTF_8));
			}
		}
		return false;
	}

	static String format(final Match match) {
		final String[] values = { Long.toString(match.time), match.source, match.result, Integer.toString(match.race),
				match.map, match.mapName, number(match.campaign), match.customCampaign, number(match.seconds),
				match.difficulty, number(match.totalScore), number(match.heroScore), number(match.unitScore),
				number(match.resourceScore), match.flags, match.kind, match.mapKey, match.mapHash, match.opponents,
				number(match.actions), match.replay, number(match.chosenRace), number(match.heroesKilled),
				number(match.unitsKilled), number(match.unitsTrained), number(match.structuresBuilt),
				number(match.structuresRazed), number(match.team), number(match.color), match.game,
				match.zone == NO_ZONE ? "" : Integer.toString(match.zone) };
		final StringBuilder line = new StringBuilder();
		for (int i = 0; i < values.length; i++) {
			if (i > 0) {
				line.append('\t');
			}
			line.append(escape(values[i]));
		}
		line.append('\t');
		return line.append(checkOf(line.toString(), line.length())).append('\n').toString();
	}

	/** The checksum of the first characters of a line, by which a changed number is told from the one written. */
	private static String checkOf(final String line, final int length) {
		final byte[] bytes = line.substring(0, length).getBytes(StandardCharsets.UTF_8);
		final CRC32 crc = new CRC32();
		crc.update(bytes, 0, bytes.length);
		final char[] hex = new char[8];
		for (int i = 0; i < hex.length; i++) {
			hex[i] = Character.forDigit((int) (crc.getValue() >> (28 - (4 * i))) & 0xF, 16);
		}
		return new String(hex);
	}

	private static String number(final int value) {
		return value == NONE ? "" : Integer.toString(value);
	}

	static String escape(final String text) {
		final StringBuilder out = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			switch (c) {
			case '\\':
				out.append("\\\\");
				break;
			case '\t':
				out.append("\\t");
				break;
			case '\n':
				out.append("\\n");
				break;
			case '\r':
				out.append("\\r");
				break;
			default:
				out.append(c);
			}
		}
		return out.toString();
	}

	static String unescape(final String text) {
		if (text.indexOf('\\') < 0) {
			return text;
		}
		final StringBuilder out = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			if ((c == '\\') && (i + 1 < text.length())) {
				final char next = text.charAt(++i);
				out.append(next == 't' ? '\t' : next == 'n' ? '\n' : next == 'r' ? '\r' : next);
			}
			else {
				out.append(c);
			}
		}
		return out.toString();
	}

	static List<Match> parse(final File file) {
		final byte[] bytes = bytesOf(file);
		return bytes == null ? new ArrayList<>() : Rows.of(bytes).matches();
	}

	/** The games of a log's text; the one reader of the format. */
	static List<Match> parseText(final String text) {
		return Rows.of(text).matches();
	}

	/** A game as it is written again, with the names of the columns it is written with. */
	private static final class Row {
		private final String columns;
		/** Null for the line of an older version, which is made when it is asked for. */
		private String text;
		private final Match match;

		private Row(final String columns, final String text, final Match match) {
			this.columns = columns;
			this.text = text;
			this.match = match;
		}

		private String text() {
			if (this.text == null) {
				final String line = format(this.match);
				this.text = line.substring(0, line.length() - 1);
			}
			return this.text;
		}
	}

	private static final class Rows {
		private final List<Row> rows = new ArrayList<>();
		/** The lines that are no game. */
		private int skipped;
		/** Whether there are lines that cannot be read, or games only one of the files has. */
		private boolean damaged;
		/** Whether an older version wrote lines, which have no checksum. */
		private boolean unsealed;
		/** A later version wrote it, which may have written what this one cannot tell from damage. */
		private boolean newer;
		/** There is neither a log nor a copy with a game in it. */
		private boolean missing;

		private static Rows of(final byte[] bytes) {
			return of(new String(bytes, StandardCharsets.UTF_8));
		}

		private static Rows of(final String text) {
			final Rows rows = new Rows();
			final String[] lines = text.split("\n", -1);
			rows.newer = versionOf(lines[0]) > VERSION;
			String names = CURRENT;
			Map<String, Integer> columns = indexOf(COLUMNS);
			// The columns by the number of values, while the line that names them cannot be read.
			boolean guessed = true;
			// Lines with a checksum, or with values this version does not know, are written again as they are.
			boolean asWritten = true;
			String namesAsked = null;
			for (int i = 0; i < lines.length; i++) {
				final String line = lines[i];
				if (line.isEmpty()) {
					continue;
				}
				if (i == (lines.length - 1)) {
					// A line whose write was cut off.
					rows.skip();
					continue;
				}
				if (line.charAt(0) == '#') {
					if (line.startsWith(COLUMNS_MARK + "\t")) {
						final String[] read = readable(line.substring(COLUMNS_MARK.length() + 1).split("\t", -1));
						guessed = read == null;
						if (!guessed) {
							names = String.join("\t", read);
							columns = indexOf(read);
						}
						rows.damaged |= guessed || !line.endsWith("\t" + names);
					}
					else if (i > 0) {
						guessed = true;
						rows.damaged = true;
					}
					continue;
				}
				final String[] parts = line.split("\t", -1);
				if (guessed && (parts.length != columns.size()) && (parts.length >= FIRST_COLUMNS)
						&& (parts.length <= COLUMNS.length)) {
					// Columns are only ever added at the end.
					final String[] known = Arrays.copyOf(COLUMNS, parts.length);
					names = String.join("\t", known);
					columns = indexOf(known);
				}
				final Match match = parseLine(line, parts, columns);
				if ((match == null) && (parts.length == ((2 * columns.size()) - 1)) && !lines[i].equals(second(line, parts))) {
					// Two games whose line break became another character: the second is whole.
					rows.skip();
					lines[i--] = second(line, parts);
				}
				else if (match == null) {
					rows.skip();
					// It may have been the line that names the columns of those after it.
					guessed = true;
				}
				else {
					if (!names.equals(namesAsked)) {
						namesAsked = names;
						asWritten = columns.containsKey(CHECK) || !KNOWN.containsAll(columns.keySet());
						rows.unsealed |= !asWritten;
					}
					rows.rows.add(asWritten ? new Row(names, line, match) : new Row(CURRENT, null, match));
				}
			}
			return rows;
		}

		/** The second game of two joined lines, from its time on, which the joined value ends with. */
		private static String second(final String line, final String[] parts) {
			int at = 0;
			for (int i = 0; i <= (parts.length / 2); i++) {
				at += parts[i].length() + 1;
			}
			return line.substring(Math.max(0, at - 1 - TIME_DIGITS));
		}

		private void skip() {
			this.skipped++;
			this.damaged = true;
		}

		private static int versionOf(final String line) {
			try {
				return line.startsWith("#v") ? Integer.parseInt(line.substring(2).trim()) : 0;
			}
			catch (final NumberFormatException e) {
				return 0;
			}
		}

		/** The games of both, each once, in the order they were written. */
		private Rows with(final Rows copy) {
			final Rows all = new Rows();
			all.skipped = this.skipped;
			all.unsealed = this.unsealed || copy.unsealed;
			all.newer = this.newer || copy.newer;
			final Map<String, Integer> left = new HashMap<>();
			for (final Row row : copy.rows) {
				left.merge(row.text(), 1, Integer::sum);
			}
			int next = 0;
			for (final Row row : this.rows) {
				final Integer there = left.get(row.text());
				if (there != null) {
					// What the copy has before this game was written before it.
					while (!copy.rows.get(next).text().equals(row.text())) {
						all.rows.add(copy.rows.get(next));
						left.merge(copy.rows.get(next++).text(), -1, (a, b) -> (a + b) == 0 ? null : a + b);
					}
					next++;
					left.merge(row.text(), -1, (a, b) -> (a + b) == 0 ? null : a + b);
				}
				all.rows.add(row);
			}
			all.rows.addAll(copy.rows.subList(next, copy.rows.size()));
			all.damaged = this.damaged || copy.damaged || (all.rows.size() != this.rows.size())
					|| (all.rows.size() != copy.rows.size());
			return all;
		}

		private List<Match> matches() {
			final List<Match> matches = new ArrayList<>(this.rows.size());
			for (final Row row : this.rows) {
				matches.add(row.match);
			}
			return matches;
		}
	}

	/**
	 * The names of a columns line, one with a changed character put right by the name it is nearest to; null when the
	 * line is damaged beyond that. A later version may have names that are not known here.
	 */
	private static String[] readable(final String[] names) {
		final List<String> read = new ArrayList<>(Arrays.asList(names));
		for (int i = 0; i < names.length; i++) {
			if (KNOWN.contains(names[i])) {
				continue;
			}
			for (final String known : COLUMNS) {
				if (!read.contains(known) && differsByOne(known, names[i])) {
					read.set(i, known);
				}
			}
			if (!read.get(i).matches("[A-Za-z]+") || joined(read.get(i))) {
				return null;
			}
		}
		return new HashSet<>(read).size() < names.length ? null : read.toArray(new String[0]);
	}

	private static boolean differsByOne(final String a, final String b) {
		int differences = Math.abs(a.length() - b.length());
		for (int i = 0; i < Math.min(a.length(), b.length()); i++) {
			differences += a.charAt(i) == b.charAt(i) ? 0 : 1;
		}
		return differences == 1;
	}

	/** Two names whose tab became another character. */
	private static boolean joined(final String name) {
		for (int i = 1; i < COLUMNS.length; i++) {
			if (name.startsWith(COLUMNS[i - 1]) && name.endsWith(COLUMNS[i])) {
				return true;
			}
		}
		return false;
	}

	private static Map<String, Integer> indexOf(final String[] names) {
		final Map<String, Integer> columns = new HashMap<>();
		for (int i = 0; i < names.length; i++) {
			columns.put(names[i], i);
		}
		return columns;
	}

	/** The game of a line, or null when the line is cut short or damaged. */
	private static Match parseLine(final String line, final String[] parts, final Map<String, Integer> columns) {
		// A line cut in the middle has fewer values than the columns it was written with.
		if (parts.length != columns.size()) {
			return null;
		}
		final Integer check = columns.get(CHECK);
		if ((check != null) && (check == (parts.length - 1))
				&& !parts[check].equals(checkOf(line, line.length() - parts[check].length()))) {
			return null;
		}
		try {
			final Match match = new Match();
			match.time = clampedLong(value(parts, columns, "time"));
			match.source = value(parts, columns, "source");
			match.result = value(parts, columns, "result");
			if (match.result.isEmpty()) {
				return null;
			}
			match.race = number(parts, columns, "race", 0);
			match.map = MapFiles.dataName(value(parts, columns, "map"));
			match.mapName = value(parts, columns, "mapName");
			match.campaign = number(parts, columns, "campaign");
			match.customCampaign = value(parts, columns, "customCampaign");
			match.seconds = number(parts, columns, "seconds");
			match.difficulty = value(parts, columns, "difficulty");
			match.totalScore = number(parts, columns, "totalScore");
			match.heroScore = number(parts, columns, "heroScore");
			match.unitScore = number(parts, columns, "unitScore");
			match.resourceScore = number(parts, columns, "resourceScore");
			match.flags = value(parts, columns, "flags");
			match.kind = value(parts, columns, "kind");
			match.mapKey = value(parts, columns, "mapKey");
			match.mapHash = value(parts, columns, "mapHash");
			match.opponents = value(parts, columns, "opponents");
			match.actions = number(parts, columns, "actions");
			match.replay = value(parts, columns, "replay");
			match.chosenRace = number(parts, columns, "chosenRace");
			match.heroesKilled = number(parts, columns, "heroesKilled");
			match.unitsKilled = number(parts, columns, "unitsKilled");
			match.unitsTrained = number(parts, columns, "unitsTrained");
			match.structuresBuilt = number(parts, columns, "structuresBuilt");
			match.structuresRazed = number(parts, columns, "structuresRazed");
			match.team = number(parts, columns, "team");
			match.color = number(parts, columns, "color");
			match.game = value(parts, columns, "game");
			match.zone = number(parts, columns, "zone", NO_ZONE);
			if (Math.abs((long) match.zone) > MOST_ZONE) {
				match.zone = NO_ZONE;
			}
			return match;
		}
		catch (final NumberFormatException e) {
			return null;
		}
	}

	private static String value(final String[] parts, final Map<String, Integer> columns, final String name) {
		final Integer index = columns.get(name);
		return (index == null) || (index >= parts.length) ? "" : unescape(parts[index]);
	}

	private static int number(final String[] parts, final Map<String, Integer> columns, final String name) {
		return number(parts, columns, name, NONE);
	}

	private static int number(final String[] parts, final Map<String, Integer> columns, final String name,
			final int fallback) {
		final String text = value(parts, columns, name);
		return text.isEmpty() ? fallback
				: (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, clampedLong(text)));
	}

	static boolean isWhole(final String text) {
		return text.matches("[+-]?[0-9]+");
	}

	/** The whole number of a text, the largest or smallest there is for one beyond them. */
	static long clampedLong(final String text) {
		try {
			return Long.parseLong(text);
		}
		catch (final NumberFormatException e) {
			if (!isWhole(text)) {
				throw e;
			}
			return text.charAt(0) == '-' ? Long.MIN_VALUE : Long.MAX_VALUE;
		}
	}
}
