package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

/**
 * State of every destructable at the end of one simulation step. A map has thousands of trees and most steps change
 * none of them, so the rows lie in pages that the frames share: a page is never written again once a frame has it, and
 * the frame of a step holds new pages only for what changed in it (made by {@link DestructableRows}).
 * <p>
 * Reader: the render thread, after publication. The number of a row holds until the frame's rows are others; it is found
 * by {@link #indexOf} and is not an index into the order of the rows. The flags are those of
 * {@link WorldObjectFrameState}.
 */
public final class DestructableFrameState {
	static final int PAGE_BITS = 7;
	static final int PAGE_ROWS = 1 << PAGE_BITS;
	private static final int PAGE_MASK = PAGE_ROWS - 1;

	/** Up to {@link #PAGE_ROWS} rows by ascending handle; every array has as many elements as there are rows. */
	static final class Page {
		final int[] handle;
		/** The creation serial of the destructable (see {@link UnitFrameState#serial}). */
		final int[] serial;
		final float[] x;
		final float[] y;
		/** Fraction of the maximum. */
		final float[] life;
		final byte[] flags;
		/** The state it was made for; its writer may still change it until that state is given out. */
		final long madeFor;

		Page(final int[] handle, final int[] serial, final float[] x, final float[] y, final float[] life,
				final byte[] flags, final long madeFor) {
			this.handle = handle;
			this.serial = serial;
			this.x = x;
			this.y = y;
			this.life = life;
			this.flags = flags;
			this.madeFor = madeFor;
		}

		Page(final int rows, final long madeFor) {
			this(new int[rows], new int[rows], new float[rows], new float[rows], new float[rows], new byte[rows],
					madeFor);
		}
	}

	static final DestructableFrameState NONE = new DestructableFrameState(new Page[0], 0, 0);

	final Page[] pages;
	final int pageCount;
	public final int count;

	DestructableFrameState(final Page[] pages, final int pageCount, final int count) {
		this.pages = pages;
		this.pageCount = pageCount;
		this.count = count;
	}

	/** Row of the handle, or -1. */
	public int indexOf(final int handle) {
		return find(this.pages, this.pageCount, handle);
	}

	/** Row of the destructable with the handle and creation serial, or -1. */
	public int indexOf(final int handle, final int serial) {
		return indexOf(handle, serial, -1);
	}

	/** As {@link #indexOf(int, int)}, looking first where the destructable was in another frame. */
	public int indexOf(final int handle, final int serial, final int hint) {
		int row = hint;
		if ((hint < 0) || ((hint >> PAGE_BITS) >= this.pageCount)
				|| ((hint & PAGE_MASK) >= this.pages[hint >> PAGE_BITS].handle.length) || (handle(hint) != handle)) {
			row = indexOf(handle);
		}
		return (row >= 0) && (serial(row) == serial) ? row : -1;
	}

	static int find(final Page[] pages, final int pageCount, final int handle) {
		final int page = pageOf(pages, pageCount, handle);
		if (page < 0) {
			return -1;
		}
		final int at = java.util.Arrays.binarySearch(pages[page].handle, handle);
		return at >= 0 ? (page << PAGE_BITS) | at : -1;
	}

	/** The last page that begins with the handle or a lower one, or -1. */
	static int pageOf(final Page[] pages, final int pageCount, final int handle) {
		int low = 0;
		int high = pageCount - 1;
		while (low <= high) {
			final int middle = (low + high) >>> 1;
			if (pages[middle].handle[0] <= handle) {
				low = middle + 1;
			}
			else {
				high = middle - 1;
			}
		}
		return high;
	}

	/** The row after this one by handle, or -1; -1 for the first. */
	public int nextRow(final int row) {
		int page = row < 0 ? 0 : row >> PAGE_BITS;
		int at = row < 0 ? 0 : (row & PAGE_MASK) + 1;
		if ((page < this.pageCount) && (at >= this.pages[page].handle.length)) {
			page++;
			at = 0;
		}
		return page < this.pageCount ? (page << PAGE_BITS) | at : -1;
	}

	public int handle(final int row) {
		return this.pages[row >> PAGE_BITS].handle[row & PAGE_MASK];
	}

	public int serial(final int row) {
		return this.pages[row >> PAGE_BITS].serial[row & PAGE_MASK];
	}

	public float x(final int row) {
		return this.pages[row >> PAGE_BITS].x[row & PAGE_MASK];
	}

	public float y(final int row) {
		return this.pages[row >> PAGE_BITS].y[row & PAGE_MASK];
	}

	/** Life as a fraction of the maximum. */
	public float life(final int row) {
		return this.pages[row >> PAGE_BITS].life[row & PAGE_MASK];
	}

	public int flags(final int row) {
		return this.pages[row >> PAGE_BITS].flags[row & PAGE_MASK];
	}
}
