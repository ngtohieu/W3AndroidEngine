package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;

/**
 * The pathing of a map whose war3map.wpm is damaged, worked out from its terrain as the World Editor makes the file
 * from it: cliffs, water, the map's boundary and the ground types that take no units or buildings. The doodads whose
 * pathing the editor puts in that file are not in it.
 */
public final class TerrainPathing {
	private static final int CELLS_PER_TILE = 4;
	private static final float CELL_SIZE = 128f / CELLS_PER_TILE;
	/** Water deeper than this is not waded through; the terrain is drawn as deep water from the same depth on. */
	private static final float DEEP_WATER = 64f;
	private static final short BLOCKED = PathingFlags.UNWALKABLE | PathingFlags.UNFLYABLE | PathingFlags.UNBUILDABLE
			| PathingFlags.UNSWIMABLE;

	private TerrainPathing() {
	}

	public static War3MapWpm of(final War3MapW3e terrain, final char tileset, final DataSource data,
			final WorldEditStrings strings) throws IOException {
		final TerrainTables tables = TerrainTables.read(data, strings);
		return of(terrain, CTerrainData.load(terrain, tileset, tables), tables.tiles);
	}

	static War3MapWpm of(final War3MapW3e terrain, final CTerrainData layout, final DataTable groundTypes) {
		final List<Short> groundFlags = new ArrayList<>();
		for (final War3ID type : terrain.getGroundTiles()) {
			groundFlags.add(groundFlags(groundTypes.get(type.asStringValue())));
		}
		final Corner[][] corners = terrain.getCorners();
		final float[] centerOffset = terrain.getCenterOffset();
		final int columns = (terrain.getMapSize()[0] - 1) * CELLS_PER_TILE;
		final int rows = (terrain.getMapSize()[1] - 1) * CELLS_PER_TILE;
		final short[] pathing = new short[columns * rows];
		for (int y = 0; y < rows; y++) {
			final int row = y / CELLS_PER_TILE;
			for (int x = 0; x < columns; x++) {
				final int column = x / CELLS_PER_TILE;
				if (isBoundary(corners[row][column]) && isBoundary(corners[row][column + 1])
						&& isBoundary(corners[row + 1][column]) && isBoundary(corners[row + 1][column + 1])) {
					pathing[(y * columns) + x] = BLOCKED;
					continue;
				}
				// The ground type of a corner reaches half way to the next corners.
				final Corner nearest = corners[(y + (CELLS_PER_TILE / 2)) / CELLS_PER_TILE][(x + (CELLS_PER_TILE / 2))
						/ CELLS_PER_TILE];
				int flags = nearest.getGroundTexture() < groundFlags.size()
						? groundFlags.get(nearest.getGroundTexture())
						: 0;
				if (nearest.getBlight() != 0) {
					flags |= PathingFlags.BLIGHTED;
				}
				final float worldX = centerOffset[0] + ((x + 0.5f) * CELL_SIZE);
				final float worldY = centerOffset[1] + ((y + 0.5f) * CELL_SIZE);
				final float depth = layout.isWater(worldX, worldY)
						? layout.getLocationZ(worldX, worldY) - layout.getGroundZ(worldX, worldY)
						: 0;
				if (depth <= 0) {
					flags |= PathingFlags.UNSWIMABLE;
				}
				else {
					flags |= PathingFlags.UNBUILDABLE;
					if (depth > DEEP_WATER) {
						flags |= PathingFlags.UNWALKABLE;
					}
				}
				if (layout.isCliffWall(column, row)) {
					flags |= PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE | PathingFlags.UNSWIMABLE;
				}
				pathing[(y * columns) + x] = (short) flags;
			}
		}
		return new War3MapWpm(columns, rows, pathing);
	}

	private static boolean isBoundary(final Corner corner) {
		return (corner.getMapEdge() != 0) || (corner.getBoundary() != 0);
	}

	/** What a ground type stops; a column the table lacks stops nothing. */
	private static short groundFlags(final Element type) {
		int flags = 0;
		if (type != null) {
			flags |= isDenied(type, "walkable") ? PathingFlags.UNWALKABLE : 0;
			flags |= isDenied(type, "flyable") ? PathingFlags.UNFLYABLE : 0;
			flags |= isDenied(type, "buildable") ? PathingFlags.UNBUILDABLE : 0;
		}
		return (short) flags;
	}

	private static boolean isDenied(final Element type, final String field) {
		return type.hasField(field) && (type.getFieldValue(field) == 0);
	}
}
