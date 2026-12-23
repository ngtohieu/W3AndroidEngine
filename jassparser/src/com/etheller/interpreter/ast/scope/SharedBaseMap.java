package com.etheller.interpreter.ast.scope;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * The names of a program and of the programs made from it: what was there when {@link #shareFrom} was called is one map
 * that both only read, and each keeps what it defines later, also over a name of the common map, for itself. Values are
 * never null.
 */
final class SharedBaseMap<V> extends AbstractMap<String, V> {
	/** Never written to once it is here. */
	private Map<String, V> base = new HashMap<>();
	private HashMap<String, V> own = new HashMap<>();
	private int ownOverBase;

	@Override
	public V get(final Object key) {
		final V value = this.own.get(key);
		return value != null ? value : this.base.get(key);
	}

	@Override
	public boolean containsKey(final Object key) {
		return this.own.containsKey(key) || this.base.containsKey(key);
	}

	@Override
	public int size() {
		return (this.base.size() + this.own.size()) - this.ownOverBase;
	}

	@Override
	public V put(final String key, final V value) {
		if (value == null) {
			throw new NullPointerException(key);
		}
		final V previous = this.own.put(key, value);
		if (previous != null) {
			return previous;
		}
		final V under = this.base.get(key);
		if (under != null) {
			this.ownOverBase++;
		}
		return under;
	}

	@Override
	public V remove(final Object key) {
		if (this.base.containsKey(key)) {
			this.own = merged();
			this.base = new HashMap<>();
			this.ownOverBase = 0;
		}
		return this.own.remove(key);
	}

	private HashMap<String, V> merged() {
		final HashMap<String, V> all = new HashMap<>(this.base);
		all.putAll(this.own);
		return all;
	}

	/** Makes this map equal to the other one; later changes of either are not seen by the other. */
	void shareFrom(final SharedBaseMap<V> other) {
		if (!other.own.isEmpty()) {
			other.base = other.base.isEmpty() ? other.own : other.merged();
			other.own = new HashMap<>();
			other.ownOverBase = 0;
		}
		this.base = other.base;
		this.own = new HashMap<>();
		this.ownOverBase = 0;
	}

	@Override
	public Set<Entry<String, V>> entrySet() {
		return new AbstractSet<Entry<String, V>>() {
			@Override
			public Iterator<Entry<String, V>> iterator() {
				return new Entries();
			}

			@Override
			public int size() {
				return SharedBaseMap.this.size();
			}
		};
	}

	/** The common names that have no own value, then the own ones. */
	private final class Entries implements Iterator<Entry<String, V>> {
		private final Iterator<Entry<String, V>> ofBase = SharedBaseMap.this.base.entrySet().iterator();
		private final Iterator<Entry<String, V>> ofOwn = SharedBaseMap.this.own.entrySet().iterator();
		private Entry<String, V> next = find();

		private Entry<String, V> find() {
			while (this.ofBase.hasNext()) {
				final Entry<String, V> entry = this.ofBase.next();
				if (!SharedBaseMap.this.own.containsKey(entry.getKey())) {
					return entry;
				}
			}
			return this.ofOwn.hasNext() ? this.ofOwn.next() : null;
		}

		@Override
		public boolean hasNext() {
			return this.next != null;
		}

		@Override
		public Entry<String, V> next() {
			final Entry<String, V> entry = this.next;
			if (entry == null) {
				throw new NoSuchElementException();
			}
			this.next = find();
			return new SimpleImmutableEntry<>(entry);
		}
	}
}
