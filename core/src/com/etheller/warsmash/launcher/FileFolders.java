package com.etheller.warsmash.launcher;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;

import com.etheller.warsmash.util.HiddenFiles;
import com.etheller.warsmash.util.ManyFiles;

/**
 * The replays and the custom campaigns by folder, shown as {@link MapFolders} shows the maps: one folder open at a time
 * with the way down to it, a way up and the folders below it. The tree is made from the items of the list, so a folder
 * without any is not in it, and a list without folders shows its items alone.
 */
public final class FileFolders<T> {
	/** A row of the open folder's view: a folder row as the map list draws it, or an item. */
	public static final class Row<T> {
		/** null for an item's row. */
		public final MapFolders.Row folder;
		public final T item;

		private Row(final MapFolders.Row folder, final T item) {
			this.folder = folder;
			this.item = item;
		}
	}

	/** A file found below a folder. */
	static final class Found {
		final ManyFiles.Facts facts;
		/** The folders from the searched one down to the file's, with slashes; "" for a file at the top. */
		final String folder;

		private Found(final ManyFiles.Facts facts, final String folder) {
			this.facts = facts;
			this.folder = folder;
		}
	}

	private static final class Folder<T> {
		/** As the map folders name theirs: "" for the top, else the way down in lower case. */
		private final String id;
		private final String name;
		private final Folder<T> parent;
		private final List<Folder<T>> subs = new ArrayList<>();
		private final List<T> items = new ArrayList<>();

		private Folder(final String id, final String name, final Folder<T> parent) {
			this.id = id;
			this.name = name;
			this.parent = parent;
		}

		private Folder<T> find(final String wanted) {
			if (this.id.equals(wanted)) {
				return this;
			}
			for (final Folder<T> sub : this.subs) {
				final Folder<T> found = sub.find(wanted);
				if (found != null) {
					return found;
				}
			}
			return null;
		}

		private int count() {
			int count = this.items.size();
			for (final Folder<T> sub : this.subs) {
				count += sub.count();
			}
			return count;
		}

		private void sort() {
			this.subs.sort((a, b) -> compareNames(a.name, b.name));
			for (final Folder<T> sub : this.subs) {
				sub.sort();
			}
		}
	}

	private final Folder<T> top = new Folder<>("", null, null);

	/**
	 * @param folderOf the folder of an item as {@link Found#folder} words it; the items of a folder keep their order
	 */
	public FileFolders(final List<T> items, final Function<? super T, String> folderOf) {
		for (final T item : items) {
			Folder<T> folder = this.top;
			for (final String part : folderOf.apply(item).split("/")) {
				if (!part.isEmpty()) {
					folder = sub(folder, part);
				}
			}
			folder.items.add(item);
		}
		this.top.sort();
	}

	private static <T> Folder<T> sub(final Folder<T> parent, final String name) {
		final String id = (parent.parent == null ? "" : parent.id + "/") + name.toLowerCase(Locale.ROOT);
		for (final Folder<T> sub : parent.subs) {
			if (sub.id.equals(id)) {
				return sub;
			}
		}
		final Folder<T> made = new Folder<>(id, name, parent);
		parent.subs.add(made);
		return made;
	}

	private static int compareNames(final String a, final String b) {
		final int order = a.toLowerCase(Locale.ROOT).compareTo(b.toLowerCase(Locale.ROOT));
		return order != 0 ? order : a.compareTo(b);
	}

	/**
	 * The id of the folder to open: the one that was kept, or the top when it is gone; with nothing kept, the folder of
	 * the chosen item, null for none.
	 */
	public String open(final String kept, final String chosenFolder) {
		final String wanted = kept != null ? kept : chosenFolder == null ? "" : chosenFolder.toLowerCase(Locale.ROOT);
		return this.top.find(wanted) != null ? wanted : "";
	}

	/** What the open folder shows, in the order of {@link MapFolders#view}. */
	public List<Row<T>> view(final String openId) {
		final Folder<T> open = this.top.find(openId);
		final List<Folder<T>> way = new ArrayList<>();
		for (Folder<T> folder = open; folder.parent != null; folder = folder.parent) {
			way.add(0, folder);
		}
		final List<Row<T>> rows = new ArrayList<>();
		for (int i = 0; i < way.size(); i++) {
			rows.add(folderRow(MapFolders.Kind.PATH, way.get(i), i, -1));
		}
		if (open.parent != null) {
			rows.add(folderRow(MapFolders.Kind.UP, open.parent, way.size(), -1));
		}
		for (final Folder<T> sub : open.subs) {
			rows.add(folderRow(MapFolders.Kind.FOLDER, sub, way.size(), sub.count()));
		}
		for (final T item : open.items) {
			rows.add(new Row<>(null, item));
		}
		return rows;
	}

	private static <T> Row<T> folderRow(final MapFolders.Kind kind, final Folder<T> folder, final int indent,
			final int count) {
		return new Row<>(new MapFolders.Row(kind, kind == MapFolders.Kind.UP ? null : folder.name, folder.id, indent,
				count, null, null), null);
	}

	/**
	 * The files with a wanted name in a folder and in the folders below it, as deep as the map folders go: the nearer
	 * ones first, then by the way to them; within a folder in no order.
	 */
	static List<Found> search(final File root, final Predicate<String> wanted) {
		final List<Found> found = new ArrayList<>();
		List<String> level = Collections.singletonList("");
		for (int depth = 0; !level.isEmpty() && (depth <= MapFolders.MAX_DEPTH); depth++) {
			final List<String> below = new ArrayList<>();
			for (final String folder : level) {
				final List<ManyFiles.Facts> files = ManyFiles
						.lookInto(folder.isEmpty() ? root : new File(root, folder));
				if (files == null) {
					continue;
				}
				for (final ManyFiles.Facts file : files) {
					final String name = file.file.getName();
					if (HiddenFiles.isHidden(name)) {
						continue;
					}
					if (file.isDirectory) {
						below.add(folder.isEmpty() ? name : folder + "/" + name);
					}
					else if (file.isFile && wanted.test(name)) {
						found.add(new Found(file, folder));
					}
				}
			}
			below.sort(FileFolders::compareNames);
			level = below;
		}
		return found;
	}
}
