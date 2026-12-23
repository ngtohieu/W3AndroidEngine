package com.etheller.warsmash.desktop;

import java.util.ArrayList;
import java.util.List;

/** The arguments of the desktop programs, also when a build script has them as one line only. */
public final class LaunchArguments {
	/** Followed by all the arguments in one line, as the Gradle tasks are given them (-Pargs). */
	static final String LINE = "-args";

	private LaunchArguments() {
	}

	/** The arguments as they are, or those of the line that {@link #LINE} brings. */
	public static String[] of(final String[] arguments) {
		return (arguments.length == 2) && LINE.equals(arguments[0]) ? split(arguments[1]) : arguments;
	}

	/**
	 * Takes a line apart. No option has more than one value, so a value lasts until the next option: the blanks of a
	 * path need no quotes. A value in quotes lasts until they end, for a path with " -a" in it.
	 */
	static String[] split(final String line) {
		final List<String> arguments = new ArrayList<>();
		int at = 0;
		while (true) {
			while ((at < line.length()) && Character.isWhitespace(line.charAt(at))) {
				at++;
			}
			if (at == line.length()) {
				return arguments.toArray(new String[0]);
			}
			final int closing = closingQuote(line, at);
			final int end;
			if (closing >= 0) {
				arguments.add(line.substring(at + 1, closing));
				end = closing + 1;
			}
			else {
				end = isOption(line, at) ? endOfWord(line, at) : endOfValue(line, at);
				arguments.add(line.substring(at, end).trim());
			}
			at = end;
		}
	}

	/** Where the quotes opened here end, before a blank or the end of the line; -1 for a quote that is part of a name. */
	private static int closingQuote(final String line, final int at) {
		final char quote = line.charAt(at);
		if ((quote != '"') && (quote != '\'')) {
			return -1;
		}
		for (int i = at + 1; i < line.length(); i++) {
			if ((line.charAt(i) == quote) && ((i + 1 == line.length()) || Character.isWhitespace(line.charAt(i + 1)))) {
				return i;
			}
		}
		return -1;
	}

	private static boolean isOption(final String line, final int at) {
		return (line.charAt(at) == '-') && (at + 1 < line.length()) && (line.charAt(at + 1) >= 'a')
				&& (line.charAt(at + 1) <= 'z');
	}

	private static int endOfWord(final String line, final int at) {
		int end = at;
		while ((end < line.length()) && !Character.isWhitespace(line.charAt(end))) {
			end++;
		}
		return end;
	}

	private static int endOfValue(final String line, final int at) {
		int end = at + 1;
		while ((end < line.length()) && !(Character.isWhitespace(line.charAt(end - 1)) && isOption(line, end))) {
			end++;
		}
		return end;
	}
}
