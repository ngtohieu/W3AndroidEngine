package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.RenderCorners;

/** The drawn terrain's corners, kept in arrays, answer and lay out cliffs and ramps as the simulation's objects do. */
class RenderCornersTest {
	private static final int COLUMNS = 37;
	private static final int ROWS = 23;

	private static War3MapW3e map(final long seed) throws IOException {
		final Random random = new Random(seed);
		final int[] layers = new int[COLUMNS * ROWS];
		final int[] ramps = new int[COLUMNS * ROWS];
		for (int i = 0; i < layers.length; i++) {
			// Steps of three cells, so that the slopes and edges the ramps need come up.
			layers[i] = 2 + (((((i % COLUMNS) / 3) + ((i / COLUMNS) / 3)) + random.nextInt(8) / 7) % 3);
			ramps[i] = random.nextInt(2);
		}
		return CTerrainDataTest.map(COLUMNS, ROWS, (column, row) -> layers[(row * COLUMNS) + column],
				(column, row) -> (column * row) % 3, (column, row) -> ramps[(row * COLUMNS) + column]);
	}

	private static final class Recorder implements CCliffLayout.Listener {
		private final List<String> pieces = new ArrayList<>();

		@Override
		public void clear(final int index) {
		}

		@Override
		public void ramp(final int index, final String path, final int column, final int row,
				final int cliffType) {
			this.pieces.add(path + " " + column + " " + row);
		}

		@Override
		public void cliff(final int index, final int column, final int row, final int base, final int cliffType) {
			this.pieces.add("cliff " + column + " " + row + " " + base + " " + cliffType);
		}
	}

	private static final CCliffLayout.CliffTypes TYPES = new CCliffLayout.CliffTypes() {
		@Override
		public String getRampModelDir(final int cliffType) {
			return "Ramp" + cliffType;
		}

		@Override
		public boolean has(final String path) {
			return (path.hashCode() & 1) == 0;
		}
	};

	private static void assertSame(final CTerrainCorner[][] objects, final RenderCorners arrays) {
		for (int x = 0; x < COLUMNS; x++) {
			for (int y = 0; y < ROWS; y++) {
				final CTerrainCorner corner = objects[x][y];
				final String at = x + " " + y;
				assertEquals(corner.getGroundHeight(), arrays.getGroundHeight(x, y), at);
				assertEquals(corner.getWaterHeight(), arrays.getWaterHeight(x, y), at);
				assertEquals(corner.computeFinalGroundHeight(), arrays.computeFinalGroundHeight(x, y), at);
				assertEquals(corner.getGroundTexture(), arrays.getGroundTexture(x, y), at);
				assertEquals(corner.getGroundVariation(), arrays.getGroundVariation(x, y), at);
				assertEquals(corner.getCliffTexture(), arrays.getCliffTexture(x, y), at);
				assertEquals(corner.getCliffVariation(), arrays.getCliffVariation(x, y), at);
				assertEquals(corner.getLayerHeight(), arrays.getLayerHeight(x, y), at);
				assertEquals(corner.isRamp(), arrays.isRamp(x, y), at);
				assertEquals(corner.getWater() != 0, arrays.hasWater(x, y), at);
				assertEquals(corner.getBlight() != 0, arrays.isBlighted(x, y), at);
				assertEquals(corner.getBoundary() != 0, arrays.isBoundary(x, y), at);
				assertEquals((corner.getBoundary() != 0) || (corner.getMapEdge() != 0), arrays.isBoundaryOrEdge(x, y),
						at);
				assertEquals(corner.cliff, arrays.isCliff(x, y), at);
				assertEquals(corner.romp, arrays.isRomp(x, y), at);
				assertEquals(corner.hideCliff, arrays.isHideCliff(x, y), at);
				assertEquals(corner.openCliff, arrays.isOpenCliff(x, y), at);
			}
		}
	}

	@Test
	void theLayoutIsTheSameAsWithAnObjectForEachCorner() throws IOException {
		int ramps = 0;
		for (long seed = 0; seed < 20; seed++) {
			final Corner[][] file = map(seed).getCorners();
			final Random random = new Random(seed);
			final CTerrainCorner[][] objects = new CTerrainCorner[COLUMNS][ROWS];
			for (int y = 0; y < ROWS; y++) {
				for (int x = 0; x < COLUMNS; x++) {
					final Corner corner = file[y][x];
					corner.setGroundHeight(random.nextFloat());
					corner.setWaterHeight(random.nextFloat());
					corner.setGroundTexture(random.nextInt(63));
					corner.setGroundVariation(random.nextInt(32));
					corner.setCliffTexture(random.nextInt(4) == 0 ? 15 : random.nextInt(2));
					corner.setBlight(random.nextBoolean());
					objects[x][y] = new CTerrainCorner(corner);
				}
			}
			final CCliffLayout.Corners wrapped = new CCliffLayout.CornerObjects(objects);
			final RenderCorners arrays = new RenderCorners(file);
			assertSame(objects, arrays);
			CCliffLayout.markCliffs(wrapped, COLUMNS, ROWS);
			CCliffLayout.markCliffs(arrays, COLUMNS, ROWS);
			final Recorder expected = new Recorder();
			final Recorder actual = new Recorder();
			final CCliffLayout.Cells cells = CCliffLayout.findCells(wrapped, COLUMNS, ROWS);
			final CCliffLayout.Cells arrayCells = CCliffLayout.findCells(arrays, COLUMNS, ROWS);
			assertEquals(cells.size(), arrayCells.size());
			CCliffLayout.update(wrapped, COLUMNS, ROWS, cells, TYPES, expected);
			CCliffLayout.update(arrays, COLUMNS, ROWS, arrayCells, TYPES, actual);
			assertSame(objects, arrays);
			for (int k = 0; k < 30; k++) {
				final int x = random.nextInt(COLUMNS);
				final int y = random.nextInt(ROWS);
				objects[x][y].hideCliff = true;
				arrays.setHideCliff(x, y, true);
				cells.hidden(x, y, arrays.isRamp(x, y));
				arrayCells.hidden(x, y, arrays.isRamp(x, y));
			}
			CCliffLayout.update(wrapped, COLUMNS, ROWS, cells, TYPES, expected);
			CCliffLayout.update(arrays, COLUMNS, ROWS, arrayCells, TYPES, actual);
			CCliffLayout.updateWaiting(wrapped, COLUMNS, ROWS, cells, TYPES, expected);
			CCliffLayout.updateWaiting(arrays, COLUMNS, ROWS, arrayCells, TYPES, actual);
			assertSame(objects, arrays);
			assertEquals(expected.pieces, actual.pieces);
			for (final String piece : expected.pieces) {
				ramps += piece.startsWith("cliff") ? 0 : 1;
			}
			for (int x = 0; x < (COLUMNS - 1); x++) {
				for (int y = 0; y < (ROWS - 1); y++) {
					assertEquals(CCliffLayout.rampHeight(wrapped, COLUMNS, ROWS, x, y),
							CCliffLayout.rampHeight(arrays, COLUMNS, ROWS, x, y));
					assertEquals(CCliffLayout.isCornerRampEntrance(wrapped, COLUMNS, ROWS, x, y),
							CCliffLayout.isCornerRampEntrance(arrays, COLUMNS, ROWS, x, y));
				}
			}
		}
		assertTrue(ramps > 100, "ramps " + ramps);
	}

	@Test
	void aRowPastTheEdgeIsNoCornerOfTheNextColumn() throws IOException {
		final RenderCorners corners = new RenderCorners(map(0).getCorners());
		assertThrows(ArrayIndexOutOfBoundsException.class, () -> corners.isRamp(COLUMNS, 0));
		assertThrows(ArrayIndexOutOfBoundsException.class, () -> corners.isRamp(1, -1));
		assertThrows(ArrayIndexOutOfBoundsException.class, () -> corners.isRamp(0, ROWS));
	}
}
