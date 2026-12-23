package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CCliffLayout;

/**
 * The corners of the drawn terrain. A big map has more than two hundred thousand of them, so their values are kept in
 * arrays and not in an object each: the water row by row, as it is drawn, the rest column by column, as the cliffs are
 * laid out.
 */
public final class RenderCorners implements CCliffLayout.Corners {
	private static final int MAP_EDGE = 1;
	private static final int RAMP = 2;
	private static final int BLIGHT = 4;
	private static final int WATER = 8;
	private static final int BOUNDARY = 16;
	private static final int CLIFF = 32;
	private static final int ROMP = 64;
	private static final int HIDE_CLIFF = 128;
	private static final int OPEN_CLIFF = 256;
	private static final int DEEP = 512;

	private final int columns;
	private final int rows;
	private final float[] groundHeights;
	private final float[] waterHeights;
	private final short[] flags;
	private final byte[] groundTextures;
	private final byte[] groundVariations;
	private final byte[] cliffTextures;
	private final byte[] cliffVariations;
	private final byte[] layerHeights;

	/** @param corners the corners of the map file, a row at a time */
	public RenderCorners(final Corner[][] corners) {
		this.rows = corners.length;
		this.columns = corners[0].length;
		final int count = this.columns * this.rows;
		this.groundHeights = new float[count];
		this.waterHeights = new float[count];
		this.flags = new short[count];
		this.groundTextures = new byte[count];
		this.groundVariations = new byte[count];
		this.cliffTextures = new byte[count];
		this.cliffVariations = new byte[count];
		this.layerHeights = new byte[count];
		for (int y = 0; y < this.rows; y++) {
			for (int x = 0; x < this.columns; x++) {
				final Corner corner = corners[y][x];
				final int index = index(x, y);
				this.groundHeights[index] = corner.getGroundHeight();
				this.waterHeights[(y * this.columns) + x] = corner.getWaterHeight();
				this.groundTextures[index] = (byte) corner.getGroundTexture();
				this.groundVariations[index] = (byte) corner.getGroundVariation();
				this.cliffTextures[index] = (byte) corner.getCliffTexture();
				this.cliffVariations[index] = (byte) corner.getCliffVariation();
				this.layerHeights[index] = (byte) corner.getLayerHeight();
				set(x, y, MAP_EDGE, corner.getMapEdge() != 0);
				set(x, y, RAMP, corner.isRamp());
				set(x, y, BLIGHT, corner.getBlight() != 0);
				set(x, y, WATER, corner.getWater() != 0);
				set(x, y, BOUNDARY, corner.getBoundary() != 0);
			}
		}
	}

	private int index(final int x, final int y) {
		if ((y < 0) || (y >= this.rows)) {
			// it would be a corner of another column
			throw new ArrayIndexOutOfBoundsException(y);
		}
		return (x * this.rows) + y;
	}

	private boolean has(final int x, final int y, final int flag) {
		return (this.flags[index(x, y)] & flag) != 0;
	}

	private void set(final int x, final int y, final int flag, final boolean on) {
		final int index = index(x, y);
		this.flags[index] = (short) (on ? (this.flags[index] | flag) : (this.flags[index] & ~flag));
	}

	/** The water heights of all corners, row by row; nothing changes them. */
	float[] waterHeights() {
		return this.waterHeights;
	}

	public float getWaterHeight(final int x, final int y) {
		return this.waterHeights[(y * this.columns) + x];
	}

	public float getGroundHeight(final int x, final int y) {
		return this.groundHeights[index(x, y)];
	}

	public void setGroundHeight(final int x, final int y, final float height) {
		this.groundHeights[index(x, y)] = height;
	}

	/** As {@link Corner#computeFinalGroundHeight()}. */
	public float computeFinalGroundHeight(final int x, final int y) {
		final int index = index(x, y);
		return (this.groundHeights[index] + this.layerHeights[index]) - 2.0f;
	}

	/** Whether the corner is at the map's edge or in its boundary. */
	public boolean isBoundaryOrEdge(final int x, final int y) {
		return has(x, y, MAP_EDGE | BOUNDARY);
	}

	public boolean isBoundary(final int x, final int y) {
		return has(x, y, BOUNDARY);
	}

	public boolean hasWater(final int x, final int y) {
		return has(x, y, WATER);
	}

	public boolean isBlighted(final int x, final int y) {
		return has(x, y, BLIGHT);
	}

	public void setBlighted(final int x, final int y, final boolean blighted) {
		set(x, y, BLIGHT, blighted);
	}

	/** Whether the water over the corner is deep enough for the shore waves. */
	public boolean isDeep(final int x, final int y) {
		return has(x, y, DEEP);
	}

	public void setDeep(final int x, final int y, final boolean deep) {
		set(x, y, DEEP, deep);
	}

	public int getGroundTexture(final int x, final int y) {
		return this.groundTextures[index(x, y)];
	}

	public void setGroundTexture(final int x, final int y, final int texture) {
		this.groundTextures[index(x, y)] = (byte) texture;
	}

	public int getGroundVariation(final int x, final int y) {
		return this.groundVariations[index(x, y)];
	}

	public void setGroundVariation(final int x, final int y, final int variation) {
		this.groundVariations[index(x, y)] = (byte) variation;
	}

	public int getCliffVariation(final int x, final int y) {
		return this.cliffVariations[index(x, y)];
	}

	@Override
	public int getLayerHeight(final int x, final int y) {
		return this.layerHeights[index(x, y)];
	}

	@Override
	public int getCliffTexture(final int x, final int y) {
		return this.cliffTextures[index(x, y)];
	}

	@Override
	public void setCliffTexture(final int x, final int y, final int cliffTexture) {
		this.cliffTextures[index(x, y)] = (byte) cliffTexture;
	}

	@Override
	public boolean isRamp(final int x, final int y) {
		return has(x, y, RAMP);
	}

	@Override
	public void clearRamp(final int x, final int y) {
		set(x, y, RAMP, false);
	}

	@Override
	public boolean isCliff(final int x, final int y) {
		return has(x, y, CLIFF);
	}

	@Override
	public void setCliff(final int x, final int y, final boolean cliff) {
		set(x, y, CLIFF, cliff);
	}

	@Override
	public boolean isRomp(final int x, final int y) {
		return has(x, y, ROMP);
	}

	@Override
	public void setRomp(final int x, final int y, final boolean romp) {
		set(x, y, ROMP, romp);
	}

	@Override
	public boolean isHideCliff(final int x, final int y) {
		return has(x, y, HIDE_CLIFF);
	}

	@Override
	public void setHideCliff(final int x, final int y, final boolean hideCliff) {
		set(x, y, HIDE_CLIFF, hideCliff);
	}

	public boolean isOpenCliff(final int x, final int y) {
		return has(x, y, OPEN_CLIFF);
	}

	@Override
	public void setOpenCliff(final int x, final int y, final boolean openCliff) {
		set(x, y, OPEN_CLIFF, openCliff);
	}
}
