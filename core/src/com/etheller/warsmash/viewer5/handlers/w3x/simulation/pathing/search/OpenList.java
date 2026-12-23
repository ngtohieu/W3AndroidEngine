package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.Arrays;

/**
 * The nodes of a search still to be looked at, the lowest cost first and of equal ones the one put in last. Nodes are
 * numbers below the capacity; {@link #forget} has to be called for each before its first use in a search.
 */
final class OpenList {
	private static final int NOT_IN_LIST = -1;

	/** The cost in the high half; in the low one a number that falls with every put, so the newest is the smallest. */
	private long[] keys = new long[256];
	private int[] nodes = new int[256];
	private int[] positions = new int[0];
	private int size;
	private int nextOrder;

	void clear(final int capacity) {
		if (this.positions.length < capacity) {
			this.positions = new int[capacity];
		}
		this.size = 0;
		this.nextOrder = Integer.MAX_VALUE;
	}

	void forget(final int node) {
		this.positions[node] = NOT_IN_LIST;
	}

	boolean isEmpty() {
		return this.size == 0;
	}

	/** Adds the node, or moves it up when it is in the list with a higher cost. */
	void put(final int node, final int cost) {
		int position = this.positions[node];
		if (position == NOT_IN_LIST) {
			position = this.size++;
			if (position == this.nodes.length) {
				this.nodes = Arrays.copyOf(this.nodes, position * 2);
				this.keys = Arrays.copyOf(this.keys, position * 2);
			}
		}
		final long key = ((long) cost << 32) | this.nextOrder--;
		while (position > 0) {
			final int above = (position - 1) >> 1;
			if (this.keys[above] < key) {
				break;
			}
			set(position, this.nodes[above], this.keys[above]);
			position = above;
		}
		set(position, node, key);
	}

	int take() {
		final int taken = this.nodes[0];
		this.positions[taken] = NOT_IN_LIST;
		final int last = --this.size;
		if (last > 0) {
			final int node = this.nodes[last];
			final long key = this.keys[last];
			int position = 0;
			int below = 1;
			while (below < last) {
				if (((below + 1) < last) && (this.keys[below + 1] < this.keys[below])) {
					below++;
				}
				if (key < this.keys[below]) {
					break;
				}
				set(position, this.nodes[below], this.keys[below]);
				position = below;
				below = (position * 2) + 1;
			}
			set(position, node, key);
		}
		return taken;
	}

	private void set(final int position, final int node, final long key) {
		this.nodes[position] = node;
		this.keys[position] = key;
		this.positions[node] = position;
	}
}
