package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.DestructableFrameState.Page;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/**
 * Makes the {@link DestructableFrameState} of each frame from that of the frame before: what changed since gets a new
 * page, everything else stays the pages the frames before have. Simulation thread only.
 */
public final class DestructableRows {
	private static final int PAGE_ROWS = DestructableFrameState.PAGE_ROWS;
	private static final int PAGE_BITS = DestructableFrameState.PAGE_BITS;

	private DestructableFrameState last = DestructableFrameState.NONE;
	private Page[] pages = this.last.pages;
	private int pageCount;
	private int count;
	/** Counts the states given out, see {@link Page#madeFor}. */
	private long making;
	private boolean written;
	private int restarts;
	private long changesTaken;
	private long[] keys = new long[64];

	public DestructableFrameState write(final List<CDestructable> destructables, final CDestructableChanges changes) {
		final int total = destructables.size();
		if (this.written && (this.restarts == changes.restarts()) && changes.isKnownSince(this.changesTaken)) {
			for (long i = this.changesTaken; i < changes.count(); i++) {
				take(changes.get(i));
			}
			if ((this.count != total) || (this.pageCount > (16 + ((this.count * 4) / PAGE_ROWS)))) {
				// not told of every one, or many pages with few rows left
				writeAll(destructables);
			}
		}
		else {
			writeAll(destructables);
		}
		this.written = true;
		this.restarts = changes.restarts();
		this.changesTaken = changes.count();
		if ((this.pages != this.last.pages) || (this.making == 0)) {
			this.last = new DestructableFrameState(this.pages, this.pageCount, this.count);
			this.making++;
		}
		return this.last;
	}

	/** The row of a destructable that was made, changed or removed becomes what it is now. */
	private void take(final CDestructable destructable) {
		final int handle = destructable.getHandleId();
		final int row = DestructableFrameState.find(this.pages, this.pageCount, handle);
		final int page = row >> PAGE_BITS;
		final int at = row & (PAGE_ROWS - 1);
		if (destructable.isRemovedFromGame()) {
			if ((row >= 0) && (this.pages[page].serial[at] == destructable.getCreationSerial())) {
				remove(page, at);
			}
			return;
		}
		if (row < 0) {
			insert(destructable);
			return;
		}
		final Page now = this.pages[page];
		final float life = lifeOf(destructable);
		final byte flags = flagsOf(destructable);
		if ((now.serial[at] == destructable.getCreationSerial()) && same(now.x[at], destructable.getX())
				&& same(now.y[at], destructable.getY())) {
			if (!same(now.life[at], life) || (now.flags[at] != flags)) {
				final Page changed = changeable(page);
				changed.life[at] = life;
				changed.flags[at] = flags;
			}
			return;
		}
		final Page changed = new Page(now.handle, now.serial.clone(), now.x.clone(), now.y.clone(), now.life.clone(),
				now.flags.clone(), this.making);
		set(changed, at, destructable);
		changeablePages(this.pageCount)[page] = changed;
	}

	/** The page as one whose life and flags no frame has yet. */
	private Page changeable(final int page) {
		Page now = this.pages[page];
		if (now.madeFor != this.making) {
			now = new Page(now.handle, now.serial, now.x, now.y, now.life.clone(), now.flags.clone(), this.making);
			changeablePages(this.pageCount)[page] = now;
		}
		return now;
	}

	/** The list of pages as one no frame has yet, with room for so many. */
	private Page[] changeablePages(final int room) {
		if ((this.pages == this.last.pages) || (this.pages.length < room)) {
			this.pages = Arrays.copyOf(this.pages, Math.max(room, this.pageCount));
		}
		return this.pages;
	}

	private void remove(final int page, final int at) {
		final Page now = this.pages[page];
		final int rows = now.handle.length - 1;
		final Page[] changed = changeablePages(this.pageCount);
		if (rows == 0) {
			System.arraycopy(changed, page + 1, changed, page, this.pageCount - page - 1);
			changed[--this.pageCount] = null;
		}
		else {
			final Page left = new Page(rows, this.making);
			copy(now, 0, left, 0, at);
			copy(now, at + 1, left, at, rows - at);
			changed[page] = left;
		}
		this.count--;
	}

	private void insert(final CDestructable destructable) {
		final int page = Math.max(0, DestructableFrameState.pageOf(this.pages, this.pageCount, destructable.getHandleId()));
		this.count++;
		if (this.pageCount == 0) {
			final Page only = new Page(1, this.making);
			set(only, 0, destructable);
			changeablePages(1)[0] = only;
			this.pageCount = 1;
			return;
		}
		final Page now = this.pages[page];
		final int rows = now.handle.length;
		final int at = -1 - Arrays.binarySearch(now.handle, destructable.getHandleId());
		if (rows < PAGE_ROWS) {
			final Page more = new Page(rows + 1, this.making);
			copy(now, 0, more, 0, at);
			set(more, at, destructable);
			copy(now, at, more, at + 1, rows - at);
			changeablePages(this.pageCount)[page] = more;
			return;
		}
		// New handles are mostly the highest: a full last page stays whole and the next one begins.
		final int split = (page == (this.pageCount - 1)) && (at == rows) ? rows : rows / 2;
		final Page[] changed = changeablePages(this.pageCount + 1);
		System.arraycopy(changed, page + 1, changed, page + 2, this.pageCount - page - 1);
		this.pageCount++;
		final boolean inFirst = at < split;
		final Page first = split == rows ? now : new Page(split + (inFirst ? 1 : 0), this.making);
		final Page second = new Page((rows - split) + (inFirst ? 0 : 1), this.making);
		if (inFirst) {
			copy(now, 0, first, 0, at);
			set(first, at, destructable);
			copy(now, at, first, at + 1, split - at);
			copy(now, split, second, 0, rows - split);
		}
		else {
			if (first != now) {
				copy(now, 0, first, 0, split);
			}
			copy(now, split, second, 0, at - split);
			set(second, at - split, destructable);
			copy(now, at, second, (at - split) + 1, rows - at);
		}
		changed[page] = first;
		changed[page + 1] = second;
	}

	/** Every destructable; a page that comes out as it was stays the one the frames have. */
	private void writeAll(final List<CDestructable> destructables) {
		final int total = destructables.size();
		if (this.keys.length < total) {
			this.keys = new long[Math.max(total, this.keys.length * 2)];
		}
		boolean sorted = true;
		int previous = Integer.MIN_VALUE;
		for (int i = 0; i < total; i++) {
			final int handle = destructables.get(i).getHandleId();
			this.keys[i] = (((long) handle) << 32) | i;
			if (handle <= previous) {
				sorted = false;
			}
			previous = handle;
		}
		if (!sorted) {
			Arrays.sort(this.keys, 0, total);
		}
		final int needed = ((total + PAGE_ROWS) - 1) / PAGE_ROWS;
		final Page[] before = this.pages;
		final int pagesBefore = this.pageCount;
		final Page[] all = new Page[needed];
		boolean same = needed == pagesBefore;
		Page scratch = null;
		for (int i = 0; i < needed; i++) {
			final int first = i * PAGE_ROWS;
			final int rows = Math.min(PAGE_ROWS, total - first);
			if ((scratch == null) || (scratch.handle.length != rows)) {
				scratch = new Page(rows, this.making);
			}
			for (int at = 0; at < rows; at++) {
				set(scratch, at, destructables.get((int) this.keys[first + at]));
			}
			if ((i < pagesBefore) && isSame(before[i], scratch)) {
				all[i] = before[i];
			}
			else {
				all[i] = scratch;
				scratch = null;
				same = false;
			}
		}
		if (!same) {
			this.pages = all;
			this.pageCount = needed;
		}
		this.count = total;
	}

	private static boolean isSame(final Page a, final Page b) {
		return Arrays.equals(a.handle, b.handle) && Arrays.equals(a.serial, b.serial) && Arrays.equals(a.x, b.x)
				&& Arrays.equals(a.y, b.y) && Arrays.equals(a.life, b.life) && Arrays.equals(a.flags, b.flags);
	}

	private static boolean same(final float a, final float b) {
		return Float.floatToIntBits(a) == Float.floatToIntBits(b);
	}

	private static void copy(final Page from, final int start, final Page to, final int at, final int rows) {
		System.arraycopy(from.handle, start, to.handle, at, rows);
		System.arraycopy(from.serial, start, to.serial, at, rows);
		System.arraycopy(from.x, start, to.x, at, rows);
		System.arraycopy(from.y, start, to.y, at, rows);
		System.arraycopy(from.life, start, to.life, at, rows);
		System.arraycopy(from.flags, start, to.flags, at, rows);
	}

	private static void set(final Page page, final int at, final CDestructable destructable) {
		page.handle[at] = destructable.getHandleId();
		page.serial[at] = destructable.getCreationSerial();
		page.x[at] = destructable.getX();
		page.y[at] = destructable.getY();
		page.life[at] = lifeOf(destructable);
		page.flags[at] = flagsOf(destructable);
	}

	private static float lifeOf(final CDestructable destructable) {
		final float maxLife = destructable.getMaxLife();
		return maxLife > 0 ? destructable.getLife() / maxLife : 0f;
	}

	private static byte flagsOf(final CDestructable destructable) {
		return (byte) (WorldObjectFrameState.VISIBLE
				| (destructable.isDead() ? WorldObjectFrameState.DEAD : 0)
				| (destructable.isBlighted() ? WorldObjectFrameState.BLIGHTED : 0)
				| (destructable.getDestType().getTargetedAs().contains(CTargetType.TREE)
						? WorldObjectFrameState.TREE : 0));
	}
}
