package com.etheller.warsmash.units.custom;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.DataErrors;

/**
 *
 * @author Deaod
 *
 */
public class WTSFile implements WTS {
	private static final String HEADER = "STRING";
	private final Map<Integer, String> trigStrings = new Hashtable<>();
	private int unclosed;

	/**
	 * The string table of that name; the keys themselves where there is none or it does not read: the map or campaign is
	 * then one without it.
	 */
	public static WTS read(final DataSource dataSource, final String name) throws IOException {
		final InputStream strings = dataSource.has(name) ? dataSource.getResourceAsStream(name) : null;
		if (strings == null) {
			return DO_NOTHING;
		}
		final WTSFile file = new WTSFile(strings);
		if (file.unclosed >= 0) {
			DataErrors.record(DataErrors.BAD_ENTRY, name);
			dataSource.leaveOut(name, "its last text is left out", new IOException(
					"the text of string " + file.unclosed + " has no closing brace before the file ends"));
		}
		return file;
	}

	private static enum ParseState {
		NEXT_TRIGSTR,
		START_OF_DATA,
		END_OF_DATA;
	}

	private void parse(final Lines lines) throws IOException {
		ParseState state = ParseState.NEXT_TRIGSTR;

		String currentLine = lines.next();
		// A text of several lines keeps the breaks the file has, as in the game.
		String pendingEnd = "";
		int id = 0;
		final StringBuilder data = new StringBuilder();

		while (currentLine != null) {
			switch (state) {
			case NEXT_TRIGSTR:
				final int key = headerKey(currentLine);
				if (key >= 0) {
					id = key;
					state = ParseState.START_OF_DATA;
				}
				break;

			case START_OF_DATA:
				// As in the game, the block opens at the first brace of a line, with or without white space before
				// it, and whatever follows the brace on that line is already the text.
				final int open = firstNonBlank(currentLine);
				if ((open >= 0) && (currentLine.charAt(open) == '{')) {
					state = ParseState.END_OF_DATA;
					final String rest = currentLine.substring(open + 1);
					final int closing = rest.indexOf('}');
					if (closing >= 0) {
						this.trigStrings.putIfAbsent(id, rest.substring(0, closing));
						state = ParseState.NEXT_TRIGSTR;
					}
					else {
						data.append(rest);
						pendingEnd = lines.end;
					}
				}
				break;

			case END_OF_DATA:
				// The text ends at the first closing brace, wherever it stands; the line break before a brace that
				// opens its line is not part of the text.
				final int close = currentLine.indexOf('}');
				if (close >= 0) {
					if (close > 0) {
						if (data.length() > 0) {
							data.append(pendingEnd);
						}
						data.append(currentLine, 0, close);
					}
					// the first entry of a key stays, as in the game
					this.trigStrings.putIfAbsent(id, data.toString());
					data.setLength(0);
					state = ParseState.NEXT_TRIGSTR;
				}
				else {
					if (data.length() > 0) {
						data.append(pendingEnd);
					}
					data.append(currentLine);
					pendingEnd = lines.end;
				}
				break;
			}
			currentLine = lines.next();
		}
		this.unclosed = state == ParseState.END_OF_DATA ? id : -1;
	}

	/** As {@link java.io.BufferedReader#readLine()}, keeping what ended the line. */
	private static final class Lines {
		private final Reader reader;
		/** Looked through here: asking the reader for each letter took ten times as long as the rest of the parsing. */
		private final char[] buffer = new char[8192];
		private int at;
		private int limit;
		/** What ended the line read last. */
		private String end = "";

		private Lines(final Reader reader) throws IOException {
			this.reader = reader;
			// WTS files may start with a Byte Order Mark, which is no part of the first line.
			if (fill() && (this.buffer[0] == 0xFEFF)) {
				this.at = 1;
			}
		}

		private boolean fill() throws IOException {
			this.at = 0;
			this.limit = Math.max(0, this.reader.read(this.buffer, 0, this.buffer.length));
			return this.limit > 0;
		}

		/** Null after the last one. */
		private String next() throws IOException {
			StringBuilder begun = null;
			while ((this.at < this.limit) || fill()) {
				final int from = this.at;
				int i = from;
				while ((i < this.limit) && (this.buffer[i] != '\n') && (this.buffer[i] != '\r')) {
					i++;
				}
				this.at = i;
				if (i == this.limit) {
					begun = begun == null ? new StringBuilder() : begun;
					begun.append(this.buffer, from, i - from);
					continue;
				}
				final String line = begun == null ? new String(this.buffer, from, i - from)
						: begun.append(this.buffer, from, i - from).toString();
				this.at++;
				if (this.buffer[i] == '\n') {
					this.end = "\n";
				}
				else if (((this.at < this.limit) || fill()) && (this.buffer[this.at] == '\n')) {
					this.at++;
					this.end = "\r\n";
				}
				else {
					this.end = "\r";
				}
				return line;
			}
			this.end = "";
			return begun == null ? null : begun.toString();
		}
	}

	private static int firstNonBlank(final String line) {
		for (int i = 0; i < line.length(); i++) {
			final char c = line.charAt(i);
			if ((c != ' ') && (c != '\t')) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * The key of a header line, or -1 when the line is none. Like the game: "STRING" anywhere on the line (files whose
	 * byte order mark was encoded twice have it after those bytes), then a space or tab, then the first digits after
	 * it, whatever comes before or after them ("STRING x22y33" is 22, "STRING -190" is 190).
	 */
	static int headerKey(final String line) {
		int at = line.indexOf(HEADER);
		while (at != -1) {
			int i = at + HEADER.length();
			if ((i < line.length()) && ((line.charAt(i) == ' ') || (line.charAt(i) == '\t'))) {
				while ((i < line.length()) && !isDigit(line.charAt(i))) {
					i++;
				}
				if (i == line.length()) {
					return -1;
				}
				long key = 0;
				while ((i < line.length()) && isDigit(line.charAt(i))) {
					key = (key * 10) + (line.charAt(i) - '0');
					if (key > Integer.MAX_VALUE) {
						return -1;
					}
					i++;
				}
				return (int) key;
			}
			at = line.indexOf(HEADER, at + 1);
		}
		return -1;
	}

	private static boolean isDigit(final char c) {
		return (c >= '0') && (c <= '9');
	}

	public WTSFile(final InputStream inputStream) throws IOException {
		this(new InputStreamReader(inputStream, Charset.forName("utf-8")));
	}

	WTSFile(final Reader source) throws IOException {
		try (Reader reader = source) {
			parse(new Lines(reader));
		}
	}

	public WTSFile(final Path source) throws IOException {
		this(Files.newInputStream(source));
	}

	public WTSFile(final String sourcePath) throws IOException {
		this(Paths.get(sourcePath));
	}

	@Override
	public String get(final int index) {
		return this.trigStrings.get(index);
	}

	@Override
	public String foreignLetters() {
		final Map<Character, Integer> counts = new TreeMap<>();
		for (final String text : this.trigStrings.values()) {
			for (int i = 0; i < text.length(); i++) {
				final char c = text.charAt(i);
				if ((c > '~') && !Character.isSurrogate(c) && !Character.isISOControl(c)) {
					counts.merge(c, 1, Integer::sum);
				}
			}
		}
		final List<Character> letters = new ArrayList<>(counts.keySet());
		letters.sort(Comparator.comparing(counts::get, Comparator.reverseOrder()));
		final StringBuilder out = new StringBuilder();
		letters.forEach(out::append);
		return out.toString();
	}

}
