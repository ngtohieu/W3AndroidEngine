package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFormerly;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

/**
 * The map's terrain as the game rules see it, read from the map file and the terrain data tables: cliff levels,
 * ramps, water, ground heights and the corner grid. The drawn terrain keeps its own copy, laid out by the same
 * {@link CCliffLayout}, so the game runs the same with or without it.
 */
public final class CTerrainData {
	/** Cliff level reported outside the map, above any real one. */
	public static final int OUTSIDE_LAYER_HEIGHT = 999;

	/** The cliff level whose ground is at height 0. */
	private static final int GROUND_LEVEL = 2;

	private final char tileset;
	private final int columns;
	private final int rows;
	private final float centerOffsetX;
	private final float centerOffsetY;
	/** Indexed [column][row], as the drawn terrain's. */
	private final CTerrainCorner[][] corners;
	private final CCliffLayout.CliffTypes cliffTypes;
	/** The cells the cliff layout walks, found again when it is needed after the map was loaded. */
	@SavedTransient
	private transient CCliffLayout.Cells cliffLayoutCells;
	private final float waterHeightOffset;
	private final float[] waterHeights;
	/** Ground height of each corner with its cliff level, ramp and deformation, in terrain units (128 world units). */
	private final float[] groundCornerHeights;
	/** Script terrain deformations per corner, in terrain units. */
	private float[] deformation;
	/** Brings the deformation up to now before a height is read; null while no script deforms the ground. */
	@SavedTransient
	private transient Runnable deformationDue;
	/** The heights on walkable destructables; null where the game runs without their models. */
	@SavedTransient
	private transient WalkableHeights walkableHeights;
	private int visionVersion;
	/** The tile type of each ground texture the corners index, as raw codes. */
	private final List<Integer> groundTileIds = new ArrayList<>();
	/** Tile types the terrain data tables know, or null to take any. */
	private Set<String> knownTileTypes;
	/** The tile type blight turns the ground into, 0 for none. */
	private int blightGroundTile;

	/** A terrain with no ramp models and water at the map's own height, for tests. */
	public CTerrainData(final War3MapW3e w3eFile, final char tileset) {
		this(w3eFile, tileset, CCliffLayout.CliffTypes.NONE, 0);
	}

	/** The tileset is the map info's, which the data files are chosen by. */
	public CTerrainData(final War3MapW3e w3eFile, final char tileset, final CCliffLayout.CliffTypes cliffTypes,
			final float waterHeightOffset) {
		this.tileset = Character.toLowerCase(tileset);
		this.cliffTypes = cliffTypes;
		this.waterHeightOffset = waterHeightOffset;
		final int[] mapSize = w3eFile.getMapSize();
		this.columns = mapSize[0];
		this.rows = mapSize[1];
		final float[] centerOffset = w3eFile.getCenterOffset();
		this.centerOffsetX = centerOffset[0];
		this.centerOffsetY = centerOffset[1];
		final Corner[][] mapCorners = w3eFile.getCorners();
		this.corners = new CTerrainCorner[this.columns][this.rows];
		this.waterHeights = new float[this.columns * this.rows];
		for (int row = 0; row < this.rows; row++) {
			for (int column = 0; column < this.columns; column++) {
				this.corners[column][row] = new CTerrainCorner(mapCorners[row][column]);
				this.waterHeights[(row * this.columns) + column] = mapCorners[row][column].getWaterHeight();
			}
		}
		for (final War3ID groundTile : w3eFile.getGroundTiles()) {
			this.groundTileIds.add(groundTile.getValue());
		}
		CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(this.corners), this.columns, this.rows);
		layOutCliffs();
		this.groundCornerHeights = new float[this.columns * this.rows];
		for (int row = 0; row < this.rows; row++) {
			for (int column = 0; column < this.columns; column++) {
				this.groundCornerHeights[(row * this.columns) + column] = this.corners[column][row]
						.computeFinalGroundHeight();
			}
		}
		// As the drawn terrain: the last row and column keep their plain heights, ramps only lift the others.
		updateGroundHeights(0, 0, this.columns - 1, this.rows - 1);
	}

	/**
	 * Takes the cliff types (CliffTypes.slk) and the water level (Water.slk) the map's terrain uses. Cliff types the
	 * data lacks take the map's first known one, so the later ones keep their place.
	 */
	public static CTerrainData load(final War3MapW3e w3eFile, final char tileset, final TerrainTables tables) {
		final DataTable cliffTable = tables.cliffTypes;
		Element fallbackCliffInfo = null;
		for (final War3ID cliffTile : w3eFile.getCliffTiles()) {
			if (fallbackCliffInfo == null) {
				fallbackCliffInfo = cliffTable.get(cliffTile.asStringValue());
			}
		}
		final List<String> rampModelDirs = new ArrayList<>();
		for (final War3ID cliffTile : w3eFile.getCliffTiles()) {
			Element cliffInfo = cliffTable.get(cliffTile.asStringValue());
			if (cliffInfo == null) {
				cliffInfo = fallbackCliffInfo;
				if (cliffInfo == null) {
					continue;
				}
			}
			rampModelDirs.add(cliffInfo.getField("rampModelDir"));
		}
		final Set<String> tileTypes = new HashSet<>();
		for (final String id : tables.tiles.keySet()) {
			tileTypes.add(id.toLowerCase(Locale.ROOT));
		}
		final Element waterInfo = tables.water.get(w3eFile.getTileset() + "Sha");
		final float waterHeightOffset = waterInfo != null ? waterInfo.getFieldFloatValue("height") : 0;
		final CTerrainData terrainData = new CTerrainData(w3eFile, tileset, new SlkCliffTypes(rampModelDirs, tables.getDataSource()),
				waterHeightOffset);
		terrainData.knownTileTypes = tileTypes;
		terrainData.setBlightGroundTile(findBlightGroundTile(tables.tiles, w3eFile.getTileset()));
		return terrainData;
	}

	/**
	 * The ground type blight turns a corner into: the tileset's tile with the lowest blight priority in the terrain
	 * table (Rough Dirt in Lordaeron Summer), or 0 when the table has none for the tileset.
	 */
	public static int findBlightGroundTile(final DataTable terrainTable, final char tileset) {
		int best = 0;
		int bestPriority = Integer.MAX_VALUE;
		for (final String id : terrainTable.keySet()) {
			// Cliff tiles (cAc2, ...) share the table under a lower case c.
			if ((id.length() != 4) || (id.charAt(0) != Character.toUpperCase(tileset))) {
				continue;
			}
			final Element tile = terrainTable.get(id);
			final String priority = tile.getField("blightPri");
			if ((priority == null) || priority.isEmpty()) {
				continue;
			}
			final int value = tile.getFieldValue("blightPri");
			final int tileType = War3ID.fromString(id).getValue();
			if ((value < bestPriority) || ((value == bestPriority) && (tileType < best))) {
				best = tileType;
				bestPriority = value;
			}
		}
		return best;
	}

	/** The ground type blight turns a corner into, 0 when the terrain data names none. */
	public int getBlightGroundTile() {
		return this.blightGroundTile;
	}

	public void setBlightGroundTile(final int tileType) {
		this.blightGroundTile = tileType;
	}

	/**
	 * Blight came to the corner (column, row): it takes the blight ground type and keeps its variation. True when the
	 * type changed.
	 */
	public boolean setBlightGround(final int column, final int row) {
		if ((this.blightGroundTile == 0) || (column < 0) || (column >= this.columns) || (row < 0)
				|| (row >= this.rows)) {
			return false;
		}
		final CTerrainCorner corner = this.corners[column][row];
		final int index = corner.getGroundTexture();
		if (((index < this.groundTileIds.size()) && (this.groundTileIds.get(index) == this.blightGroundTile))
				|| !canTakeTerrainType(this.blightGroundTile)) {
			return false;
		}
		setTerrainType(column, row, this.blightGroundTile, corner.getGroundVariation());
		return true;
	}

	/** A class of its own, as saves keep it: the number of an anonymous one changes with the next edit above it. */
	private static final class SlkCliffTypes implements CCliffLayout.CliffTypes {
		@SavedFormerly("val$rampModelDirs")
		private final List<String> rampModelDirs;
		@SavedFormerly("val$dataSource")
		private final DataSource dataSource;

		private SlkCliffTypes(final List<String> rampModelDirs, final DataSource dataSource) {
			this.rampModelDirs = rampModelDirs;
			this.dataSource = dataSource;
		}

		@Override
		public String getRampModelDir(final int cliffType) {
			return this.rampModelDirs.get(cliffType);
		}

		@Override
		public boolean has(final String path) {
			return this.dataSource.has(path);
		}
	}

	/** Changes whenever the ramps that cut or keep sight between cliff levels change. */
	public int getVisionVersion() {
		return this.visionVersion;
	}

	private void layOutCliffs() {
		this.visionVersion++;
		final CCliffLayout.Corners corners = new CCliffLayout.CornerObjects(this.corners);
		if (this.cliffLayoutCells == null) {
			this.cliffLayoutCells = CCliffLayout.findCells(corners, this.columns, this.rows);
		}
		try {
			CCliffLayout.update(corners, this.columns, this.rows, this.cliffLayoutCells, this.cliffTypes,
					CCliffLayout.Listener.NONE);
		}
		catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void updateGroundHeights(final int x, final int y, final int width, final int height) {
		final CCliffLayout.Corners cornerObjects = new CCliffLayout.CornerObjects(this.corners);
		for (int j = y; j < (y + height); j++) {
			for (int i = x; i < (x + width); i++) {
				final float deformed = this.deformation == null ? 0 : this.deformation[(j * this.columns) + i];
				final float rampHeight = CCliffLayout.rampHeight(cornerObjects, this.columns, this.rows, i, j);
				this.groundCornerHeights[(j * this.columns) + i] = this.corners[i][j].computeFinalGroundHeight()
						+ rampHeight + deformed;
			}
		}
	}

	public char getTileset() {
		return this.tileset;
	}

	public int[] getCornerCount() {
		return new int[] { this.columns, this.rows };
	}

	public float getTerrainSpaceX(final float x) {
		return (x - this.centerOffsetX) / 128.0f;
	}

	public float getTerrainSpaceY(final float y) {
		return (y - this.centerOffsetY) / 128.0f;
	}

	private int cellX(final float x) {
		return (int) ((x - this.centerOffsetX) / 128.0f);
	}

	private int cellY(final float y) {
		return (int) ((y - this.centerOffsetY) / 128.0f);
	}

	/** The corner of the cell the point is in, or null outside the map's cells. */
	public CTerrainCorner getCorner(final float x, final float y) {
		final int column = cellX(x);
		final int row = cellY(y);
		if ((column >= 0) && (column < (this.columns - 1)) && (row >= 0) && (row < (this.rows - 1))) {
			return this.corners[column][row];
		}
		return null;
	}

	/** Puts back the blight of every corner from bits in corner order, as the drawn terrain captures it. */
	public void restoreBlight(final byte[] ground) {
		final int count = this.columns * this.rows;
		if ((ground == null) || ((ground.length * 8) < count)) {
			return;
		}
		for (int row = 0; row < this.rows; row++) {
			for (int column = 0; column < this.columns; column++) {
				final int index = (row * this.columns) + column;
				this.corners[column][row].setBlight((ground[index >> 3] & (1 << (index & 7))) != 0);
			}
		}
	}

	/** The terrain corner nearest to the point, halves rounding up, as a ground type change picks its center. */
	private CTerrainCorner nearestCorner(final float x, final float y) {
		final int column = nearestColumn(x);
		final int row = nearestRow(y);
		if ((column < 0) || (column >= this.columns) || (row < 0) || (row >= this.rows)) {
			return null;
		}
		return this.corners[column][row];
	}

	public int nearestColumn(final float x) {
		return (int) Math.floor(getTerrainSpaceX(x) + 0.5f);
	}

	public int nearestRow(final float y) {
		return (int) Math.floor(getTerrainSpaceY(y) + 0.5f);
	}

	/** Whether units cannot climb the cell: it spans cliff levels and no ramp is on it. */
	boolean isCliffWall(final int column, final int row) {
		final CTerrainCorner corner = this.corners[column][row];
		return corner.cliff && !corner.romp
				&& !CCliffLayout.isCornerRampEntrance(new CCliffLayout.CornerObjects(this.corners), this.columns, this.rows, column, row);
	}

	/** The corner at the bottom left of the cell holding the point, or null outside the map. */
	private CTerrainCorner cornerAt(final float x, final float y) {
		final int cellX = cellX(x);
		final int cellY = cellY(y);
		if ((cellX >= 0) && (cellX < (this.columns - 1)) && (cellY >= 0) && (cellY < (this.rows - 1))) {
			return this.corners[cellX][cellY];
		}
		return null;
	}

	/** Ground tile types a ground type change can load: those the map already uses, and the data tables' while there is room. */
	public static final int MAX_GROUND_TEXTURES = 15;

	/** The ground type (a tile raw code) of the corner nearest to the point; 0 outside the map. */
	public int getTerrainType(final float x, final float y) {
		final CTerrainCorner corner = nearestCorner(x, y);
		if (corner == null) {
			return 0;
		}
		final int index = corner.getGroundTexture();
		return index < this.groundTileIds.size() ? this.groundTileIds.get(index) : 0;
	}

	public int getTerrainVariation(final float x, final float y) {
		final CTerrainCorner corner = nearestCorner(x, y);
		return corner == null ? 0 : corner.getGroundVariation();
	}

	/** Whether the type is one a corner can take now: a tile of the map or one that can still be added. */
	public boolean canTakeTerrainType(final int tileType) {
		if (this.groundTileIds.contains(tileType)) {
			return true;
		}
		return (this.groundTileIds.size() < MAX_GROUND_TEXTURES)
				&& ((this.knownTileTypes == null) || this.knownTileTypes.contains(new War3ID(tileType).asStringValue().toLowerCase(Locale.ROOT)));
	}

	/** Sets the ground type and variation of a corner (column, row); the type must pass {@link #canTakeTerrainType}. */
	public void setTerrainType(final int column, final int row, final int tileType, final int variation) {
		int index = this.groundTileIds.indexOf(tileType);
		if (index < 0) {
			this.groundTileIds.add(tileType);
			index = this.groundTileIds.size() - 1;
		}
		this.corners[column][row].setGroundTexture(index);
		this.corners[column][row].setGroundVariation(variation);
	}

	public int getLayerHeight(final float x, final float y) {
		final CTerrainCorner corner = cornerAt(x, y);
		return corner == null ? OUTSIDE_LAYER_HEIGHT : corner.getLayerHeight();
	}

	/** The highest cliff level at the corners of a cell. */
	public int getHighestLevel(final int column, final int row) {
		int level = 0;
		for (int y = row; y <= Math.min(row + 1, this.rows - 1); y++) {
			for (int x = column; x <= Math.min(column + 1, this.columns - 1); x++) {
				level = Math.max(level, this.corners[x][y].getLayerHeight());
			}
		}
		return level;
	}

	/**
	 * The cliff level a unit looks from: that of the corner nearest to its pathing cell, and for one that floats the
	 * water surface where that is higher, to the nearest level.
	 */
	public int getViewerLevel(final float x, final float y, final boolean floating) {
		final int column = (((int) Math.floor(getTerrainSpaceX(x) * 4)) + 2) >> 2;
		final int row = (((int) Math.floor(getTerrainSpaceY(y) * 4)) + 2) >> 2;
		final int level = this.corners[Math.max(0, Math.min(column, this.columns - 1))][Math.max(0,
				Math.min(row, this.rows - 1))].getLayerHeight();
		if (floating && isWater(x, y)) {
			final float spaceX = getTerrainSpaceX(x);
			final float spaceY = getTerrainSpaceY(y);
			final float surface = getWaterHeight(spaceX, spaceY, (int) spaceX, (int) spaceY);
			return Math.max(level, (int) Math.floor((surface / 128f) + 0.5f) + GROUND_LEVEL);
		}
		return level;
	}

	/**
	 * The cliff level of the terrain corner nearest to the point, which placing a unit goes by: on a ramp it changes
	 * half way between the corners. A bridge or lift over it raises it by the whole levels, to the nearest one, that it
	 * lies above the ground there.
	 */
	public int getNearestLayerHeight(final float x, final float y) {
		final CTerrainCorner corner = nearestCorner(x, y);
		if (corner == null) {
			return OUTSIDE_LAYER_HEIGHT;
		}
		final int level = corner.getLayerHeight();
		final float walkable = this.walkableHeights == null ? Float.NEGATIVE_INFINITY
				: this.walkableHeights.getHeight(x, y);
		if (walkable == Float.NEGATIVE_INFINITY) {
			return level;
		}
		return level + Math.max(0,
				(int) Math.floor(((walkable / 128f) - corner.computeFinalGroundHeight()) + 0.5f));
	}

	/** The top of the walkable destructables at a point, negative infinity where there is none. */
	public interface WalkableHeights {
		float getHeight(float x, float y);
	}

	public void setWalkableHeights(final WalkableHeights walkableHeights) {
		this.walkableHeights = walkableHeights;
	}

	public boolean isWater(final float x, final float y) {
		final CTerrainCorner corner = cornerAt(x, y);
		return (corner != null) && (corner.getWater() != 0);
	}

	/** Whether the point is on a ramp (a walkable slope between cliff levels), where sight is not cut by them. */
	public boolean isRamp(final float x, final float y) {
		final CTerrainCorner corner = cornerAt(x, y);
		return (corner != null) && corner.romp;
	}

	/**
	 * Takes a cell out of the cliff layout, as terrain doodads (bridges, their own ramps) do where their pathing
	 * texture lies; {@link #flushHiddenCells()} after each of them and {@link #endCliffLayout()} after the last lay the
	 * cliffs out again.
	 */
	public void hideCell(final int column, final int row) {
		this.corners[column][row].hideCliff = true;
		if (this.cliffLayoutCells != null) {
			this.cliffLayoutCells.hidden(column, row, this.corners[column][row].isRamp());
		}
	}

	public void flushHiddenCells() {
		layOutCliffs();
	}

	/** Lays out the cliffs whose hidden cells waited for the last one; what only laying them out again needs can go. */
	public void endCliffLayout() {
		if (this.cliffLayoutCells != null) {
			try {
				CCliffLayout.updateWaiting(new CCliffLayout.CornerObjects(this.corners), this.columns, this.rows,
						this.cliffLayoutCells, this.cliffTypes, CCliffLayout.Listener.NONE);
			}
			catch (final IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		this.cliffLayoutCells = null;
	}

	/**
	 * The height scripts read (GetLocationZ): the original game interpolates a tile bilinearly from its four corners,
	 * and over water it reads the water surface.
	 */
	public float getLocationZ(final float x, final float y) {
		return locationZ(x, y, true);
	}

	/** The ground height of the drawn mesh, which splits each tile into two triangles (not the bilinear script height). */
	public float getMeshGroundZ(final float x, final float y) {
		deform();
		final float userCellSpaceX = (x - this.centerOffsetX) / 128.0f;
		final float userCellSpaceY = (y - this.centerOffsetY) / 128.0f;
		final int cellX = (int) userCellSpaceX;
		final int cellY = (int) userCellSpaceY;
		if ((cellX < 0) || (cellX >= (this.columns - 1)) || (cellY < 0) || (cellY >= (this.rows - 1))) {
			return 0;
		}
		final float bottomLeft = this.groundCornerHeights[(cellY * this.columns) + cellX];
		final float bottomRight = this.groundCornerHeights[(cellY * this.columns) + cellX + 1];
		final float topLeft = this.groundCornerHeights[((cellY + 1) * this.columns) + cellX];
		final float topRight = this.groundCornerHeights[((cellY + 1) * this.columns) + cellX + 1];
		final float sqX = userCellSpaceX - cellX;
		final float sqY = userCellSpaceY - cellY;
		final float height;
		if ((sqX + sqY) < 1) {
			height = bottomLeft + ((bottomRight - bottomLeft) * sqX) + ((topLeft - bottomLeft) * sqY);
		}
		else {
			height = topRight + ((bottomRight - topRight) * (1 - sqY)) + ((topLeft - topRight) * (1 - sqX));
		}
		return height * 128.0f;
	}

	/** The height of the ground alone, without any water above it. */
	public float getGroundZ(final float x, final float y) {
		return locationZ(x, y, false);
	}

	private float locationZ(final float x, final float y, final boolean overWater) {
		deform();
		final float userCellSpaceX = (x - this.centerOffsetX) / 128.0f;
		final float userCellSpaceY = (y - this.centerOffsetY) / 128.0f;
		final int cellX = (int) userCellSpaceX;
		final int cellY = (int) userCellSpaceY;
		if ((cellX < 0) || (cellX >= (this.columns - 1)) || (cellY < 0) || (cellY >= (this.rows - 1))) {
			return 0;
		}
		final float bottomLeft = this.groundCornerHeights[(cellY * this.columns) + cellX];
		final float bottomRight = this.groundCornerHeights[(cellY * this.columns) + cellX + 1];
		final float topLeft = this.groundCornerHeights[((cellY + 1) * this.columns) + cellX];
		final float topRight = this.groundCornerHeights[((cellY + 1) * this.columns) + cellX + 1];
		final float sqX = userCellSpaceX - cellX;
		final float sqY = userCellSpaceY - cellY;
		final float bottom = bottomLeft + ((bottomRight - bottomLeft) * sqX);
		final float top = topLeft + ((topRight - topLeft) * sqX);
		final float ground = (bottom + ((top - bottom) * sqY)) * 128.0f;
		if (overWater && (this.corners[cellX][cellY].getWater() != 0)) {
			return Math.max(ground, getWaterHeight(userCellSpaceX, userCellSpaceY, cellX, cellY));
		}
		return ground;
	}

	private float getWaterHeight(final float userCellSpaceX, final float userCellSpaceY, final int cellX,
			final int cellY) {
		final float bottomLeft = this.waterHeights[(cellY * this.columns) + cellX];
		final float bottomRight = this.waterHeights[(cellY * this.columns) + cellX + 1];
		final float topLeft = this.waterHeights[((cellY + 1) * this.columns) + cellX];
		final float topRight = this.waterHeights[((cellY + 1) * this.columns) + cellX + 1];
		final float sqX = userCellSpaceX - cellX;
		final float sqY = userCellSpaceY - cellY;
		final float height;
		if ((sqX + sqY) < 1) {
			height = bottomLeft + ((bottomRight - bottomLeft) * sqX) + ((topLeft - bottomLeft) * sqY);
		}
		else {
			height = topRight + ((bottomRight - topRight) * (1 - sqY)) + ((topLeft - topRight) * (1 - sqX));
		}
		return (height + this.waterHeightOffset) * 128.0f;
	}

	private void deform() {
		if (this.deformationDue != null) {
			this.deformationDue.run();
		}
	}

	/**
	 * Has the deformation worked out when a height is read. Every read goes through it, so that a read only one computer
	 * makes shows the others nothing: what they read next is brought up to the same moment.
	 */
	void setDeformationDue(final Runnable deformationDue) {
		this.deformationDue = deformationDue;
	}

	/** Sets the script deformation offsets (world units) of the corners in a rectangle. */
	public void setDeformation(final int column, final int row, final int width, final int height,
			final float[] offsets) {
		if (this.deformation == null) {
			this.deformation = new float[this.columns * this.rows];
		}
		// Two deformations far apart give a rectangle that is mostly ground neither of them moves.
		for (int j = 0; j < height; j++) {
			for (int i = 0; i < width; i++) {
				final int index = ((row + j) * this.columns) + column + i;
				final float offset = offsets[(j * width) + i] / 128f;
				if (this.deformation[index] != offset) {
					this.deformation[index] = offset;
					updateGroundHeights(column + i, row + j, 1, 1);
				}
			}
		}
	}

	/** Raises the corner at the bottom left of the cell holding the point by the given world units, for good. */
	public void adjustGround(final float x, final float y, final float amount) {
		final int column = cellX(x);
		final int row = cellY(y);
		final CTerrainCorner corner = this.corners[column][row];
		corner.setGroundHeight(corner.getGroundHeight() + (amount / 512));
		updateGroundHeights(column, row, 1, 1);
	}

	/** Raises the corners of a rectangle {x0, y0, x1, y1} for good, each by its world units in the buffer. */
	public void adjustGround(final int[] rect, final float[] modBuffer) {
		final int x = rect[0];
		final int y = rect[1];
		final int width = (rect[2] - rect[0]) + 1;
		final int height = (rect[3] - rect[1]) + 1;
		for (int j = y; j < (y + height); j++) {
			for (int i = x; i < (x + width); i++) {
				final CTerrainCorner corner = this.corners[i][j];
				corner.setGroundHeight(corner.getGroundHeight() + (modBuffer[(i - x) + ((j - y) * width)] / 512));
			}
		}
		updateGroundHeights(x, y, width, height);
	}

	/**
	 * Corner rectangle {x0, y0, x1, y1} that terrain height changes over the area touch. The x bounds are limited by
	 * the row count and the y bounds by the column count, as the drawn terrain does; on square maps it is the same.
	 */
	public int[] getTerrainModBufferSize(final float x, final float y, final float width, final float height) {
		return new int[] { Math.min(this.rows - 1, Math.max(0, cellX(x))),
				Math.min(this.columns - 1, Math.max(0, cellY(y))),
				Math.min(this.rows - 1, Math.max(0, cellX(x + width) + 1)),
				Math.min(this.columns - 1, Math.max(0, cellY(y + height) + 1)) };
	}

	public int[] getTerrainModBufferSize(final float centerX, final float centerY, final float radius) {
		return getTerrainModBufferSize(centerX - radius, centerY - radius, radius * 2, radius * 2);
	}
}
