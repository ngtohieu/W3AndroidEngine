package com.etheller.warsmash.units;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;

import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.util.StreamBytes;

/**
 * The tables read last from each file, for the next game of the process: reading the text of the game's tables takes
 * a good part of a game's loading, and they are the same files each time. A table is known by the content of its
 * files, so a map with a table of its own, or data that changed on the disk, never gets one of another game. Nobody is
 * given a kept table itself: the readers have rows of their own over its fields, which are copied when one changes.
 */
final class KeptTables {
	private KeptTables() {
	}

	/**
	 * The table of an SLK file, whose rows are only to be copied.
	 *
	 * @throws IOException when the file cannot be read or is damaged; nothing is kept of it then
	 */
	static DataTable slk(final String path, final InputStream file) throws IOException {
		final byte[] bytes = bytesOf(file);
		final byte[] content = KeptBetweenGames.digest(bytes);
		final String name = path.toLowerCase(Locale.ROOT);
		final DataTable known = KeptBetweenGames.find(name, content, DataTable.class);
		if (known != null) {
			return known;
		}
		final DataTable table = new DataTable(null);
		table.readSLK(new ByteArrayInputStream(bytes));
		return kept(name, content, table);
	}

	/** The table of text files read one over the other; an element is null for a file that is not there. */
	static DataTable txt(final String[] paths, final InputStream[] files) throws IOException {
		final byte[][] bytes = new byte[files.length][];
		for (int i = 0; i < files.length; i++) {
			bytes[i] = files[i] == null ? null : bytesOf(files[i]);
		}
		final byte[] content = KeptBetweenGames.digest(bytes);
		final String name = String.join("|", paths).toLowerCase(Locale.ROOT);
		final DataTable known = KeptBetweenGames.find(name, content, DataTable.class);
		if (known != null) {
			return known;
		}
		final DataTable table = new DataTable(null);
		for (final byte[] file : bytes) {
			if (file != null) {
				table.readTXT(new ByteArrayInputStream(file), true);
			}
		}
		return kept(name, content, table);
	}

	/** Packed, so that the rows a game does not change cost it nothing beside the kept ones. */
	private static DataTable kept(final String name, final byte[] content, final DataTable table) {
		table.compactFields(new HashMap<>());
		KeptBetweenGames.keep(name, content, table);
		return table;
	}

	private static byte[] bytesOf(final InputStream file) throws IOException {
		try (InputStream stream = file) {
			return StreamBytes.readAll(stream);
		}
	}
}
