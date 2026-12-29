package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.etheller.warsmash.util.KeyMarks;

/**
 * What the shop window of the Hero Arena console reads from the tooltips of the goods. Warcraft III has no recipes:
 * maps join items by triggers, and a map like DotA names the parts in the tooltip under "Requires:", a part a line
 * ("Sange - 2050 (Enchanted Artifacts)", "2x Mithril Hammer - 1610", "Recipe - 900"). Where a tooltip has no such
 * lines there is no tree; nothing is guessed.
 */
final class ArenaRecipes {
	private static final Pattern CODE = Pattern.compile("\\|(?:[cC][0-9a-fA-F]{8}|[rR]|([nN])|(\\|))");
	private static final Pattern PART = Pattern
			.compile("^(?:(\\d+)\\s*[xX]\\s+)?(.+?)\\s*-\\s*(\\d+)\\s*(?:\\((.+?)\\))?\\s*$");
	private static final Pattern TRAILING_COST = Pattern.compile("\\s*-\\s*\\d+\\s*$");
	private static final Pattern HOTKEY = Pattern.compile("\\s*[\\[(][A-Za-z0-9][\\])]\\s*");
	private static final String[] VERBS = { "purchase ", "buy ", "hire ", "train ", "recruit " };

	/** One line of a "Requires:" list. */
	static final class Part {
		final int count;
		/** The part's name, or several names a line offers as alternatives ("A or B"). */
		final String[] names;
		final int cost;
		/** The shop the tooltip names for the part, or null. */
		final String shop;

		Part(final int count, final String[] names, final int cost, final String shop) {
			this.count = count;
			this.names = names;
			this.cost = cost;
			this.shop = shop;
		}
	}

	private ArenaRecipes() {
	}

	/** The text without its colour codes, with the game's line breaks as new lines. */
	static String plain(final String text) {
		if (text == null) {
			return "";
		}
		final Matcher code = CODE.matcher(text);
		final StringBuffer out = new StringBuffer(text.length());
		while (code.find()) {
			code.appendReplacement(out, code.group(1) != null ? "\n" : code.group(2) != null ? "|" : "");
		}
		return code.appendTail(out).toString();
	}

	/**
	 * The name of the goods as a "Requires:" line would name them: the tooltip without its colours, its verb
	 * ("Purchase", "Hire"), its hotkey and a price after a dash.
	 */
	static String name(final String tip) {
		String name = KeyMarks.without(plain(tip).trim());
		final String lower = name.toLowerCase(Locale.ROOT);
		for (final String verb : VERBS) {
			if (lower.startsWith(verb)) {
				name = name.substring(verb.length());
				break;
			}
		}
		name = HOTKEY.matcher(name).replaceAll(" ");
		name = TRAILING_COST.matcher(name).replaceAll("");
		return name.trim();
	}

	/** The key two names are matched by: lower case, inner spaces single. */
	static String key(final String name) {
		return name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
	}

	/** Looks a part's name up, also as the singular of a plural ("Mithril Hammers"). */
	static <T> T find(final Map<String, T> byKey, final String name) {
		final String key = key(name);
		T found = byKey.get(key);
		if ((found == null) && key.endsWith("s")) {
			found = byKey.get(key.substring(0, key.length() - 1));
		}
		return found;
	}

	/** @return the parts the tooltip lists under "Requires:", empty when it lists none */
	static List<Part> parts(final String uberTip) {
		final List<Part> parts = new ArrayList<>();
		final List<String> lines = section(uberTip, "requires:");
		for (final String line : lines) {
			final Matcher matcher = PART.matcher(line);
			if (!matcher.matches()) {
				continue;
			}
			final int count = matcher.group(1) == null ? 1 : Integer.parseInt(matcher.group(1));
			final String[] names = matcher.group(2).split("\\s+or\\s+");
			for (int i = 0; i < names.length; i++) {
				names[i] = names[i].trim();
			}
			parts.add(new Part(count, names, Integer.parseInt(matcher.group(3)),
					matcher.group(4) == null ? null : matcher.group(4).trim()));
		}
		return parts;
	}

	/** The lines the tooltip lists under "Gives:" (the bonuses), empty when it has none. */
	static List<String> gives(final String uberTip) {
		return section(uberTip, "gives:");
	}

	/** The first line of a tooltip that has text, for a one line summary; null when it has none. */
	static String firstLine(final String uberTip) {
		for (final String raw : plain(uberTip).split("\n")) {
			final String line = raw.trim();
			if (!line.isEmpty()) {
				return line;
			}
		}
		return null;
	}

	/** The non-empty lines after the heading, up to the first empty line after them. */
	private static List<String> section(final String uberTip, final String heading) {
		final List<String> lines = new ArrayList<>();
		final String text = plain(uberTip);
		final int at = text.toLowerCase(Locale.ROOT).indexOf(heading);
		if (at < 0) {
			return lines;
		}
		final String rest = text.substring(at + heading.length());
		for (final String raw : rest.split("\n", -1)) {
			final String line = raw.trim();
			if (line.isEmpty()) {
				if (!lines.isEmpty()) {
					break;
				}
				continue;
			}
			lines.add(line);
		}
		return lines;
	}
}
