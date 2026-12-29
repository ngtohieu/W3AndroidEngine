package com.etheller.warsmash.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.jass.BlizzardSupplement;
import com.etheller.warsmash.parsers.jass.CommonSupplement;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.util.StreamBytes;

/**
 * The functions a map's script calls that neither the game data's common.j and blizzard.j nor the script itself
 * declare: a map made with a newer game version calls natives the older data lacks, and the script cannot run.
 */
final class MapScriptCalls {
	private static final String[] LIBRARIES = { "Scripts\\common.j", "Scripts\\blizzard.j" };
	private static final String[] MAP_SCRIPTS = { "war3map.j", "Scripts\\war3map.j" };
	private static final Set<String> KEYWORDS = new HashSet<>(
			Arrays.asList("if", "elseif", "exitwhen", "return", "and", "or", "not", "call", "set", "then", "while"));

	/** The next line character of ISO 8859-1, which ends a line too. */
	private static final byte NEXT_LINE = (byte) 0x85;
	// How far a line has come in "constant native Name" or "function Name".
	private static final int LINE_START = 0;
	private static final int AFTER_CONSTANT = 1;
	private static final int AFTER_FUNCTION = 2;
	private static final int NO_DECLARATION = 3;

	private static DataSource cachedFor;
	private static Set<String> cached;

	private MapScriptCalls() {
	}

	/** The first function the map calls without it being declared anywhere; null when none or when it cannot be told. */
	static String undefined(final DataSource data, final War3Map map) {
		final Set<String> declared = libraryNames(data);
		if (declared.isEmpty()) {
			return null;
		}
		for (final String script : MAP_SCRIPTS) {
			if (!map.has(script)) {
				continue;
			}
			final byte[] text = text(map, script);
			if (text == null) {
				return null;
			}
			return firstUndefined(text, declared);
		}
		return null;
	}

	static String firstUndefined(final byte[] script, final Set<String> declared) {
		final Names names = new Names();
		scan(script, names);
		for (int i = 0; i < names.calledCount; i++) {
			final String name = names.called[i];
			if (!KEYWORDS.contains(name) && !declared.contains(name) && !names.declared.contains(name)) {
				return name;
			}
		}
		return null;
	}

	/** The functions and natives the script declares. */
	static Set<String> names(final byte[] script) {
		final Names names = new Names();
		scan(script, names);
		return names.declared;
	}

	static synchronized boolean keeps(final DataSource data) {
		return cachedFor == data;
	}

	/** Lets go of the names of data that is closed, and of the data itself. */
	static synchronized void forget(final DataSource data) {
		if (cachedFor == data) {
			cachedFor = null;
			cached = null;
		}
	}

	private static synchronized Set<String> libraryNames(final DataSource data) {
		if (cachedFor == data) {
			return cached;
		}
		final Set<String> names = new HashSet<>();
		boolean complete = true;
		for (final String library : LIBRARIES) {
			final byte[] text = data.has(library) ? text(data, library) : null;
			if (text == null) {
				complete = false;
				break;
			}
			names.addAll(names(text));
		}
		names.addAll(CommonSupplement.names());
		names.addAll(BlizzardSupplement.names());
		cachedFor = data;
		cached = complete ? names : new HashSet<>();
		return cached;
	}

	private static byte[] text(final DataSource source, final String file) {
		try (InputStream stream = source.getResourceAsStream(file)) {
			return stream == null ? null : StreamBytes.readAll(stream);
		}
		catch (final IOException e) {
			return null;
		}
	}

	/** Finds the names a script declares and calls, in one pass that leaves out strings and comments. */
	private static void scan(final byte[] script, final Names names) {
		final int length = script.length;
		int line = LINE_START;
		int i = 0;
		while (i < length) {
			final byte c = script[i];
			if (isWord(c)) {
				final int from = i;
				do {
					i++;
				}
				while ((i < length) && isWord(script[i]));
				if (line == AFTER_FUNCTION) {
					if (!isDigit(c)) {
						names.declared.add(names.get(script, from, i));
					}
					line = NO_DECLARATION;
				}
				else if (line != NO_DECLARATION) {
					if (is(script, from, i, "native") || is(script, from, i, "function")) {
						line = AFTER_FUNCTION;
					}
					else {
						line = (line == LINE_START) && is(script, from, i, "constant") ? AFTER_CONSTANT : NO_DECLARATION;
					}
				}
				if (!isDigit(c) && ((from == 0) || (script[from - 1] != '$'))) {
					int next = i;
					while ((next < length) && ((script[next] == ' ') || (script[next] == '\t'))) {
						next++;
					}
					if ((next < length) && (script[next] == '(')) {
						names.call(script, from, i);
					}
				}
			}
			else if ((c == '\n') || (c == '\r') || (c == NEXT_LINE)) {
				line = LINE_START;
				i++;
			}
			else if (c == '"') {
				line = NO_DECLARATION;
				i++;
				// JASS string literals may continue over line breaks
				while ((i < length) && (script[i] != '"')) {
					i += script[i] == '\\' ? 2 : 1;
				}
				i++;
			}
			else if ((c == '/') && ((i + 1) < length) && (script[i + 1] == '/')) {
				while ((i < length) && (script[i] != '\n') && (script[i] != '\r')) {
					i++;
				}
			}
			else {
				if ((c != ' ') && (c != '\t')) {
					line = NO_DECLARATION;
				}
				i++;
			}
		}
	}

	private static boolean isWord(final byte c) {
		return ((c >= 'a') && (c <= 'z')) || ((c >= 'A') && (c <= 'Z')) || (c == '_') || isDigit(c);
	}

	private static boolean isDigit(final byte c) {
		return (c >= '0') && (c <= '9');
	}

	private static boolean is(final byte[] script, final int from, final int to, final String word) {
		if ((to - from) != word.length()) {
			return false;
		}
		for (int i = from; i < to; i++) {
			if (script[i] != word.charAt(i - from)) {
				return false;
			}
		}
		return true;
	}

	/** The names of a script, each made a string once. */
	private static final class Names {
		private final Set<String> declared = new HashSet<>();
		/** The names called, in the order of their first calls. */
		private String[] called = new String[256];
		private int calledCount;
		private String[] names = new String[1024];
		private boolean[] isCalled = new boolean[1024];
		private int count;

		private void call(final byte[] script, final int from, final int to) {
			final int slot = slot(script, from, to);
			if (!this.isCalled[slot]) {
				this.isCalled[slot] = true;
				if (this.calledCount == this.called.length) {
					this.called = Arrays.copyOf(this.called, this.calledCount * 2);
				}
				this.called[this.calledCount++] = this.names[slot];
			}
		}

		private String get(final byte[] script, final int from, final int to) {
			final int slot = slot(script, from, to);
			return this.names[slot];
		}

		private int slot(final byte[] script, final int from, final int to) {
			int hash = 0; // that of the string
			for (int i = from; i < to; i++) {
				hash = (hash * 31) + script[i];
			}
			int slot = start(hash);
			while (this.names[slot] != null) {
				if ((this.names[slot].hashCode() == hash) && is(script, from, to, this.names[slot])) {
					return slot;
				}
				slot = (slot + 1) & (this.names.length - 1);
			}
			if ((this.count * 2) >= this.names.length) {
				grow();
				slot = free(hash);
			}
			this.names[slot] = new String(script, from, to - from, StandardCharsets.ISO_8859_1);
			this.count++;
			return slot;
		}

		private int start(final int hash) {
			final int spread = hash * 0x9E3779B9;
			return (spread ^ (spread >>> 16)) & (this.names.length - 1);
		}

		private int free(final int hash) {
			int slot = start(hash);
			while (this.names[slot] != null) {
				slot = (slot + 1) & (this.names.length - 1);
			}
			return slot;
		}

		private void grow() {
			final String[] all = this.names;
			final boolean[] allCalled = this.isCalled;
			this.names = new String[all.length * 2];
			this.isCalled = new boolean[this.names.length];
			for (int i = 0; i < all.length; i++) {
				if (all[i] != null) {
					final int slot = free(all[i].hashCode());
					this.names[slot] = all[i];
					this.isCalled[slot] = allCalled[i];
				}
			}
		}
	}
}
