package com.etheller.warsmash.launcher;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * What the map lists are narrowed to: words of a map's name or file name, and a number of players. A search lists the
 * maps of all folders in one list; the number of players alone keeps the folders, with what they hold of it.
 */
public final class MapFilter {
	private static final Pattern MARKS = Pattern.compile("\\p{M}+");
	private static final Pattern SPACES = Pattern.compile("\\s+");

	private String text = "";
	private String[] words = {};
	private int players;
	private int changes;

	public String text() {
		return this.text;
	}

	public void setText(final String text) {
		if (this.text.equals(text)) {
			return;
		}
		this.text = text;
		final String plain = plain(text).trim();
		this.words = plain.isEmpty() ? new String[0] : SPACES.split(plain);
		this.changes++;
	}

	/** @param players 0 for any number */
	public void setPlayers(final int players) {
		if (this.players != players) {
			this.players = players;
			this.changes++;
		}
	}

	public void clear() {
		setText("");
		setPlayers(0);
	}

	/** Another number after every change. */
	public int changes() {
		return this.changes;
	}

	public boolean isActive() {
		return (this.words.length > 0) || (this.players != 0);
	}

	public boolean passes(final GameCatalog.MapEntry map) {
		if ((this.players != 0) && (map.players != this.players)) {
			return false;
		}
		for (final String word : this.words) {
			if (!searched(map).contains(word)) {
				return false;
			}
		}
		return true;
	}

	/** What a map is found by, made once: a search asks every map again with every letter. */
	private static String searched(final GameCatalog.MapEntry map) {
		if (map.searched == null) {
			final String name = map.label != null ? map.label : map.name;
			map.searched = plain(GlueText.plain(name == null ? "" : name) + "\n" + MapSections.fileName(map.path));
		}
		return map.searched;
	}

	private static String plain(final String text) {
		return MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
	}

	/** The rows of a map list: the open folder's view, or the maps found in all folders. */
	public List<MapFolders.Row> rows(final MapFolders.Folder top, final MapFolders.Folder open) {
		if (!isActive()) {
			return MapFolders.view(open, MapFolders::all);
		}
		final List<MapFolders.Row> rows = new ArrayList<>();
		if (this.words.length > 0) {
			addFound(top, rows);
			return rows;
		}
		for (final MapFolders.Row row : MapFolders.view(open, this::passes)) {
			// A file that is no map has no number of players.
			if ((row.kind != MapFolders.Kind.SKIPPED) && ((row.kind != MapFolders.Kind.FOLDER) || (row.count > 0))) {
				rows.add(row);
			}
		}
		return rows;
	}

	private void addFound(final MapFolders.Folder folder, final List<MapFolders.Row> rows) {
		for (final MapFolders.Folder sub : folder.subs) {
			addFound(sub, rows);
		}
		for (final GameCatalog.MapEntry map : folder.maps) {
			if (passes(map)) {
				rows.add(new MapFolders.Row(MapFolders.Kind.MAP, null, null, 0, -1, map, null));
			}
		}
	}

	/** Whether these rows name a map or a folder with one, or only the way to an empty folder. */
	public static boolean hasMaps(final List<MapFolders.Row> rows) {
		for (final MapFolders.Row row : rows) {
			if ((row.kind == MapFolders.Kind.MAP) || (row.kind == MapFolders.Kind.FOLDER)) {
				return true;
			}
		}
		return false;
	}

	/** The numbers of players to choose from: 0 for any, then those the maps of the list have. */
	public int[] playerChoices(final List<GameCatalog.MapEntry> maps) {
		final TreeSet<Integer> counts = new TreeSet<>();
		counts.add(0);
		counts.add(this.players);
		for (final GameCatalog.MapEntry map : maps) {
			if (map.players > 0) {
				counts.add(map.players);
			}
		}
		final int[] choices = new int[counts.size()];
		int i = 0;
		for (final int count : counts) {
			choices[i++] = count;
		}
		return choices;
	}

	/** The items of the menu with these choices; any number is worded as what the menu chooses. */
	public static String[] playerLabels(final int[] choices, final String any) {
		final String[] labels = new String[choices.length];
		for (int i = 0; i < choices.length; i++) {
			labels[i] = choices[i] == 0 ? any : Integer.toString(choices[i]);
		}
		return labels;
	}

	/** Where the number of players chosen stands among the choices. */
	public int chosenPlayers(final int[] choices) {
		for (int i = 0; i < choices.length; i++) {
			if (choices[i] == this.players) {
				return i;
			}
		}
		return 0;
	}
}
