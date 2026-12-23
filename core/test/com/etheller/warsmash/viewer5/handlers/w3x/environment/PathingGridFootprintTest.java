package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** The footprint test of {@link PathingGrid#isPathable(float, float, MovementType, float)} against the cell by cell one. */
class PathingGridFootprintTest {
	private static final int SIZE = 48;
	private static final short[] FLAGS = { PathingFlags.UNWALKABLE, PathingFlags.UNFLYABLE, PathingFlags.UNBUILDABLE,
			PathingFlags.BLOCKVISION, PathingFlags.BLIGHTED, PathingFlags.UNSWIMABLE };

	private static boolean reference(final PathingGrid grid, final short[] terrain, final byte[] overlay,
			final float x, final float y, final MovementType type, final float collisionSize) {
		if (collisionSize == 0f) {
			return grid.contains(x, y) && type.isPathable(grid.getPathing(x, y));
		}
		final int cells = PathingGrid.getFootprintCells(collisionSize);
		final int firstX = grid.getFootprintCellX(x, cells);
		final int firstY = grid.getFootprintCellY(y, cells);
		if ((firstX < 0) || (firstY < 0) || ((firstX + cells) > SIZE) || ((firstY + cells) > SIZE)) {
			return false;
		}
		for (int cellY = firstY; cellY < (firstY + cells); cellY++) {
			for (int cellX = firstX; cellX < (firstX + cells); cellX++) {
				final int index = (cellY * SIZE) + cellX;
				if (!type.isPathable((short) (terrain[index] | overlay[index]))) {
					return false;
				}
			}
		}
		return true;
	}

	@Test
	void aFootprintGrowsToFourCellsAndNoFurther() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		wpm.setPathing(new short[SIZE * SIZE]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		// collision size, then the first and the last cell under a unit at 40, which is in cell 1
		final int[][] cases = { { 0, 1, 1 }, { 15, 1, 1 }, { 16, 0, 1 }, { 31, 0, 1 }, { 32, 0, 2 }, { 47, 0, 2 },
				{ 48, -1, 2 }, { 63, -1, 2 }, { 64, -1, 2 }, { 72, -1, 2 }, { 200, -1, 2 } };
		for (final int[] row : cases) {
			final int cells = PathingGrid.getFootprintCells(row[0]);
			assertEquals((row[2] - row[1]) + 1, cells, "size " + row[0]);
			assertEquals(row[1], grid.getFootprintCellX(40, cells), "size " + row[0]);
			assertEquals(row[1], grid.getFootprintCellY(40, cells), "size " + row[0]);
			assertEquals((cells % 2) == 0, CPathfindingProcessor.isCollisionSizeBetterSuitedForCorners(row[0]),
					"path points on cell corners, size " + row[0]);
		}
	}

	@Test
	void footprintMatchesCellByCellForEveryMovementType() throws IOException {
		final Random random = new Random(11);
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		final short[] terrain = new short[SIZE * SIZE];
		for (int i = 0; i < terrain.length; i++) {
			if (random.nextInt(5) == 0) {
				terrain[i] = FLAGS[random.nextInt(FLAGS.length)];
				if (random.nextInt(3) == 0) {
					terrain[i] |= FLAGS[random.nextInt(FLAGS.length)];
				}
			}
		}
		wpm.setPathing(terrain);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		final byte[] overlay = (byte[]) TestObjects.get(grid, "dynamicPathingOverlay");
		for (int i = 0; i < overlay.length; i++) {
			if (random.nextInt(9) == 0) {
				// a byte with its high bit set too, which widens to a negative number
				overlay[i] = (byte) (FLAGS[random.nextInt(FLAGS.length)] | (random.nextBoolean() ? 0x80 : 0));
			}
		}
		final float[] collisions = { 0f, 8f, 16f, 31f, 32f, 47f, 48f, 64f, 100f };
		int pathable = 0;
		int blocked = 0;
		for (int i = 0; i < 20000; i++) {
			final float x = (random.nextFloat() * (SIZE + 4) * 32f) - 64f;
			final float y = (random.nextFloat() * (SIZE + 4) * 32f) - 64f;
			final MovementType type = MovementType.values()[random.nextInt(MovementType.values().length)];
			final float collisionSize = collisions[random.nextInt(collisions.length)];
			final boolean expected = reference(grid, terrain, overlay, x, y, type, collisionSize);
			assertEquals(expected, grid.isPathable(x, y, type, collisionSize),
					type + " size " + collisionSize + " at " + x + ", " + y);
			if (collisionSize != 0f) {
				final int cells = PathingGrid.getFootprintCells(collisionSize);
				assertEquals(expected, grid.isFootprintPathable(grid.getFootprintCellX(x, cells),
						grid.getFootprintCellY(y, cells), cells, type), type + " cells from " + x + ", " + y);
			}
			if (expected) {
				pathable++;
			}
			else {
				blocked++;
			}
		}
		// both answers are met often enough for the comparison to mean something
		assertEquals(true, (pathable > 500) && (blocked > 500), pathable + " pathable, " + blocked + " blocked");
	}
}
