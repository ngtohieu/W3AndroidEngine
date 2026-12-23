package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ground type changes: a script's (SetTerrainType), which sets the ground type and variation of the terrain corners in
 * a brush around a point, and blight's, which turns each corner it comes to into the blight ground type. Pathing and
 * heights stay as the map has them. The corners changed are kept, so a loaded game can put them back on the map's own
 * ground.
 */
public final class CTerrainTypeChanges {
	public static final int SHAPE_ROUND = 0;
	public static final int SHAPE_SQUARE = 1;
	/** A random variation is one of this many: an extended ground texture holds 16 tiles and a plain one. */
	private static final int RANDOM_VARIATIONS = 17;

	private final List<Corner> changed = new ArrayList<>();
	private int randomSeed = 0x1B873593;

	public void set(final CSimulation simulation, final float x, final float y, final int tileType,
			final int variation, final int area, final int shape) {
		final CTerrainData terrain = simulation.getTerrainData();
		if ((terrain == null) || (area < 1) || !terrain.canTakeTerrainType(tileType)) {
			return;
		}
		final int[] size = terrain.getCornerCount();
		final int centerColumn = terrain.nearestColumn(x);
		final int centerRow = terrain.nearestRow(y);
		final int radius = area - 1;
		final List<Corner> brush = new ArrayList<>();
		// Only the terrain's own corners are looked at: a script may ask for any size.
		final int firstRow = (int) Math.max(0, (long) centerRow - radius);
		final int lastRow = (int) Math.min(size[1] - 1, (long) centerRow + radius);
		final int firstColumn = (int) Math.max(0, (long) centerColumn - radius);
		final int lastColumn = (int) Math.min(size[0] - 1, (long) centerColumn + radius);
		for (int row = firstRow; row <= lastRow; row++) {
			for (int column = firstColumn; column <= lastColumn; column++) {
				final long dx = (long) column - centerColumn;
				final long dy = (long) row - centerRow;
				if ((shape == SHAPE_ROUND) && (((dx * dx) + (dy * dy)) > ((long) radius * radius))) {
					continue;
				}
				brush.add(new Corner(column, row, tileType, variation >= 0 ? variation : randomVariation()));
			}
		}
		apply(simulation, brush);
		this.changed.addAll(brush);
		dropReplaced(size[0], size[1]);
	}

	/**
	 * Blight came to the terrain corner at the point: the game's ground there takes the blight ground type. The drawn
	 * terrain changes it itself once the viewer sees the place; the change is kept so a loaded game has it too. True
	 * when the corner's type changed.
	 */
	public boolean blight(final CSimulation simulation, final float cornerX, final float cornerY) {
		final CTerrainData terrain = simulation.getTerrainData();
		if (terrain == null) {
			return false;
		}
		final int column = terrain.nearestColumn(cornerX);
		final int row = terrain.nearestRow(cornerY);
		if (!terrain.setBlightGround(column, row)) {
			return false;
		}
		this.changed.add(new Corner(column, row, terrain.getBlightGroundTile(),
				terrain.getTerrainVariation(cornerX, cornerY)));
		final int[] size = terrain.getCornerCount();
		dropReplaced(size[0], size[1]);
		return true;
	}

	/**
	 * A map that keeps changing its ground would fill the memory and its saves: once there are two changes for each
	 * corner of the terrain, those a later one replaced go. The first of each type stays, as the ground can take only so
	 * many types and a loaded game must have room for the same ones.
	 */
	private void dropReplaced(final int columns, final int rows) {
		if (this.changed.size() <= (2 * columns * rows)) {
			return;
		}
		final Set<Integer> types = new HashSet<>();
		final BitSet kept = new BitSet(this.changed.size());
		for (int i = 0; i < this.changed.size(); i++) {
			if (types.add(this.changed.get(i).tileType)) {
				kept.set(i);
			}
		}
		final BitSet corners = new BitSet(columns * rows);
		for (int i = this.changed.size() - 1; i >= 0; i--) {
			final Corner corner = this.changed.get(i);
			final int cell = (corner.row * columns) + corner.column;
			if (!corners.get(cell)) {
				corners.set(cell);
				kept.set(i);
			}
		}
		final List<Corner> last = new ArrayList<>(kept.cardinality());
		for (int i = kept.nextSetBit(0); i >= 0; i = kept.nextSetBit(i + 1)) {
			last.add(this.changed.get(i));
		}
		this.changed.clear();
		this.changed.addAll(last);
	}

	private int randomVariation() {
		this.randomSeed = (this.randomSeed * 1103515245) + 12345;
		return (this.randomSeed >>> 16) % RANDOM_VARIATIONS;
	}

	/** A loaded game starts from the map's own ground: the changes are put on it again, in order. */
	public void restore(final CSimulation simulation) {
		if (!this.changed.isEmpty() && (simulation.getTerrainData() != null)) {
			apply(simulation, this.changed);
		}
	}

	private static void apply(final CSimulation simulation, final List<Corner> corners) {
		final CTerrainData terrain = simulation.getTerrainData();
		final int[] cells = new int[corners.size() * 4];
		int index = 0;
		for (final Corner corner : corners) {
			terrain.setTerrainType(corner.column, corner.row, corner.tileType, corner.variation);
			cells[index++] = corner.column;
			cells[index++] = corner.row;
			cells[index++] = corner.tileType;
			cells[index++] = corner.variation;
		}
		simulation.getSimulationRenderController().setTerrainTypes(cells);
	}

	private static final class Corner {
		private final int column;
		private final int row;
		private final int tileType;
		private final int variation;

		private Corner(final int column, final int row, final int tileType, final int variation) {
			this.column = column;
			this.row = row;
			this.tileType = tileType;
			this.variation = variation;
		}
	}
}
