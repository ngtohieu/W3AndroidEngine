package com.etheller.warsmash.datasources;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The files of a data folder: their paths as stored on disk, found by the lower case path. The paths are packed and the
 * table holds positions and hash codes only; a map of strings took 317 bytes for each of the 175 thousand files of an
 * unpacked game, 55 MB of the heap of a phone.
 */
final class StoredPaths {
	private final PackedPaths paths;
	/** The position + 1 of each path in its slot, 0 for an empty one. */
	private final int[] positions;
	/** The hash code of the lower case path in the slot, which answers most misses without reading a path. */
	private final int[] hashes;
	private final int mask;
	/**
	 * The stored paths that differ from another one in case alone, which a case sensitive file system has; null when
	 * there are none. A path spelled as one of them is that file.
	 */
	final Set<String> caseTwins;

	/** The paths in the order of the walk: of those that differ in case alone the last one is found. */
	StoredPaths(final List<String> stored) {
		int capacity = 16;
		while ((capacity * 2) < (stored.size() * 3)) {
			capacity <<= 1;
		}
		this.positions = new int[capacity];
		this.hashes = new int[capacity];
		this.mask = capacity - 1;
		Set<String> twins = null;
		for (int i = 0; i < stored.size(); i++) {
			final String path = stored.get(i);
			final String key = path.toLowerCase(Locale.US);
			final int hash = key.hashCode();
			int slot = firstSlot(hash);
			while (this.positions[slot] != 0) {
				if (this.hashes[slot] == hash) {
					final String twin = stored.get(this.positions[slot] - 1);
					if (twin.toLowerCase(Locale.US).equals(key)) {
						if (!twin.equals(path)) {
							if (twins == null) {
								twins = new HashSet<>();
							}
							twins.add(twin);
							twins.add(path);
						}
						break;
					}
				}
				slot = (slot + 1) & this.mask;
			}
			this.positions[slot] = i + 1;
			this.hashes[slot] = hash;
		}
		this.caseTwins = twins;
		this.paths = PackedPaths.of(stored);
	}

	List<String> list() {
		return this.paths;
	}

	/** Whether a path with this hash code of its lower case form may be there. */
	boolean hasHash(final int hash) {
		for (int slot = firstSlot(hash); this.positions[slot] != 0; slot = (slot + 1) & this.mask) {
			if (this.hashes[slot] == hash) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The path as stored, or null.
	 *
	 * @param hash the hash code of its lower case form
	 * @param key  the path in any case, with the separators of the disk
	 */
	String find(final String key, final int hash) {
		for (int slot = firstSlot(hash); this.positions[slot] != 0; slot = (slot + 1) & this.mask) {
			if (this.hashes[slot] == hash) {
				final String path = this.paths.get(this.positions[slot] - 1);
				if (isSame(path, key)) {
					return path;
				}
			}
		}
		return null;
	}

	private static boolean isSame(final String path, final String key) {
		if (path.length() == key.length()) {
			int i = 0;
			while ((i < path.length()) && (path.charAt(i) < 128) && (lower(path.charAt(i)) == lower(key.charAt(i)))) {
				i++;
			}
			if (i == path.length()) {
				return true;
			}
			if ((path.charAt(i) < 128) && (key.charAt(i) < 128)) {
				return false;
			}
		}
		return path.toLowerCase(Locale.US).equals(key.toLowerCase(Locale.US));
	}

	private static char lower(final char c) {
		return (c >= 'A') && (c <= 'Z') ? (char) (c + ('a' - 'A')) : c;
	}

	private int firstSlot(final int hash) {
		final int mixed = hash * 0x9E3779B9;
		return (mixed ^ (mixed >>> 15)) & this.mask;
	}
}
