package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;

/** The walk over the cells near cliffs and ramps leaves what a walk over every cell of the map leaves. */
class CCliffLayoutCellsTest {
	private static final CCliffLayout.CliffTypes TYPES = new CCliffLayout.CliffTypes() {
		@Override
		public String getRampModelDir(final int cliffType) {
			return "Ramp" + (cliffType % 2);
		}

		@Override
		public boolean has(final String path) {
			return (path.hashCode() % 3) != 0;
		}
	};

	private static final CCliffLayout.CliffTypes ANY_RAMP = new CCliffLayout.CliffTypes() {
		@Override
		public String getRampModelDir(final int cliffType) {
			return "Ramp";
		}

		@Override
		public boolean has(final String path) {
			return true;
		}
	};

	@Test
	void theCellsNearCliffsAndRampsAreEnough() throws IOException {
		final Random random = new Random(3);
		int ramps = 0;
		for (int map = 0; map < 4000; map++) {
			final int columns = 4 + random.nextInt(22);
			final int rows = 4 + random.nextInt(22);
			final CTerrainCorner[][] expected = corners(columns, rows, map);
			final CTerrainCorner[][] actual = corners(columns, rows, map);
			CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(expected), columns, rows);
			CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(actual), columns, rows);
			final CCliffLayout.Cells cells = CCliffLayout.findCells(new CCliffLayout.CornerObjects(actual), columns, rows);
			final Models actualModels = new Models();
			for (int walk = 0; walk < 12; walk++) {
				final Models expectedModels = new Models();
				wholeWalk(expected, columns, rows, new Rectangle(0, 0, columns - 1, rows - 1), TYPES, expectedModels);
				CCliffLayout.update(new CCliffLayout.CornerObjects(actual), columns, rows, cells, TYPES, actualModels);
				CCliffLayout.updateWaiting(new CCliffLayout.CornerObjects(actual), columns, rows, cells, TYPES, actualModels);
				assertEquals(new ArrayList<>(expectedModels.placed.values()), new ArrayList<>(actualModels.placed.values()));
				assertEquals(state(expected), state(actual));
				ramps += actualModels.ramps;
				for (int hidden = random.nextInt(4); hidden > 0; hidden--) {
					final int i = random.nextInt(columns);
					final int j = random.nextInt(rows);
					expected[i][j].hideCliff = true;
					actual[i][j].hideCliff = true;
					cells.hidden(i, j, actual[i][j].isRamp());
				}
			}
		}
		assertTrue(ramps > 500, "the maps have ramps: " + ramps);
	}

	/** A cliff is laid out again when a cell of it was hidden, not when one of another cliff was. */
	@Test
	void onlyTheCliffsOfHiddenCellsAreWalkedAgain() throws IOException {
		final CTerrainCorner[][] corners = new CTerrainCorner[20][10];
		for (int i = 0; i < 20; i++) {
			for (int j = 0; j < 10; j++) {
				final Corner corner = new Corner();
				corner.load(new MapFileInput("test", new ByteArrayInputStream(
						new byte[] { 0, 32, 0, 32, 0, 0, (byte) ((i == 4) || (i == 14) ? 3 : 2) })), 11);
				corners[i][j] = new CTerrainCorner(corner);
			}
		}
		CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(corners), 20, 10);
		final CCliffLayout.Cells cells = CCliffLayout.findCells(new CCliffLayout.CornerObjects(corners), 20, 10);
		final Models models = new Models();
		CCliffLayout.update(new CCliffLayout.CornerObjects(corners), 20, 10, cells, TYPES, models);
		assertEquals(cells.size(), models.cleared);
		assertEquals(2 * 2 * 9, models.placed.size());

		corners[4][5].hideCliff = true;
		cells.hidden(4, 5, false);
		CCliffLayout.updateWaiting(new CCliffLayout.CornerObjects(corners), 20, 10, cells, TYPES, models);
		assertEquals(cells.size() + (cells.size() / 2), models.cleared);
		assertEquals((2 * 2 * 9) - 1, models.placed.size());

		CCliffLayout.update(new CCliffLayout.CornerObjects(corners), 20, 10, cells, TYPES, models);
		assertEquals(cells.size() + (cells.size() / 2), models.cleared);
	}

	/**
	 * Several doodads that each hide cells: the one walk after the last leaves what a walk after each of them did, and
	 * the ramps and cliff types a doodad reads in between are the same too.
	 */
	@Test
	void oneWalkAfterTheLastHidingIsAsOneAfterEach() throws IOException {
		final Random random = new Random(5);
		int walkedEach = 0;
		int walkedOnce = 0;
		for (int map = 0; map < 6000; map++) {
			final int columns = 4 + random.nextInt(40);
			final int rows = 4 + random.nextInt(40);
			final CTerrainCorner[][] expected = corners(columns, rows, map);
			final CTerrainCorner[][] actual = corners(columns, rows, map);
			CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(expected), columns, rows);
			CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(actual), columns, rows);
			final CCliffLayout.Cells cells = CCliffLayout.findCells(new CCliffLayout.CornerObjects(actual), columns, rows);
			Models expectedModels = new Models();
			final Models actualModels = new Models();
			final Rectangle all = new Rectangle(0, 0, columns - 1, rows - 1);
			wholeWalk(expected, columns, rows, all, TYPES, expectedModels);
			CCliffLayout.update(new CCliffLayout.CornerObjects(actual), columns, rows, cells, TYPES, actualModels);
			for (int doodad = 1 + random.nextInt(8); doodad > 0; doodad--) {
				final int left = random.nextInt(columns);
				final int bottom = random.nextInt(rows);
				for (int i = left; i < Math.min(columns, left + 1 + random.nextInt(4)); i++) {
					for (int j = bottom; j < Math.min(rows, bottom + 1 + random.nextInt(4)); j++) {
						expected[i][j].hideCliff = true;
						actual[i][j].hideCliff = true;
						cells.hidden(i, j, actual[i][j].isRamp());
					}
				}
				expectedModels = new Models();
				wholeWalk(expected, columns, rows, all, TYPES, expectedModels);
				CCliffLayout.update(new CCliffLayout.CornerObjects(actual), columns, rows, cells, TYPES, actualModels);
				walkedEach += cells.size();
				assertEquals(read(expected), read(actual));
			}
			walkedOnce += actualModels.cleared - cells.size();
			CCliffLayout.updateWaiting(new CCliffLayout.CornerObjects(actual), columns, rows, cells, TYPES, actualModels);
			assertEquals(new ArrayList<>(expectedModels.placed.values()), new ArrayList<>(actualModels.placed.values()));
			assertEquals(state(expected), state(actual));
		}
		assertTrue((walkedOnce * 2) < walkedEach, walkedOnce + " cells walked of " + walkedEach);
	}

	/** A hidden corner of a ramp shows again once another doodad hides the cell the ramp is drawn from. */
	@Test
	void aRampCornerHiddenEarlierShowsAgainAsAfterEachWalk() throws IOException {
		final Random random = new Random(7);
		int shownAgain = 0;
		for (int map = 0; map < 20000; map++) {
			final CTerrainCorner[][] expected = ramp(random);
			final CTerrainCorner[][] actual = new CTerrainCorner[8][8];
			for (int i = 0; i < 8; i++) {
				for (int j = 0; j < 8; j++) {
					actual[i][j] = new CTerrainCorner(expected[i][j]);
				}
			}
			CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(expected), 8, 8);
			CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(actual), 8, 8);
			final CCliffLayout.Cells cells = CCliffLayout.findCells(new CCliffLayout.CornerObjects(actual), 8, 8);
			Models expectedModels = new Models();
			final Models actualModels = new Models();
			final Rectangle all = new Rectangle(0, 0, 7, 7);
			// the same walk twice, so that the first hiding finds the cliff settled
			for (int walk = 0; walk < 3; walk++) {
				expectedModels = new Models();
				wholeWalk(expected, 8, 8, all, ANY_RAMP, expectedModels);
				CCliffLayout.update(new CCliffLayout.CornerObjects(actual), 8, 8, cells, ANY_RAMP, actualModels);
			}
			for (int doodad = 0; doodad < 6; doodad++) {
				final int i = 1 + random.nextInt(5);
				final int j = 1 + random.nextInt(5);
				expected[i][j].hideCliff = true;
				actual[i][j].hideCliff = true;
				cells.hidden(i, j, actual[i][j].isRamp());
				expectedModels = new Models();
				wholeWalk(expected, 8, 8, all, ANY_RAMP, expectedModels);
				CCliffLayout.update(new CCliffLayout.CornerObjects(actual), 8, 8, cells, ANY_RAMP, actualModels);
				shownAgain += expected[i][j].hideCliff ? 0 : 1;
			}
			CCliffLayout.updateWaiting(new CCliffLayout.CornerObjects(actual), 8, 8, cells, ANY_RAMP, actualModels);
			assertEquals(new ArrayList<>(expectedModels.placed.values()), new ArrayList<>(actualModels.placed.values()));
			assertEquals(state(expected), state(actual));
		}
		assertTrue(shownAgain > 100, "corners shown again: " + shownAgain);
	}

	/**
	 * Single corners a level up, with ramps of any shape: only the ramp of a cell that rises both ways reaches over to
	 * a cell that is a cliff itself.
	 */
	private static CTerrainCorner[][] ramp(final Random random) throws IOException {
		final CTerrainCorner[][] corners = new CTerrainCorner[8][8];
		for (int i = 0; i < 8; i++) {
			for (int j = 0; j < 8; j++) {
				final Corner corner = new Corner();
				corner.load(new MapFileInput("test", new ByteArrayInputStream(
						new byte[] { 0, 32, 0, 32, 0, 0, (byte) (random.nextInt(5) == 0 ? 3 : 2) })), 11);
				corners[i][j] = new CTerrainCorner(corner);
				corners[i][j].setRamp(random.nextInt(2));
			}
		}
		return corners;
	}

	/** A walk is left for later only where the next one would not see what it changed. */
	@Test
	void theCliffIsWalkedOnceForAllHiddenCells() throws IOException {
		final CTerrainCorner[][] corners = new CTerrainCorner[10][10];
		for (int i = 0; i < 10; i++) {
			for (int j = 0; j < 10; j++) {
				final Corner corner = new Corner();
				corner.load(new MapFileInput("test", new ByteArrayInputStream(
						new byte[] { 0, 32, 0, 32, 0, 0, (byte) (i == 4 ? 3 : 2) })), 11);
				corners[i][j] = new CTerrainCorner(corner);
			}
		}
		CCliffLayout.markCliffs(new CCliffLayout.CornerObjects(corners), 10, 10);
		final CCliffLayout.Cells cells = CCliffLayout.findCells(new CCliffLayout.CornerObjects(corners), 10, 10);
		final Models models = new Models();
		CCliffLayout.update(new CCliffLayout.CornerObjects(corners), 10, 10, cells, TYPES, models);
		for (int j = 1; j < 9; j++) {
			corners[4][j].hideCliff = true;
			cells.hidden(4, j, false);
			CCliffLayout.update(new CCliffLayout.CornerObjects(corners), 10, 10, cells, TYPES, models);
		}
		assertEquals(cells.size(), models.cleared);
		CCliffLayout.updateWaiting(new CCliffLayout.CornerObjects(corners), 10, 10, cells, TYPES, models);
		assertEquals(2 * cells.size(), models.cleared);
		assertEquals((2 * 9) - 8, models.placed.size());
	}

	private static String read(final CTerrainCorner[][] corners) {
		final StringBuilder read = new StringBuilder();
		for (final CTerrainCorner[] column : corners) {
			for (final CTerrainCorner corner : column) {
				read.append(corner.hideCliff ? 'h' : '-').append(corner.isRamp() ? 'R' : '-').append(corner.getCliffTexture());
			}
		}
		return read.toString();
	}

	/** Two or three levels in patches, with ramp flags about some of their edges. */
	private static CTerrainCorner[][] corners(final int columns, final int rows, final int seed)
			throws IOException {
		final Random random = new Random(seed);
		final int[][] levels = new int[columns][rows];
		for (int patch = 0; patch < 4; patch++) {
			final int left = random.nextInt(columns);
			final int bottom = random.nextInt(rows);
			final int level = 1 + random.nextInt(4);
			for (int i = left; i < Math.min(columns, left + 7); i++) {
				for (int j = bottom; j < Math.min(rows, bottom + 7); j++) {
					levels[i][j] = level;
				}
			}
		}
		final CTerrainCorner[][] corners = new CTerrainCorner[columns][rows];
		for (int i = 0; i < columns; i++) {
			for (int j = 0; j < rows; j++) {
				final int cliffTexture = random.nextInt(3) == 0 ? 15 : random.nextInt(2);
				final Corner corner = new Corner();
				corner.load(new MapFileInput("test", new ByteArrayInputStream(new byte[] { 0, 32, 0, 32, 0, 0,
						(byte) ((cliffTexture << 4) | (levels[i][j] == 0 ? 2 : levels[i][j])) })), 11);
				corners[i][j] = new CTerrainCorner(corner);
			}
		}
		for (int ramp = 0; ramp < 10; ramp++) {
			final int left = random.nextInt(columns - 1);
			final int bottom = random.nextInt(rows - 1);
			final int width = 1 + random.nextInt(3);
			final int height = 1 + random.nextInt(3);
			for (int i = left; i < Math.min(columns, left + width); i++) {
				for (int j = bottom; j < Math.min(rows, bottom + height); j++) {
					corners[i][j].setRamp(1);
				}
			}
		}
		return corners;
	}

	private static String state(final CTerrainCorner[][] corners) {
		final StringBuilder state = new StringBuilder();
		for (final CTerrainCorner[] column : corners) {
			for (final CTerrainCorner corner : column) {
				state.append(corner.cliff ? 'c' : '-').append(corner.romp ? 'r' : '-').append(corner.hideCliff ? 'h' : '-')
						.append(corner.openCliff ? 'o' : '-').append(corner.isRamp() ? 'R' : '-')
						.append(corner.getCliffTexture()).append(' ');
			}
			state.append('\n');
		}
		return state.toString();
	}

	private static final class Models implements CCliffLayout.Listener {
		private final Map<Integer, String> placed = new TreeMap<>();
		private int cleared;
		private int ramps;

		@Override
		public void clear(final int index) {
			this.placed.remove(index);
			this.cleared++;
		}

		@Override
		public void ramp(final int index, final String path, final int column, final int row,
				final int cliffType) {
			this.placed.put(index, "ramp " + path + " " + column + " " + row);
			this.ramps++;
		}

		@Override
		public void cliff(final int index, final int column, final int row, final int base, final int cliffType) {
			this.placed.put(index, "cliff " + column + " " + row + " " + base + " " + cliffType);
		}
	}

	private static void wholeWalk(final CTerrainCorner[][] corners, final int columns, final int rows,
			final Rectangle area, final CCliffLayout.CliffTypes cliffTypes, final CCliffLayout.Listener listener) throws IOException {
		for (int i = (int) area.getX(); i < (int) (area.getX() + area.getWidth()); i++) {
			for (int j = (int) area.getY(); j < (int) (area.getY() + area.getHeight()); j++) {
				corners[i][j].romp = false;
				corners[i][j].openCliff = false;
			}
		}

		final Rectangle adjusted = new Rectangle(area.x - 2, area.y - 2, area.width + 4, area.height + 4);
		final Rectangle rampArea = new Rectangle();
		Intersector.intersectRectangles(new Rectangle(0, 0, columns, rows), adjusted, rampArea);

		final int xLimit = (int) ((rampArea.getX() + rampArea.getWidth()) - 1);
		for (int i = (int) rampArea.getX(); i < xLimit; i++) {
			final int yLimit = (int) ((rampArea.getY() + rampArea.getHeight()) - 1);
			for (int j = (int) rampArea.getY(); j < yLimit; j++) {
				final CTerrainCorner bottomLeft = corners[i][j];
				final CTerrainCorner bottomRight = corners[i + 1][j];
				final CTerrainCorner topLeft = corners[i][j + 1];
				final CTerrainCorner topRight = corners[i + 1][j + 1];

				if (bottomLeft.cliff && !bottomLeft.hideCliff) {
					final int base = Math.min(Math.min(bottomLeft.getLayerHeight(), bottomRight.getLayerHeight()),
							Math.min(topLeft.getLayerHeight(), topRight.getLayerHeight()));

					final boolean facingDown = (topLeft.getLayerHeight() >= bottomLeft.getLayerHeight())
							&& (topRight.getLayerHeight() >= bottomRight.getLayerHeight());
					final boolean facingLeft = (bottomRight.getLayerHeight() >= bottomLeft.getLayerHeight())
							&& (topRight.getLayerHeight() >= topLeft.getLayerHeight());

					int bottomLeftCliffTex = bottomLeft.getCliffTexture();
					if (bottomLeftCliffTex == 15) {
						boolean foundTexture = false;
						final int topLeftCliffTex = topLeft.getCliffTexture();
						if (topLeftCliffTex == 15) {
							final int topRightCliffTex = topRight.getCliffTexture();
							if (topRightCliffTex == 15) {
								final int bottomRightCliffTex = bottomRight.getCliffTexture();
								if (bottomRightCliffTex == 15) {
									bottomLeftCliffTex -= 14;
								}
								else {
									bottomLeftCliffTex = bottomRightCliffTex;
									foundTexture = true;
								}
							}
							else {
								bottomLeftCliffTex = topRightCliffTex;
								foundTexture = true;
							}
						}
						else {
							bottomLeftCliffTex = topLeftCliffTex;
							foundTexture = true;
						}
						if (foundTexture) {
							bottomLeft.setCliffTexture(bottomLeftCliffTex);
						}
					}
					if (!(facingDown && (j == 0)) && !(!facingDown && (j >= (rows - 2))) && !(facingLeft && (i == 0))
							&& !(!facingLeft && (i >= (columns - 2)))) {
						final boolean verticalRamp = (bottomLeft.isRamp() != bottomRight.isRamp())
								&& (topLeft.isRamp() != topRight.isRamp());

						final boolean horizontalRamp = (bottomLeft.isRamp() != topLeft.isRamp())
								&& (bottomRight.isRamp() != topRight.isRamp());

						if (verticalRamp || horizontalRamp) {
							final boolean rampBlockedByCliff = (verticalRamp
									&& corners[i][j + (facingDown ? -1 : 1)].cliff)
									|| (horizontalRamp && corners[i + (facingLeft ? -1 : 1)][j].cliff);
							final int topLeftHeight = topLeft.getLayerHeight() - base;
							final int topRightHeight = topRight.getLayerHeight() - base;
							final int bottomRightHeight = bottomRight.getLayerHeight() - base;
							final int bottomLeftHeight = bottomLeft.getLayerHeight() - base;
							boolean invalidRamp = false;
							if (true) {
								if (rampBlockedByCliff) {
									invalidRamp = true;
								}
								else if (topLeftHeight > 1) {
									invalidRamp = true;
									topLeft.setRamp(0);
								}
								else if (topRightHeight > 1) {
									invalidRamp = true;
									topRight.setRamp(0);
								}
								else if (bottomRightHeight > 1) {
									invalidRamp = true;
									bottomRight.setRamp(0);
								}
								else if (bottomLeftHeight > 1) {
									invalidRamp = true;
									bottomLeft.setRamp(0);
								}
							}
							if (!invalidRamp) {
								final String rampModelDir = cliffTypes.getRampModelDir(bottomLeftCliffTex);
								final String fileName = "Doodads\\Terrain\\" + rampModelDir + "\\" + rampModelDir
										+ getRampLetter(topLeftHeight, topLeft.isRamp())
										+ getRampLetter(topRightHeight, topRight.isRamp())
										+ getRampLetter(bottomRightHeight, bottomRight.isRamp())
										+ getRampLetter(bottomLeftHeight, bottomLeft.isRamp()) + "0.mdx";

								if (cliffTypes.has(fileName)) {
									listener.ramp((i * rows) + j, fileName, i + ((horizontalRamp ? 1 : 0) * (facingLeft ? -1 : 0)),
											j - ((verticalRamp ? 1 : 0) * (facingDown ? 1 : 0)), bottomLeftCliffTex);
									bottomLeft.romp = true;
									bottomLeft.setCliffTexture(bottomLeftCliffTex);
									bottomRight.setCliffTexture(bottomLeftCliffTex);
									topLeft.setCliffTexture(bottomLeftCliffTex);
									topRight.setCliffTexture(bottomLeftCliffTex);
									final CTerrainCorner across = corners[i
											+ ((facingLeft ? -1 : 1) * (horizontalRamp ? 1 : 0))][j
													+ ((facingDown ? -1 : 1) * (verticalRamp ? 1 : 0))];
									across.setCliffTexture(bottomLeftCliffTex);
									across.romp = true;

									continue;
								}
							}
						}
					}

					if (CCliffLayout.isCornerRampEntrance(new CCliffLayout.CornerObjects(corners), columns, rows, i, j)) {
						continue;
					}

					// Ramps move 1 right/down in some cases and thus their area is one bigger to
					// the top and left.
					if (!area.contains(i, j)) {
						continue;
					}

					if (touchesSlope(corners, columns, rows, i, j)) {
						bottomLeft.openCliff = true;
						continue;
					}

					listener.cliff((i * rows) + j, i, j, base, bottomLeftCliffTex);
				}
			}
		}
		for (int i = (int) rampArea.getX(); i < xLimit; i++) {
			final int yLimit = (int) ((rampArea.getY() + rampArea.getHeight()) - 1);
			for (int j = (int) rampArea.getY(); j < yLimit; j++) {
				final CTerrainCorner bottomLeft = corners[i][j];
				if (bottomLeft.isRamp() && !bottomLeft.romp) {
					bottomLeft.hideCliff = false;
				}
			}
		}
	}

	private static boolean touchesSlope(final CTerrainCorner[][] corners, final int columns, final int rows, final int x,
			final int y) {
		return (CCliffLayout.rampHeight(new CCliffLayout.CornerObjects(corners), columns, rows, x, y) != 0f)
				|| (CCliffLayout.rampHeight(new CCliffLayout.CornerObjects(corners), columns, rows, x + 1, y) != 0f)
				|| (CCliffLayout.rampHeight(new CCliffLayout.CornerObjects(corners), columns, rows, x, y + 1) != 0f)
				|| (CCliffLayout.rampHeight(new CCliffLayout.CornerObjects(corners), columns, rows, x + 1, y + 1) != 0f);
	}

	private static char getRampLetter(final int layerHeightOffset, final boolean isRamp) {
		if (isRamp) {
			switch (layerHeightOffset) {
			case 0:
				return 'L';
			case 1:
				return 'H';
			case 2:
				return 'X';
			default:
				throw new IllegalArgumentException("Invalid ramp");
			}
		}
		else {
			return (char) ('A' + layerHeightOffset);
		}
	}
}
