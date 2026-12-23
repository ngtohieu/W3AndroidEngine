package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core;

import java.util.AbstractMap;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

/**
 * What the conditions of one check read and write: the values of the ability's store, with those of the check on top.
 * It is thrown away after the check. The interface checks abilities too, on one device only, so a check must leave
 * nothing in the store of the simulation.
 */
public final class ABCheckStore extends AbstractMap<String, Object> {
	private static final Object REMOVED = new Object();

	private final Map<String, Object> abilityStore;
	// A check has a handful of values of its own and there are many checks: looking through them beats hashing.
	private String[] keys = new String[4];
	private Object[] values = new Object[4];
	private int count;

	public ABCheckStore(final Map<String, Object> abilityStore) {
		this.abilityStore = abilityStore;
	}

	private int indexOf(final Object key) {
		for (int i = 0; i < this.count; i++) {
			if (this.keys[i].equals(key)) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public Object get(final Object key) {
		final int index = indexOf(key);
		if (index < 0) {
			return this.abilityStore.get(key);
		}
		return this.values[index] == REMOVED ? null : this.values[index];
	}

	@Override
	public boolean containsKey(final Object key) {
		final int index = indexOf(key);
		return index < 0 ? this.abilityStore.containsKey(key) : this.values[index] != REMOVED;
	}

	@Override
	public Object put(final String key, final Object value) {
		final Object previous = get(key);
		set(key, value);
		return previous;
	}

	@Override
	public Object remove(final Object key) {
		final Object previous = get(key);
		set((String) key, REMOVED);
		return previous;
	}

	private void set(final String key, final Object value) {
		int index = indexOf(key);
		if (index < 0) {
			index = this.count++;
			if (index == this.keys.length) {
				this.keys = Arrays.copyOf(this.keys, index * 2);
				this.values = Arrays.copyOf(this.values, index * 2);
			}
			this.keys[index] = key;
		}
		this.values[index] = value;
	}

	@Override
	public Set<Entry<String, Object>> entrySet() {
		throw new UnsupportedOperationException();
	}
}
