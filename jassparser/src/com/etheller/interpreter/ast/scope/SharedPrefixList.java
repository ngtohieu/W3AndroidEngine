package com.etheller.interpreter.ast.scope;

import java.util.AbstractList;
import java.util.Arrays;

/**
 * A list that can start as another one is without copying it: {@link #shareFrom} takes the array of the other list,
 * reads of it what was there then, and adds to a tail of its own. The other list goes on adding to the array, past what
 * is held in common. Read for every instruction a script runs, so the array is a plain one.
 */
class SharedPrefixList<T> extends AbstractList<T> {

	private Object[] head = new Object[0];
	private int headSize;
	/** Whether the array was taken from another list, which is the one that adds to it. */
	private boolean headTaken;
	/** How much of the own array other lists have too. */
	private int headLent;
	/** What was added after an array that was taken. */
	private Object[] tail = new Object[0];
	private int tailSize;

	@SuppressWarnings("unchecked")
	@Override
	public final T get(final int index) {
		if (index < this.headSize) {
			return (T) this.head[index];
		}
		return (T) this.tail[tailIndex(index)];
	}

	private int tailIndex(final int index) {
		final int inTail = index - this.headSize;
		if (inTail >= this.tailSize) {
			throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + size());
		}
		return inTail;
	}

	@Override
	public int size() {
		return this.headSize + this.tailSize;
	}

	@Override
	public boolean add(final T element) {
		if (this.headTaken) {
			if (this.tailSize == this.tail.length) {
				this.tail = Arrays.copyOf(this.tail, grown(this.tailSize));
			}
			this.tail[this.tailSize++] = element;
		}
		else {
			if (this.headSize == this.head.length) {
				this.head = Arrays.copyOf(this.head, grown(this.headSize));
				this.headLent = 0;
			}
			this.head[this.headSize++] = element;
		}
		return true;
	}

	private static int grown(final int size) {
		return Math.max(16, size + (size >> 1));
	}

	@Override
	public T set(final int index, final T element) {
		final T previous = get(index);
		if (index >= this.headSize) {
			this.tail[index - this.headSize] = element;
			return previous;
		}
		if (this.headTaken || (index < this.headLent)) {
			ownAll();
		}
		this.head[index] = element;
		return previous;
	}

	private void ownAll() {
		final int size = size();
		final Object[] all = Arrays.copyOf(this.head, size);
		System.arraycopy(this.tail, 0, all, this.headSize, this.tailSize);
		this.head = all;
		this.headSize = size;
		this.headTaken = false;
		this.headLent = 0;
		this.tail = new Object[0];
		this.tailSize = 0;
	}

	void ensureCapacity(final int capacity) {
		if (!this.headTaken && (capacity > this.head.length)) {
			this.head = Arrays.copyOf(this.head, capacity);
			this.headLent = 0;
		}
	}

	void trimToSize() {
		if (this.headTaken) {
			this.tail = Arrays.copyOf(this.tail, this.tailSize);
		}
		else if (this.head.length > this.headSize) {
			this.head = Arrays.copyOf(this.head, this.headSize);
			this.headLent = 0;
		}
	}

	/** Makes this list equal to the other one; later changes of either are not seen by the other. */
	void shareFrom(final SharedPrefixList<T> other) {
		if (other.tailSize > 0) {
			other.ownAll();
		}
		if (!other.headTaken) {
			other.headLent = other.headSize;
		}
		this.head = other.head;
		this.headSize = other.headSize;
		this.headTaken = true;
		this.headLent = 0;
		this.tail = new Object[0];
		this.tailSize = 0;
	}
}
