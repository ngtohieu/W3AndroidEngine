package com.etheller.warsmash.launcher;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The launcher's map lists by folder: a tree of the folders the maps lie in (the game data's own Maps, and the player's
 * own Custom Maps), one folder open at a time with the way down to it, a way up and the folders below it. The tree is
 * made from the maps of the list, so it is the folder structure of the sources and a folder without maps is not in it.
 */
public final class MapFolders {
	/** The folder ids of the two top folders; every other id continues one of them with a slash and a folder name. */
	public static final String DATA = "d";
	public static final String OWN = "o";

	/** Folders deeper than the map search goes are folded into the last one that is searched. */
	public static final int MAX_DEPTH = 8;

	/** What a row of the open folder's view is. */
	public enum Kind {
		/** A folder of the way from the top down to the open folder, the last one being the open folder itself. */
		PATH,
		/** Goes to the folder above the open one. */
		UP,
		/** A folder in the open one. */
		FOLDER,
		MAP,
		/** A file of the player's folders that is not a map. */
		SKIPPED
	}

	/** A folder of the tree. */
	public static final class Folder {
		/** Stable and path-like: "" for the top, "d/frozenthrone", "o/custom/dota". Lower case, so one folder per name. */
		public final String id;
		/** The folder's own name; null for the two top folders, whose names are the launcher's words. */
		private final String name;
		public final Folder parent;
		public final List<Folder> subs = new ArrayList<>();
		public final List<GameCatalog.MapEntry> maps = new ArrayList<>();
		public final List<MapListCache.Skipped> skipped = new ArrayList<>();

		Folder(final String id, final String name, final Folder parent) {
			this.id = id;
			this.name = name;
			this.parent = parent;
		}

		/** What the folder is called on the page, in the language the launcher speaks now. */
		public String title() {
			return this.name == null ? MapSections.topTitle(this.id.equals(OWN)) : this.name;
		}

		/** How many levels this folder lies below the top. */
		public int depth() {
			return this.parent == null ? 0 : this.parent.depth() + 1;
		}

		/** The folder with this id in this one or below it, else null. */
		public Folder find(final String wanted) {
			if (this.id.equals(wanted)) {
				return this;
			}
			for (final Folder sub : this.subs) {
				final Folder found = sub.find(wanted);
				if (found != null) {
					return found;
				}
			}
			return null;
		}

		/** The maps in this folder and below it that pass the filter. */
		public int count(final Predicate<GameCatalog.MapEntry> filter) {
			int count = 0;
			for (final GameCatalog.MapEntry map : this.maps) {
				if (filter.test(map)) {
					count++;
				}
			}
			for (final Folder sub : this.subs) {
				count += sub.count(filter);
			}
			return count;
		}

		/** Whether anything is listed in this folder or below it: a map that passes the filter or a file to tell of. */
		boolean shows(final Predicate<GameCatalog.MapEntry> filter) {
			if (!this.skipped.isEmpty()) {
				return true;
			}
			for (final GameCatalog.MapEntry map : this.maps) {
				if (filter.test(map)) {
					return true;
				}
			}
			for (final Folder sub : this.subs) {
				if (sub.shows(filter)) {
					return true;
				}
			}
			return false;
		}
	}

	/** A row of the view of the open folder. */
	public static final class Row {
		public final Kind kind;
		/** The folder's name for a folder row; the file's name for a skipped file; else null. */
		public final String title;
		/** The folder a folder row goes to. */
		public final String target;
		/** How far a path row is indented: its level below the top. */
		public final int indent;
		/** The maps below a folder row that pass the filter; -1 for the other rows. */
		public final int count;
		public final GameCatalog.MapEntry map;
		public final MapListCache.Skipped left;

		Row(final Kind kind, final String title, final String target, final int indent, final int count,
				final GameCatalog.MapEntry map, final MapListCache.Skipped left) {
			this.kind = kind;
			this.title = title;
			this.target = target;
			this.indent = indent;
			this.count = count;
			this.map = map;
			this.left = left;
		}
	}

	private MapFolders() {
	}

	/**
	 * Makes the tree of the maps, and of the files that cannot be read, by their paths. Folders come in name order, not
	 * minding capitals; the maps of a folder keep the order they were given in.
	 */
	public static Folder build(final List<GameCatalog.MapEntry> maps, final List<MapListCache.Skipped> skipped) {
		final Folder top = new Folder("", "", null);
		for (final GameCatalog.MapEntry map : maps) {
			folderOf(top, map.path).maps.add(map);
		}
		if (skipped != null) {
			for (final MapListCache.Skipped left : skipped) {
				folderOf(top, left.path).skipped.add(left);
			}
		}
		sort(top);
		return top;
	}

	private static void sort(final Folder folder) {
		if (folder.parent == null) {
			// The game data before the player's own folders.
			folder.subs.sort(Comparator.comparingInt((final Folder sub) -> sub.id.startsWith(OWN) ? 1 : 0));
		}
		else {
			folder.subs.sort(Comparator.comparing((final Folder sub) -> sub.name.toLowerCase(Locale.ROOT))
					.thenComparing(sub -> sub.name));
		}
		for (final Folder sub : folder.subs) {
			sort(sub);
		}
	}

	/** The folder a path lies in; the folders on the way are made as they are needed. */
	private static Folder folderOf(final Folder top, final String path) {
		Folder folder = sub(top, MapSections.isOwn(path) ? OWN : DATA, null);
		final String below = CampaignChoice.mapFolder(path);
		if (!below.isEmpty()) {
			int depth = 0;
			for (final String part : below.split("/")) {
				if (part.isEmpty()) {
					continue;
				}
				if (++depth > MAX_DEPTH) {
					break;
				}
				folder = sub(folder, folder.id + "/" + part.toLowerCase(Locale.ROOT), CampaignChoice.folderName(part));
			}
		}
		return folder;
	}

	private static Folder sub(final Folder parent, final String id, final String title) {
		for (final Folder sub : parent.subs) {
			if (sub.id.equals(id)) {
				return sub;
			}
		}
		final Folder made = new Folder(id, title, parent);
		parent.subs.add(made);
		return made;
	}

	/** The id of the folder a map lies in. */
	public static String idOf(final String path) {
		final Folder top = new Folder("", "", null);
		return folderOf(top, path).id;
	}

	/**
	 * The map that is chosen once a map of the list is deleted: the one that was, unless it is the deleted one. Then the
	 * next one of its folder that can be played, else the one before it, else null for the list's own first choice.
	 */
	public static String chosenAfter(final List<GameCatalog.MapEntry> maps, final String deleted, final String chosen) {
		if (!deleted.equals(chosen)) {
			return chosen;
		}
		final String folder = idOf(deleted);
		String before = null;
		boolean passed = false;
		for (final GameCatalog.MapEntry map : maps) {
			if (map.path.equals(deleted)) {
				passed = true;
			}
			else if ((map.issue == MapIssue.NONE) && idOf(map.path).equals(folder)) {
				if (passed) {
					return map.path;
				}
				before = map.path;
			}
		}
		return before;
	}

	/**
	 * The folder to open: the one that was kept when it still is in the tree. When it is gone (a folder was deleted, a
	 * map pack removed), the nearest one above it that remains, short of a root folder, else the top; with nothing kept,
	 * the folder of the chosen map, else the top.
	 */
	public static Folder open(final Folder top, final String kept, final String chosenMap) {
		if (kept != null) {
			for (String id = kept; !id.isEmpty(); id = id.substring(0, Math.max(0, id.lastIndexOf('/')))) {
				final Folder found = top.find(id);
				if (found != null) {
					return found;
				}
				if (id.indexOf('/') == id.lastIndexOf('/')) {
					break;
				}
			}
			return top;
		}
		if (chosenMap != null) {
			final Folder found = top.find(idOf(chosenMap));
			if (found != null) {
				return found;
			}
		}
		return top;
	}

	/**
	 * What the open folder shows, in order: the way from the top down to it, a way up when it is not the top, the
	 * folders in it with the number of maps in them that pass the filter, then its maps, then its files that are not
	 * maps. A folder with nothing to show under the filter is left out.
	 */
	public static List<Row> view(final Folder open, final Predicate<GameCatalog.MapEntry> filter) {
		final List<Row> rows = new ArrayList<>();
		final List<Folder> way = new ArrayList<>();
		for (Folder folder = open; folder.parent != null; folder = folder.parent) {
			way.add(0, folder);
		}
		for (int i = 0; i < way.size(); i++) {
			rows.add(new Row(Kind.PATH, way.get(i).title(), way.get(i).id, i, -1, null, null));
		}
		if (open.parent != null) {
			rows.add(new Row(Kind.UP, null, open.parent.id, way.size(), -1, null, null));
		}
		for (final Folder sub : open.subs) {
			if (sub.shows(filter)) {
				rows.add(new Row(Kind.FOLDER, sub.title(), sub.id, way.size(), sub.count(filter), null, null));
			}
		}
		for (final GameCatalog.MapEntry map : open.maps) {
			if (filter.test(map)) {
				rows.add(new Row(Kind.MAP, null, null, way.size(), -1, map, null));
			}
		}
		for (final MapListCache.Skipped left : open.skipped) {
			rows.add(new Row(Kind.SKIPPED, MapSections.fileName(left.path), null, way.size(), -1, null, left));
		}
		return rows;
	}

	/** Every map passes. */
	public static boolean all(final GameCatalog.MapEntry map) {
		return true;
	}
}
