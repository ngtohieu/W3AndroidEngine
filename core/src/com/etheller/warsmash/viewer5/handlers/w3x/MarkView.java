package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.util.Vector4;

/** What of the ground the camera has in view, for its meshes and the marks on it. */
public final class MarkView {
	/** Heights in the shader come out of maps of half the precision, and what lies at the edge may be rounded into it. */
	private static final float MARGIN = 16;

	private Vector4[] planes;
	private float lowest;
	private float highest;

	/** @param lowest the height nothing of the ground or the water lies below, and highest the one nothing lies above */
	public MarkView set(final Vector4[] planes, final float lowest, final float highest) {
		this.planes = planes;
		this.lowest = lowest;
		this.highest = highest;
		return this;
	}

	/** Tiles along one side of the smallest blocks the ground's meshes are cut to. */
	private static final int TILE_BLOCK = 4;

	/**
	 * The rectangle of a grid of ground tiles that holds every tile which may be seen. The grid is halved until the
	 * blocks in view are small: a long strip of tiles can pass the test of every plane without any part of it in view.
	 *
	 * @param out first column, first row, columns and rows of the rectangle; columns and rows are 0 when no tile may
	 *            be seen
	 */
	public void tilesInView(final float originX, final float originY, final float tileSize, final int columns,
			final int rows, final int[] out) {
		out[0] = columns;
		out[1] = rows;
		out[2] = 0;
		out[3] = 0;
		addTilesInView(originX, originY, tileSize, 0, 0, columns, rows, out);
		// gathered as first and end, returned as first and count
		if (out[2] == 0) {
			out[0] = 0;
			out[1] = 0;
		}
		else {
			out[2] -= out[0];
			out[3] -= out[1];
		}
	}

	private void addTilesInView(final float originX, final float originY, final float tileSize, final int column,
			final int row, final int endColumn, final int endRow, final int[] bounds) {
		if ((column >= bounds[0]) && (row >= bounds[1]) && (endColumn <= bounds[2]) && (endRow <= bounds[3])) {
			return;
		}
		if (!mayShow(originX + (column * tileSize), originY + (row * tileSize), originX + (endColumn * tileSize),
				originY + (endRow * tileSize), this.lowest, this.highest)) {
			return;
		}
		final int width = endColumn - column;
		final int height = endRow - row;
		if ((width <= TILE_BLOCK) && (height <= TILE_BLOCK)) {
			bounds[0] = Math.min(bounds[0], column);
			bounds[1] = Math.min(bounds[1], row);
			bounds[2] = Math.max(bounds[2], endColumn);
			bounds[3] = Math.max(bounds[3], endRow);
		}
		else if (width >= height) {
			final int middle = column + (width / 2);
			addTilesInView(originX, originY, tileSize, column, row, middle, endRow, bounds);
			addTilesInView(originX, originY, tileSize, middle, row, endColumn, endRow, bounds);
		}
		else {
			final int middle = row + (height / 2);
			addTilesInView(originX, originY, tileSize, column, row, endColumn, middle, bounds);
			addTilesInView(originX, originY, tileSize, column, middle, endColumn, endRow, bounds);
		}
	}
	/** Whether anything in the box may be seen. */
	boolean mayShow(final float x0, final float y0, final float x1, final float y1, final float z0, final float z1) {
		return hidingPlane(x0, y0, x1, y1, z0, z1, -1) < 0;
	}

	/**
	 * The plane the whole box lies behind, -1 when anything in it may be seen. What is out of view mostly stays behind
	 * the plane it was behind before, so that one is asked first.
	 *
	 * @param before what this answered for the box last time
	 */
	int hidingPlane(final float x0, final float y0, final float x1, final float y1, final float z0, final float z1,
			final int before) {
		if ((before >= 0) && isBehind(this.planes[before], x0, y0, x1, y1, z0, z1)) {
			return before;
		}
		for (int i = 0; i < this.planes.length; i++) {
			if (isBehind(this.planes[i], x0, y0, x1, y1, z0, z1)) {
				return i;
			}
		}
		return -1;
	}

	private static boolean isBehind(final Vector4 plane, final float x0, final float y0, final float x1,
			final float y1, final float z0, final float z1) {
		final float x = plane.x >= 0 ? x1 : x0;
		final float y = plane.y >= 0 ? y1 : y0;
		final float z = plane.z >= 0 ? z1 : z0;
		return ((plane.x * x) + (plane.y * y) + (plane.z * z) + plane.w) < -MARGIN;
	}

	float getLowest() {
		return this.lowest;
	}

	float getHighest() {
		return this.highest;
	}
}
