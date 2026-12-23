package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A pattern whose matches all start with one of a few names. It finds what {@link Matcher#find()} finds, but looks for
 * the names as plain text first and tries the pattern only there: walking a script of several megabytes takes a
 * pattern many times as long as a search for text.
 */
final class ScriptCallPattern {
	private static final int FIRST_WINDOW = 256;

	private final Pattern pattern;
	private final boolean atWordStart;
	private final String[] names;

	/** The names may be shortened: every match of the pattern has to start with one of them. */
	ScriptCallPattern(final String pattern, final String... names) {
		this.pattern = Pattern.compile(pattern);
		this.atWordStart = pattern.startsWith("\\b");
		this.names = names;
	}

	Pattern getPattern() {
		return this.pattern;
	}

	Matches matcher(final String script) {
		return new Matches(script);
	}

	final class Matches {
		private final String script;
		/** Where each name comes next, or the end of the script. */
		private final int[] next;
		private final Matcher matcher;
		private int windowStart;
		private int position;

		private Matches(final String script) {
			this.script = script;
			this.next = new int[ScriptCallPattern.this.names.length];
			for (int i = 0; i < this.next.length; i++) {
				this.next[i] = indexOf(i, 0);
			}
			this.matcher = ScriptCallPattern.this.pattern.matcher("");
			this.matcher.useTransparentBounds(true);
		}

		private int indexOf(final int name, final int from) {
			final int index = this.script.indexOf(ScriptCallPattern.this.names[name], from);
			return index < 0 ? this.script.length() : index;
		}

		boolean find() {
			while (true) {
				int start = this.script.length();
				for (int i = 0; i < this.next.length; i++) {
					if (this.next[i] < this.position) {
						this.next[i] = indexOf(i, this.position);
					}
					start = Math.min(start, this.next[i]);
				}
				if (start == this.script.length()) {
					return false;
				}
				if (matchesAt(start)) {
					this.position = end();
					return true;
				}
				this.position = start + 1;
			}
		}

		/**
		 * The pattern sees a piece of the script, a bigger one as long as the end of the piece had a say in the result:
		 * a matcher on the whole script would copy it on Android each time it is set to another place.
		 */
		private boolean matchesAt(final int start) {
			if (ScriptCallPattern.this.atWordStart && (start > 0) && isAsciiWordChar(this.script.charAt(start - 1))) {
				return false;
			}
			this.windowStart = Math.max(0, start - 1);
			for (long length = FIRST_WINDOW;; length *= 2) {
				final int windowEnd = (int) Math.min(this.script.length(), start + length);
				this.matcher.reset(this.script.substring(this.windowStart, windowEnd));
				this.matcher.region(start - this.windowStart, windowEnd - this.windowStart);
				final boolean matches = this.matcher.lookingAt();
				if (!this.matcher.hitEnd() || (windowEnd == this.script.length())) {
					return matches;
				}
			}
		}

		String group(final int group) {
			return this.matcher.group(group);
		}

		int end() {
			return this.windowStart + this.matcher.end();
		}
	}

	private static boolean isAsciiWordChar(final char c) {
		return ((c >= 'a') && (c <= 'z')) || ((c >= 'A') && (c <= 'Z')) || ((c >= '0') && (c <= '9')) || (c == '_');
	}
}
