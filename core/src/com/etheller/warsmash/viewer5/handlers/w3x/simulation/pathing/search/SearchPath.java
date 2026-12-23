package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.Arrays;

/** The points of a way in world coordinates, used again from search to search. */
public final class SearchPath {
	private float[] points = new float[64];
	private int count;

	public void clear() {
		this.count = 0;
	}

	public void add(final float x, final float y) {
		final int at = this.count * 2;
		if (at == this.points.length) {
			this.points = Arrays.copyOf(this.points, at * 2);
		}
		this.points[at] = x;
		this.points[at + 1] = y;
		this.count++;
	}

	public int size() {
		return this.count;
	}

	public float getX(final int index) {
		return this.points[index * 2];
	}

	public float getY(final int index) {
		return this.points[(index * 2) + 1];
	}
}
