package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CWayGatePoint;

/** The points of a way in world coordinates, used again from search to search. */
public final class SearchPath {
	private float[] points = new float[64];
	private int count;
	/** The points that lie in way gates by their place in the way; null while there are none. */
	private CWayGatePoint[] gates;

	public void clear() {
		this.count = 0;
		this.gates = null;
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

	void add(final CPathPoint point) {
		add(point.x, point.y);
		if (point instanceof CWayGatePoint) {
			this.gates = this.gates == null ? new CWayGatePoint[this.count] : Arrays.copyOf(this.gates, this.count);
			this.gates[this.count - 1] = (CWayGatePoint) point;
		}
	}

	/** Takes over the points of another way after its start. */
	void copyAfterStart(final SearchPath other) {
		clear();
		for (int i = 1; i < other.count; i++) {
			final CWayGatePoint gate = other.getGate(i);
			if (gate != null) {
				add(gate);
			}
			else {
				add(other.getX(i), other.getY(i));
			}
		}
	}

	public void copy(final List<CPathPoint> other) {
		clear();
		for (final CPathPoint point : other) {
			add(point);
		}
	}

	public List<CPathPoint> toList() {
		final List<CPathPoint> list = new ArrayList<>(this.count + 1);
		for (int i = 0; i < this.count; i++) {
			final CWayGatePoint gate = getGate(i);
			list.add(gate != null ? gate : new CPathPoint(getX(i), getY(i)));
		}
		return list;
	}

	void setLast(final float x, final float y) {
		this.points[(this.count - 1) * 2] = x;
		this.points[((this.count - 1) * 2) + 1] = y;
	}

	/** The gate the point lies in, or null. */
	CWayGatePoint getGate(final int index) {
		return (this.gates == null) || (index >= this.gates.length) ? null : this.gates[index];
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
