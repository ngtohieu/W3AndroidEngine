package com.etheller.warsmash.units;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The fields of one object: an open addressing table of two arrays. The game's object data holds about a million
 * fields, which cost a hash map node each in the plain map.
 */
final class FieldMap {
	private StringKey[] keys;
	private FieldList[] values;
	private int size;
	// Set by compact(): the keys and values are exactly size long and sorted by spread(hash), and the entries are found
	// by binary search; the table takes up half as much, and the first change makes it an open addressing table again.
	private boolean sorted;
	// The array is another object's too: it is copied before a change in place.
	private boolean keysShared;
	private boolean valuesShared;

	/** The same fields; both go on with the arrays there are until one of them changes. */
	FieldMap copy() {
		this.keysShared = true;
		this.valuesShared = true;
		final FieldMap copy = new FieldMap();
		copy.keys = this.keys;
		copy.values = this.values;
		copy.size = this.size;
		copy.sorted = this.sorted;
		copy.keysShared = true;
		copy.valuesShared = true;
		return copy;
	}

	private void own() {
		if (this.keysShared && (this.keys != null)) {
			this.keys = this.keys.clone();
		}
		this.keysShared = false;
		ownValues();
	}

	private void ownValues() {
		if (this.valuesShared && (this.values != null)) {
			this.values = this.values.clone();
		}
		this.valuesShared = false;
	}

	int size() {
		return this.size;
	}

	FieldList get(final StringKey key) {
		if (this.keys == null) {
			return null;
		}
		if (this.sorted) {
			final int hash = key.hashCode();
			for (int i = firstWithHash(hash); (i < this.size) && (this.keys[i].hashCode() == hash); i++) {
				if (this.keys[i].equals(key)) {
					return this.values[i];
				}
			}
			return null;
		}
		// The names of an ability's levels (Cost1, Cost2 ...) have hashes in a row and lie next to each other: most
		// entries a search passes are other names, which their hash tells without comparing the text.
		final int hash = key.hashCode();
		final int mask = this.keys.length - 1;
		for (int i = firstSlot(hash);; i = (i + 1) & mask) {
			final StringKey found = this.keys[i];
			if (found == null) {
				return null;
			}
			if ((found.hashCode() == hash) && found.equals(key)) {
				return this.values[i];
			}
		}
	}

	/** The lookup of {@link #get(StringKey)} for a key not made yet: the same hash and the same case blind match. */
	FieldList get(final String name) {
		return get(name, StringKey.hashOf(name));
	}

	/** {@link #get(String)} with the {@link StringKey#hashOf(String)} of the name, to look it up in several tables. */
	FieldList get(final String name, final int hash) {
		final int slot = slotOf(name, hash);
		return slot < 0 ? null : this.values[slot];
	}

	/** Whether a name with the hash is there, to ask before the name itself is made. */
	boolean hasHash(final int hash) {
		if (this.keys == null) {
			return false;
		}
		if (this.sorted) {
			final int i = firstWithHash(hash);
			return (i < this.size) && (this.keys[i].hashCode() == hash);
		}
		final int mask = this.keys.length - 1;
		for (int i = firstSlot(hash);; i = (i + 1) & mask) {
			final StringKey found = this.keys[i];
			if ((found == null) || (found.hashCode() == hash)) {
				return found != null;
			}
		}
	}

	/** The highest number at the end of a name, 0 without one. */
	int highestNumberedName() {
		int highest = 0;
		if (this.keys != null) {
			for (final StringKey key : this.keys) {
				if (key != null) {
					highest = Math.max(highest, LevelFieldNames.levelOf(key.getString()));
				}
			}
		}
		return highest;
	}

	/** A new value for a field that is there. */
	void replace(final String name, final FieldList value) {
		ownValues();
		this.values[slotOf(name, StringKey.hashOf(name))] = value;
	}

	/**
	 * The names of an ability's levels (Cost1, Cost2 ...) have hashes in a row, which one after the other in the table
	 * would make long runs that every search of a missing field goes through. The factor is odd, so different hashes
	 * stay different.
	 */
	private static int spread(final int hash) {
		return hash * 0x9E3779B9;
	}

	/** Where the search for a hash begins: the top bits, so that the table is nearly in the order it is packed in. */
	private int firstSlot(final int hash) {
		return (int) (((spread(hash) & 0xFFFFFFFFL) * this.keys.length) >>> 32);
	}

	private int slotOf(final String name, final int hash) {
		if (this.keys == null) {
			return -1;
		}
		if (this.sorted) {
			for (int i = firstWithHash(hash); (i < this.size) && (this.keys[i].hashCode() == hash); i++) {
				if (this.keys[i].getString().equalsIgnoreCase(name)) {
					return i;
				}
			}
			return -1;
		}
		final int mask = this.keys.length - 1;
		for (int i = firstSlot(hash);; i = (i + 1) & mask) {
			final StringKey found = this.keys[i];
			if (found == null) {
				return -1;
			}
			if ((found.hashCode() == hash) && found.getString().equalsIgnoreCase(name)) {
				return i;
			}
		}
	}

	boolean containsKey(final String name) {
		return get(name) != null;
	}

	boolean containsKey(final StringKey key) {
		return get(key) != null;
	}

	void put(final StringKey key, final FieldList value) {
		unsort();
		if ((this.keys == null) || (((this.size + 1) * 4) > (this.keys.length * 3))) {
			resize(this.keys == null ? 4 : this.keys.length * 2);
		}
		own();
		final int hash = key.hashCode();
		final int mask = this.keys.length - 1;
		for (int i = firstSlot(hash);; i = (i + 1) & mask) {
			final StringKey found = this.keys[i];
			if (found == null) {
				this.keys[i] = key;
				this.values[i] = value;
				this.size++;
				return;
			}
			if ((found.hashCode() == hash) && found.equals(key)) {
				// An existing key keeps its spelling, as the plain map does.
				this.values[i] = value;
				return;
			}
		}
	}

	void remove(final StringKey key) {
		if (this.keys == null) {
			return;
		}
		unsort();
		own();
		final int hash = key.hashCode();
		final int mask = this.keys.length - 1;
		int i = firstSlot(hash);
		while (this.keys[i] != null) {
			if ((this.keys[i].hashCode() == hash) && this.keys[i].equals(key)) {
				this.keys[i] = null;
				this.values[i] = null;
				this.size--;
				// Entries that probed past the freed slot move up so that lookups still find them.
				for (int j = (i + 1) & mask; this.keys[j] != null; j = (j + 1) & mask) {
					final StringKey moveKey = this.keys[j];
					final FieldList moveValue = this.values[j];
					this.keys[j] = null;
					this.values[j] = null;
					this.size--;
					put(moveKey, moveValue);
				}
				return;
			}
			i = (i + 1) & mask;
		}
	}

	List<StringKey> keyList() {
		final List<StringKey> list = new ArrayList<>(this.size);
		if (this.keys != null) {
			for (final StringKey key : this.keys) {
				if (key != null) {
					list.add(key);
				}
			}
		}
		return list;
	}

	/**
	 * Packs the table for fields that are only read from here on. The open addressing table keeps a quarter to two
	 * thirds of its slots empty, which on the game's thirty-odd thousand objects is most of what their fields cost.
	 */
	void compact() {
		if (this.sorted || (this.keys == null)) {
			return;
		}
		final StringKey[] packedKeys = new StringKey[this.size];
		final FieldList[] packedValues = new FieldList[this.size];
		int count = 0;
		for (int i = 0; i < this.keys.length; i++) {
			final StringKey key = this.keys[i];
			if (key == null) {
				continue;
			}
			// the slots are in this order but for the few entries that found theirs taken
			final int order = spread(key.hashCode());
			int place = count++;
			while ((place > 0) && (Integer.compareUnsigned(spread(packedKeys[place - 1].hashCode()), order) > 0)) {
				packedKeys[place] = packedKeys[place - 1];
				packedValues[place] = packedValues[place - 1];
				place--;
			}
			packedKeys[place] = key;
			packedValues[place] = this.values[i];
		}
		this.keys = packedKeys;
		this.values = packedValues;
		this.keysShared = false;
		this.valuesShared = false;
		this.sorted = true;
	}

	/**
	 * Goes on with the arrays of an object packed before that has the same names, and the same values: the rows of a
	 * table nearly all have its columns, and an object made from another one repeats the rows it does not change.
	 */
	void share(final Map<SameElements, SameElements> known) {
		if (!this.sorted || (this.size == 0)) {
			return;
		}
		// a few of the names and values tell most rows apart, the comparison looks at all of them
		final int step = 1 + (this.size >> 3);
		int hash = this.size;
		for (int i = 0; i < this.size; i += step) {
			hash = (31 * hash) + this.keys[i].hashCode();
		}
		final SameElements names = new SameElements(this.keys, hash);
		final SameElements knownNames = known.putIfAbsent(names, names);
		if (knownNames != null) {
			this.keys = (StringKey[]) knownNames.array;
		}
		this.keysShared = true;
		for (int i = 0; i < this.size; i += step) {
			hash = (31 * hash) + System.identityHashCode(this.values[i]);
		}
		final SameElements row = new SameElements(this.values, hash);
		final SameElements knownRow = known.putIfAbsent(row, row);
		if (knownRow != null) {
			this.values = (FieldList[]) knownRow.array;
		}
		this.valuesShared = true;
	}

	/** An array as a key: equal to one that holds the very same objects. */
	static final class SameElements {
		private final Object[] array;
		private final int hash;

		private SameElements(final Object[] array, final int hash) {
			this.array = array;
			this.hash = hash;
		}

		@Override
		public int hashCode() {
			return this.hash;
		}

		@Override
		public boolean equals(final Object obj) {
			if (!(obj instanceof SameElements)) {
				return false;
			}
			final Object[] other = ((SameElements) obj).array;
			if ((((SameElements) obj).hash != this.hash) || (other.length != this.array.length)) {
				return false;
			}
			for (int i = 0; i < other.length; i++) {
				if (other[i] != this.array[i]) {
					return false;
				}
			}
			return true;
		}
	}

	/** The first index with the key hash, or where it would be. */
	private int firstWithHash(final int hash) {
		final int order = spread(hash) + Integer.MIN_VALUE;
		int low = 0;
		int high = this.size;
		while (low < high) {
			final int middle = (low + high) >>> 1;
			if ((spread(this.keys[middle].hashCode()) + Integer.MIN_VALUE) < order) {
				low = middle + 1;
			}
			else {
				high = middle;
			}
		}
		return low;
	}

	private void unsort() {
		if (!this.sorted) {
			return;
		}
		this.sorted = false;
		final StringKey[] packedKeys = this.keys;
		final FieldList[] packedValues = this.values;
		// at its full size from the start: in a smaller one the packed order would fill the first slots in one run
		int capacity = 4;
		while (((packedKeys.length + 1) * 4) > (capacity * 3)) {
			capacity *= 2;
		}
		this.keys = new StringKey[capacity];
		this.values = new FieldList[capacity];
		this.keysShared = false;
		this.valuesShared = false;
		this.size = 0;
		for (int i = 0; i < packedKeys.length; i++) {
			put(packedKeys[i], packedValues[i]);
		}
	}

	private void resize(final int capacity) {
		final StringKey[] oldKeys = this.keys;
		final FieldList[] oldValues = this.values;
		this.keys = new StringKey[capacity];
		this.values = new FieldList[capacity];
		this.keysShared = false;
		this.valuesShared = false;
		this.size = 0;
		for (int i = 0; oldKeys != null && i < oldKeys.length; i++) {
			if (oldKeys[i] != null) {
				put(oldKeys[i], oldValues[i]);
			}
		}
	}
}
