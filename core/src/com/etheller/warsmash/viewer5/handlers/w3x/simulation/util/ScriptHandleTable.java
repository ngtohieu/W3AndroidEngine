package com.etheller.warsmash.viewer5.handlers.w3x.simulation.util;

import java.util.Arrays;
import java.util.Set;
import java.util.function.UnaryOperator;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

/**
 * The handles a script asked the id of, by pool and id. Handles of the main pool are numbered one after another from
 * a first id, so they sit in blocks of neighbouring ids; everything else (the small pools, ids a script made up)
 * is in a map. A script can ask for millions of them. Abilities count from an id millions above the first one, so
 * there are only blocks for ids that were asked.
 */
public final class ScriptHandleTable implements SavedAddedFields {
	private static final int DENSE_POOL = 0;
	private static final int MAX_DENSE = 1 << 26;
	private static final int PAGE_BITS = 6;
	private static final int PAGE_SIZE = 1 << PAGE_BITS;
	private static final int BLOCK_PAGES = 1 << 10;
	private static final int PAGE_BLOCK_BITS = PAGE_BITS + 10;
	private static final int PAGE_BLOCK_MASK = (1 << PAGE_BLOCK_BITS) - 1;
	private static final int FIRST_SLOTS = 1 << 21;
	private static final int SLOT_BITS = 12;
	private static final int SLOT_BLOCK = 1 << SLOT_BITS;
	private static final int SLOT_MASK = SLOT_BLOCK - 1;

	private final int firstDenseId;
	/** The one array of saves from before the pages. */
	private Object[] dense;
	/** The entries as a save has them, blocks of small pages: many empty places between two entries take no room in it. */
	private Object[][][] pages;
	/** The entries of the game: one array for the first ids, which most handles have, and blocks for those above them. */
	@SavedTransient
	private Object[] first;
	@SavedTransient
	private Object[][] slots;
	@SavedTransient
	private boolean saving;
	private LongObjectMap sparse;
	/** The blocks made since the empty ones were last let go, and how many it takes until that is done again. */
	@SavedTransient
	private int newBlocks;
	@SavedTransient
	private int newBlocksAllowed;

	public ScriptHandleTable(final int firstDenseId) {
		this.firstDenseId = firstDenseId;
		clear();
	}

	private void clear() {
		this.first = new Object[0];
		this.slots = new Object[1][];
	}

	public Object get(final int pool, final int id) {
		if (isDense(pool, id)) {
			if (this.pages != null) {
				unpack();
			}
			final int index = id - this.firstDenseId;
			final Object[] first = this.first;
			if (index < first.length) {
				return first[index];
			}
			final Object[][] slots = this.slots;
			final int block = index >> SLOT_BITS;
			return (block >= slots.length) || (slots[block] == null) ? null : slots[block][index & SLOT_MASK];
		}
		return this.sparse == null ? null : this.sparse.get(key(pool, id));
	}

	public void put(final int pool, final int id, final Object handle) {
		if (isDense(pool, id)) {
			if (handle == null) {
				remove(pool, id);
				return;
			}
			putDense(id - this.firstDenseId, handle);
			return;
		}
		if (this.sparse == null) {
			if (handle == null) {
				return;
			}
			this.sparse = new LongObjectMap();
		}
		this.sparse.put(key(pool, id), handle);
	}

	private void putDense(final int index, final Object handle) {
		if (this.pages != null) {
			unpack();
		}
		if (index < FIRST_SLOTS) {
			if (index >= this.first.length) {
				this.first = Arrays.copyOf(this.first,
						Math.min(FIRST_SLOTS, Math.max(this.first.length * 2, (index | (SLOT_BLOCK - 1)) + 1)));
			}
			this.first[index] = handle;
			return;
		}
		final int block = index >> SLOT_BITS;
		if (block >= this.slots.length) {
			this.slots = Arrays.copyOf(this.slots, block + 1);
		}
		if (this.slots[block] == null) {
			if (++this.newBlocks > this.newBlocksAllowed) {
				dropEmptyBlocks();
			}
			this.slots[block] = new Object[SLOT_BLOCK];
		}
		this.slots[block][index & SLOT_MASK] = handle;
	}

	/**
	 * A script that lets ids go for good gets ever higher ones, and leaves blocks behind that nothing is in any more.
	 * Done when there are twice as many blocks as the last time, not for each id given back.
	 */
	private void dropEmptyBlocks() {
		int left = 0;
		for (int i = 0; i < this.slots.length; i++) {
			if (this.slots[i] == null) {
				continue;
			}
			if (isEmpty(this.slots[i], 0, SLOT_BLOCK)) {
				this.slots[i] = null;
			}
			else {
				left++;
			}
		}
		this.newBlocks = 0;
		this.newBlocksAllowed = Math.max(16, left);
	}

	/** Puts what the operator gives in place of each entry of the main pool. */
	public void replaceDense(final UnaryOperator<Object> operator) {
		if (this.pages != null) {
			unpack();
		}
		replace(this.first, operator);
		for (final Object[] block : this.slots) {
			if (block != null) {
				replace(block, operator);
			}
		}
	}

	private static void replace(final Object[] slots, final UnaryOperator<Object> operator) {
		for (int i = 0; i < slots.length; i++) {
			if (slots[i] != null) {
				slots[i] = operator.apply(slots[i]);
			}
		}
	}

	/** Before the table is written to a save. */
	public void beginSave() {
		if (this.pages != null) {
			unpack();
		}
		final int end = Math.max(this.first.length, this.slots.length << SLOT_BITS);
		this.pages = new Object[(end + PAGE_BLOCK_MASK) >> PAGE_BLOCK_BITS][][];
		this.saving = true;
		pack(this.first, 0);
		for (int block = 0; block < this.slots.length; block++) {
			if (this.slots[block] != null) {
				pack(this.slots[block], block << SLOT_BITS);
			}
		}
	}

	private void pack(final Object[] from, final int firstIndex) {
		for (int start = 0; start < from.length; start += PAGE_SIZE) {
			if (isEmpty(from, start, start + PAGE_SIZE)) {
				continue;
			}
			final int index = firstIndex + start;
			final int pageBlock = index >> PAGE_BLOCK_BITS;
			if (this.pages[pageBlock] == null) {
				this.pages[pageBlock] = new Object[BLOCK_PAGES][];
			}
			this.pages[pageBlock][(index & PAGE_BLOCK_MASK) >> PAGE_BITS] = Arrays.copyOfRange(from, start,
					start + PAGE_SIZE);
		}
	}

	private static boolean isEmpty(final Object[] slots, final int start, final int end) {
		for (int i = start; i < end; i++) {
			if (slots[i] != null) {
				return false;
			}
		}
		return true;
	}

	/** A table just loaded keeps its pages: they are all it has. */
	public void endSave() {
		if (this.saving) {
			this.saving = false;
			this.pages = null;
		}
	}

	/** The first use of a loaded table. */
	private void unpack() {
		final Object[][][] pages = this.pages;
		this.pages = null;
		clear();
		for (int pageBlock = 0; pageBlock < pages.length; pageBlock++) {
			if (pages[pageBlock] == null) {
				continue;
			}
			for (int page = 0; page < BLOCK_PAGES; page++) {
				final Object[] from = pages[pageBlock][page];
				if (from == null) {
					continue;
				}
				for (int i = 0; i < PAGE_SIZE; i++) {
					if (from[i] != null) {
						putDense((pageBlock << PAGE_BLOCK_BITS) + (page << PAGE_BITS) + i, from[i]);
					}
				}
			}
		}
	}

	public void remove(final int pool, final int id) {
		if (isDense(pool, id)) {
			if (this.pages != null) {
				unpack();
			}
			final int index = id - this.firstDenseId;
			if (index < this.first.length) {
				this.first[index] = null;
				return;
			}
			final int block = index >> SLOT_BITS;
			if ((block < this.slots.length) && (this.slots[block] != null)) {
				this.slots[block][index & SLOT_MASK] = null;
			}
		}
		else if (this.sparse != null) {
			this.sparse.remove(key(pool, id));
		}
	}

	private boolean isDense(final int pool, final int id) {
		return (pool == DENSE_POOL) && (id >= this.firstDenseId) && (id - this.firstDenseId < MAX_DENSE);
	}

	private static long key(final int pool, final int id) {
		return (((long) pool) << 32) | (id & 0xFFFFFFFFL);
	}

	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("pages")) {
			clear();
			if (this.dense != null) {
				for (int i = 0; i < this.dense.length; i++) {
					if (this.dense[i] != null) {
						putDense(i, this.dense[i]);
					}
				}
				this.dense = null;
			}
		}
	}
}
