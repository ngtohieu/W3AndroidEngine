package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.Arrays;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.blight.CAbilityBlight;

/**
 * Blight on the terrain: the ground it covers, its sources and the corners it reaches. The game owns it: the tiles'
 * blight in the pathing grid, the corners and the trees change here, and only the corners that changed go on to the
 * drawn terrain.
 */
public final class CBlight {
	private static final float TILE = 128f;
	/** From any point of the largest map this reaches over all of it. */
	private static final int LARGEST_TILE_RADIUS = 1024;

	private CBlight() {
	}

	/**
	 * Blight is laid on whole 128 tiles around the terrain corner nearest to the point (halves rounded away from zero),
	 * in a shape that depends only on the radius in tiles, {@link #getBlightCornerRadius}: up to one tile the four
	 * tiles round the corner, at two tiles a fixed 22-tile shape that reaches one tile further toward -x, and beyond
	 * that a tile circle one tile wider than the radius. A corner shows blight when all four tiles round it have it.
	 * Measured: a corner that blight comes to takes the tileset's blight ground type for good, so ground freed of blight
	 * again is that (Rough Dirt in Lordaeron Summer), not the ground it had before.
	 */
	public static void set(final CSimulation simulation, final float whichLocationX, final float whichLocationY,
			final float radius, final boolean square, final boolean blighted) {
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final int tileRadius = Math.max(-1, Math.min(LARGEST_TILE_RADIUS, getBlightCornerRadius(radius)));
		final int[] rows = square ? squareRows(tileRadius) : blighted ? shapeRows(tileRadius) : clearedRows(tileRadius);
		setRows(simulation, roundHalfAwayFromZero(insideMapX(pathingGrid, whichLocationX) / TILE) * TILE,
				roundHalfAwayFromZero(insideMapY(pathingGrid, whichLocationY) / TILE) * TILE, rows,
				-((rows.length + 2) / 4), tileRadius, blighted);
	}

	/**
	 * The four tiles round a corner, which is not always the nearest one: half a tile is added to the point and the
	 * rest cut off toward zero, so a point left of or below the map's middle can go to the corner one further toward it.
	 * The ground takes the blight ground type at that corner and at the eight round it, whether they had blight or not.
	 */
	public static void setPoint(final CSimulation simulation, final float x, final float y, final boolean blighted) {
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final int cornerX = (int) ((insideMapX(pathingGrid, x) + (TILE / 2)) / TILE);
		final int cornerY = (int) ((insideMapY(pathingGrid, y) + (TILE / 2)) / TILE);
		if (blighted) {
			setGround(simulation, cornerX - 1, cornerY - 1, cornerX + 1, cornerY + 1);
		}
		setRows(simulation, cornerX * TILE, cornerY * TILE, shapeRows(0), -1, 0, blighted);
	}

	/**
	 * The tiles between the sides of the rectangle, each side taken to the nearest corner line. The ground takes the
	 * blight ground type at every corner from side to side, both sides included, so a rectangle whose sides fall
	 * together changes the ground on their line and blights no tile.
	 */
	public static void setRect(final CSimulation simulation, final Rectangle rect, final boolean blighted) {
		// A script may give any size: nothing is laid further than a tile outside the map.
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final float mapMinX = pathingGrid.getWorldXFromCorner(0) - TILE;
		final float mapMinY = pathingGrid.getWorldYFromCorner(0) - TILE;
		final float mapMaxX = pathingGrid.getWorldXFromCorner(pathingGrid.getWidth()) + TILE;
		final float mapMaxY = pathingGrid.getWorldYFromCorner(pathingGrid.getHeight()) + TILE;
		final int minX = cornerLine(rect.x, mapMinX, mapMaxX);
		final int minY = cornerLine(rect.y, mapMinY, mapMaxY);
		final int width = cornerLine(rect.x + rect.width, mapMinX, mapMaxX) - minX;
		final int height = cornerLine(rect.y + rect.height, mapMinY, mapMaxY) - minY;
		if (blighted) {
			setGround(simulation, minX, minY, minX + width, minY + height);
		}
		if ((width <= 0) || (height <= 0)) {
			return;
		}
		final int[] rows = new int[height * 2];
		for (int row = 0; row < height; row++) {
			rows[(row * 2) + 1] = width - 1;
		}
		setRows(simulation, minX * TILE, minY * TILE, rows, 0, width + height, blighted);
	}

	/** Gives the corners from the first to the last column and row, in tiles from 0, 0, the blight ground type. */
	private static void setGround(final CSimulation simulation, final int minX, final int minY, final int maxX,
			final int maxY) {
		final CTerrainData terrainData = simulation.getTerrainData();
		final CTerrainTypeChanges terrainTypeChanges = simulation.getTerrainTypeChanges();
		final int[] cornerCount = terrainData.getCornerCount();
		final int columnOfZero = terrainData.nearestColumn(0);
		final int rowOfZero = terrainData.nearestRow(0);
		float[] changed = new float[32];
		int changedCount = 0;
		for (int y = Math.max(minY, -rowOfZero); y <= Math.min(maxY, cornerCount[1] - 1 - rowOfZero); y++) {
			for (int x = Math.max(minX, -columnOfZero); x <= Math.min(maxX, cornerCount[0] - 1 - columnOfZero); x++) {
				if (!terrainTypeChanges.blight(simulation, x * TILE, y * TILE)) {
					continue;
				}
				if (changed.length < ((changedCount + 1) * 2)) {
					changed = Arrays.copyOf(changed, changed.length * 2);
				}
				changed[changedCount * 2] = x * TILE;
				changed[(changedCount * 2) + 1] = y * TILE;
				changedCount++;
			}
		}
		if (changedCount > 0) {
			simulation.getSimulationRenderController().blightGroundChanged(Arrays.copyOf(changed, changedCount * 2));
		}
	}

	private static int cornerLine(final float side, final float min, final float max) {
		return (int) roundHalfAwayFromZero(Math.max(min, Math.min(max, side)) / TILE);
	}

	private static float insideMapX(final PathingGrid pathingGrid, final float x) {
		return Math.max(pathingGrid.getWorldXFromCorner(0),
				Math.min(pathingGrid.getWorldXFromCorner(pathingGrid.getWidth()), x));
	}

	private static float insideMapY(final PathingGrid pathingGrid, final float y) {
		return Math.max(pathingGrid.getWorldYFromCorner(0),
				Math.min(pathingGrid.getWorldYFromCorner(pathingGrid.getHeight()), y));
	}

	/**
	 * @param rows       the first and last tile of each row, counted from the corner, from the lowest row up
	 * @param lowestRow  the lowest row, counted from the corner
	 * @param tileReach  how far the rows reach from the corner, in tiles
	 */
	private static void setRows(final CSimulation simulation, final float centerX, final float centerY,
			final int[] rows, final int lowestRow, final int tileReach, final boolean blighted) {
		final CTerrainData terrainData = simulation.getTerrainData();
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final int rowCount = rows.length / 2;
		float[] sources = null;
		int[] changedTiles = new int[64];
		int changedCount = 0;
		int minI = Integer.MAX_VALUE;
		int maxI = Integer.MIN_VALUE;
		int minJ = Integer.MAX_VALUE;
		int maxJ = Integer.MIN_VALUE;
		// Only the tiles of the map are looked at, and one more at each side.
		final int[] mapSize = terrainData.getCornerCount();
		final int centerColumn = terrainData.nearestColumn(centerX);
		final int centerRow = terrainData.nearestRow(centerY);
		final int firstRow = Math.max(0, -centerRow - 1 - lowestRow);
		final int lastRow = Math.min(rowCount - 1, (mapSize[1] - centerRow) - lowestRow);
		for (int row = firstRow; row <= lastRow; row++) {
			final int j = lowestRow + row;
			final int lastTile = Math.min(rows[(row * 2) + 1], mapSize[0] - centerColumn);
			for (int i = Math.max(rows[row * 2], -centerColumn - 1); i <= lastTile; i++) {
				final float tileX = centerX + (i * TILE);
				final float tileY = centerY + (j * TILE);
				if (!blighted) {
					if (sources == null) {
						sources = findStandingBlightSources(simulation, centerX, centerY, tileReach);
					}
					if (isInStandingBlightSource(sources, tileX, tileY)) {
						continue;
					}
				}
				if (!setTile(pathingGrid, tileX, tileY, blighted)) {
					continue;
				}
				if (changedTiles.length < ((changedCount + 1) * 2)) {
					changedTiles = Arrays.copyOf(changedTiles, changedTiles.length * 2);
				}
				changedTiles[changedCount * 2] = i;
				changedTiles[(changedCount * 2) + 1] = j;
				changedCount++;
				minI = Math.min(minI, i);
				maxI = Math.max(maxI, i);
				minJ = Math.min(minJ, j);
				maxJ = Math.max(maxJ, j);
			}
		}
		if (changedCount == 0) {
			return;
		}
		float[] changedCorners = new float[32];
		int changedCornerCount = 0;
		float[] groundCorners = null;
		int groundCornerCount = 0;
		final CTerrainTypeChanges terrainTypeChanges = simulation.getTerrainTypeChanges();
		for (int k = 0; k < changedCount; k++) {
			final float tileX = centerX + (changedTiles[k * 2] * TILE);
			final float tileY = centerY + (changedTiles[(k * 2) + 1] * TILE);
			for (int a = 0; a <= 1; a++) {
				for (int b = 0; b <= 1; b++) {
					final float cornerX = tileX + (a * TILE);
					final float cornerY = tileY + (b * TILE);
					// Measured: every corner of a blighted tile takes the blight ground type, also the edge corners that
					// do not show blight, which gives blight its rim of that ground.
					if (blighted && terrainTypeChanges.blight(simulation, cornerX, cornerY)) {
						if (groundCorners == null) {
							groundCorners = new float[changedCount * 8];
						}
						groundCorners[groundCornerCount * 2] = cornerX;
						groundCorners[(groundCornerCount * 2) + 1] = cornerY;
						groundCornerCount++;
					}
					// The last corner line of the map has the ground of its tiles, but shows no blight.
					final Corner corner = terrainData.getCorner(cornerX, cornerY);
					if (corner == null) {
						continue;
					}
					if ((corner.getBlight() != 0) == blighted) {
						continue;
					}
					if (blighted && !isCornerSurrounded(pathingGrid, cornerX, cornerY)) {
						continue;
					}
					corner.setBlight(blighted);
					if (changedCorners.length < ((changedCornerCount + 1) * 2)) {
						changedCorners = Arrays.copyOf(changedCorners, changedCorners.length * 2);
					}
					changedCorners[changedCornerCount * 2] = cornerX;
					changedCorners[(changedCornerCount * 2) + 1] = cornerY;
					changedCornerCount++;
				}
			}
		}
		if (groundCornerCount > 0) {
			simulation.getSimulationRenderController()
					.blightGroundChanged(Arrays.copyOf(groundCorners, groundCornerCount * 2));
		}
		if (changedCornerCount > 0) {
			simulation.getSimulationRenderController()
					.blightChanged(Arrays.copyOf(changedCorners, changedCornerCount * 2), blighted);
		}
		final Rectangle changedRectangle = new Rectangle(centerX + (minI * TILE), centerY + (minJ * TILE),
				((maxI - minI) + 1) * TILE, ((maxJ - minJ) + 1) * TILE);
		simulation.getWorldCollision().enumDestructablesInRect(changedRectangle,
				new TreeBlighting(simulation, blighted));
	}

	public static int getBlightCornerRadius(final float radius) {
		return (int) ((radius / TILE) + 0.5f);
	}

	/**
	 * The tile columns of each row of the shape, from the lowest row (-(radius+1) tiles below the corner, or -1 for
	 * the smallest shape) upward, as pairs of first and last tile relative to the corner.
	 */
	static int[] shapeRows(final int tileRadius) {
		if (tileRadius <= 1) {
			return new int[] { -1, 0, -1, 0 };
		}
		if (tileRadius == 2) {
			return new int[] { -1, 0, -2, 1, -3, 1, -3, 1, -2, 1, -1, 0 };
		}
		final int[] halfWidths = circleHalfWidths(tileRadius);
		final int[] rows = new int[(tileRadius + 1) * 4];
		for (int k = 0; k <= tileRadius; k++) {
			final int halfWidth = halfWidths[k];
			final int below = tileRadius - k;
			final int above = tileRadius + 1 + k;
			rows[below * 2] = -halfWidth;
			rows[(below * 2) + 1] = halfWidth - 1;
			rows[above * 2] = -halfWidth;
			rows[(above * 2) + 1] = halfWidth - 1;
		}
		return rows;
	}

	/**
	 * Measured on 1.29: taking blight away leaves out the topmost row of the circle; the shapes of up to two tiles are
	 * taken away whole.
	 */
	static int[] clearedRows(final int tileRadius) {
		final int[] rows = shapeRows(tileRadius);
		return tileRadius > 2 ? Arrays.copyOf(rows, rows.length - 2) : rows;
	}

	private static int[] squareRows(final int tileRadius) {
		final int[] rows = new int[(tileRadius + 1) * 4];
		for (int row = 0; row < (rows.length / 2); row++) {
			rows[row * 2] = -(tileRadius + 1);
			rows[(row * 2) + 1] = tileRadius;
		}
		return rows;
	}

	/**
	 * Half widths, in tiles, of the rows of a tile circle at 0, 1, ... radius rows from its middle: the integer
	 * (midpoint) circle of the radius traced over one eighth and mirrored, each row one tile wider than its farthest
	 * traced point.
	 */
	private static int[] circleHalfWidths(final int radius) {
		final int[] reach = new int[radius + 1];
		int x = 0;
		int y = radius;
		int error = 3 - (2 * radius);
		while (y >= x) {
			reach[y] = Math.max(reach[y], x);
			reach[x] = Math.max(reach[x], y);
			if (error < 0) {
				error += (4 * x) + 6;
			}
			else {
				error += (4 * (x - y)) + 10;
				y--;
			}
			x++;
		}
		for (int k = 0; k <= radius; k++) {
			reach[k]++;
		}
		return reach;
	}

	/** Sets the blight of every 32 cell of the 128 tile with this lower left corner; true when any cell changed. */
	private static boolean setTile(final PathingGrid pathingGrid, final float tileX, final float tileY,
			final boolean blighted) {
		boolean changed = false;
		for (float x = tileX + 16f; x < (tileX + TILE); x += 32f) {
			for (float y = tileY + 16f; y < (tileY + TILE); y += 32f) {
				if (pathingGrid.contains(x, y) && (isBlighted(pathingGrid, x, y) != blighted)) {
					pathingGrid.setBlighted(x, y, blighted);
					changed = true;
				}
			}
		}
		return changed;
	}

	private static boolean isCornerSurrounded(final PathingGrid pathingGrid, final float cornerX,
			final float cornerY) {
		return isBlighted(pathingGrid, cornerX - 16f, cornerY - 16f)
				&& isBlighted(pathingGrid, cornerX + 16f, cornerY - 16f)
				&& isBlighted(pathingGrid, cornerX - 16f, cornerY + 16f)
				&& isBlighted(pathingGrid, cornerX + 16f, cornerY + 16f);
	}

	private static boolean isBlighted(final PathingGrid pathingGrid, final float x, final float y) {
		return pathingGrid.contains(x, y)
				&& PathingGrid.PathingFlags.isPathingFlag(pathingGrid.getPathing(x, y), PathingGrid.PathingFlags.BLIGHTED);
	}

	/**
	 * Measured: the blight of a standing blight source (Necropolis) cannot be removed, it stays as it was. Returns the
	 * corner x, y and tile radius of each source near the change.
	 */
	private static float[] findStandingBlightSources(final CSimulation simulation, final float centerX,
			final float centerY, final int tileReach) {
		float[] sources = new float[48];
		int sourceCount = 0;
		final float reach = (tileReach + 2) * TILE;
		for (final CUnit unit : simulation.viewUnitsIncludingNew()) {
			final CAbilityBlight blight = unit.getFirstAbilityOfType(CAbilityBlight.class);
			if ((blight == null) || !blight.isCreatesBlight() || blight.isDisabled() || unit.isDead()) {
				continue;
			}
			final int sourceRadius = getBlightCornerRadius(blight.getCurrentRadius());
			final float sourceX = roundHalfAwayFromZero(unit.getX() / TILE) * TILE;
			final float sourceY = roundHalfAwayFromZero(unit.getY() / TILE) * TILE;
			final float sourceReach = reach + ((sourceRadius + 1) * TILE);
			final float dx = sourceX - centerX;
			final float dy = sourceY - centerY;
			if (((dx * dx) + (dy * dy)) > (sourceReach * sourceReach)) {
				continue;
			}
			if (sources.length < ((sourceCount + 1) * 3)) {
				sources = Arrays.copyOf(sources, sources.length * 2);
			}
			sources[sourceCount * 3] = sourceX;
			sources[(sourceCount * 3) + 1] = sourceY;
			sources[(sourceCount * 3) + 2] = sourceRadius;
			sourceCount++;
		}
		return Arrays.copyOf(sources, sourceCount * 3);
	}

	private static boolean isInStandingBlightSource(final float[] sources, final float tileX, final float tileY) {
		for (int k = 0; k < (sources.length / 3); k++) {
			final int i = Math.round((tileX - sources[k * 3]) / TILE);
			final int j = Math.round((tileY - sources[(k * 3) + 1]) / TILE);
			final int[] rows = shapeRows((int) sources[(k * 3) + 2]);
			final int row = j + ((rows.length / 2) / 2);
			if ((row >= 0) && (row < (rows.length / 2)) && (i >= rows[row * 2]) && (i <= rows[(row * 2) + 1])) {
				return true;
			}
		}
		return false;
	}

	private static float roundHalfAwayFromZero(final float value) {
		return (int) (value + (value < 0 ? -0.5f : 0.5f));
	}

	/** Trees on blighted ground turn to their blighted look, and back once no blight is under them. */
	private static final class TreeBlighting implements CDestructableEnumFunction {
		private final CSimulation simulation;
		private final boolean blighted;

		private TreeBlighting(final CSimulation simulation, final boolean blighted) {
			this.simulation = simulation;
			this.blighted = blighted;
		}

		@Override
		public boolean call(final CDestructable destructable) {
			if (destructable.checkIsOnBlight(this.simulation) == this.blighted) {
				destructable.setBlighted(this.simulation, this.blighted);
			}
			return false;
		}
	}
}
