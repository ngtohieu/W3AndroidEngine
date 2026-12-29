package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;

/** Which tiles a script's blight at a point, in a rectangle and in a circle covers, and what taking it away leaves. */
class BlightAreaTest {
	private final BlightTestGame map = new BlightTestGame();
	private final CSimulation game = this.map.game;

	BlightAreaTest() throws IOException {
	}

	private String point(final float x, final float y) {
		this.game.setBlightPoint(x, y, true);
		final String blight = this.map.blight();
		this.game.setBlightPoint(x, y, false);
		assertEquals("0", this.map.blight());
		return blight;
	}

	private String rect(final float minX, final float minY, final float maxX, final float maxY) {
		final Rectangle rect = new Rectangle(minX, minY, maxX - minX, maxY - minY);
		this.game.setBlightRect(rect, true);
		final String blight = this.map.blight();
		this.game.setBlightRect(rect, false);
		assertEquals("0", this.map.blight());
		return blight;
	}

	@Test
	void aPointIsCutTowardTheMiddleOfTheMap() {
		assertEquals("4: 0, 0 .. 256, 256", point(100, 100));
		assertEquals("4: -128, -128 .. 128, 128", point(-100, -100));
		assertEquals("4: -256, -256 .. 0, 0", point(-192, -200));
		assertEquals("4: -384, 0 .. -128, 256", point(-320, 64));
	}

	@Test
	void aRectangleEndsAtItsRoundedSides() {
		assertEquals("16: -256, -256 .. 256, 256", rect(-300, -300, 300, 300));
		assertEquals("6: 0, -384 .. 256, 0", rect(10, -330, 200, 50));
		assertEquals("6: -256, 256 .. 128, 512", rect(-192, 192, 191, 448));
	}

	@Test
	void aRectangleWhoseSidesFallTogetherIsEmpty() {
		assertEquals("0", rect(0, 0, 50, 50));
		assertEquals("0", rect(0, 0, 500, 50));
	}

	@Test
	void aCircleOf600TakesAwayOneOf700ButForItsTopmostRow() {
		this.game.setBlight(100, -100, 700, true);
		assertFalse("0".equals(this.map.blight()));
		this.game.setBlight(100, -100, 600, false);
		assertEquals("6: -256, 512 .. 512, 640", this.map.blight());
	}

	/** The rows of tiles with that blight round the corner at 0, 0 (or those without it, of the 1000 laid first). */
	private String rows(final boolean blighted) {
		return rows(blighted, 0, 0);
	}

	private String rows(final boolean blighted, final float cornerX, final float cornerY) {
		final StringBuilder rows = new StringBuilder();
		final int[] all = CBlight.shapeRows(CBlight.getBlightCornerRadius(1000));
		for (int y = 8; y >= -9; y--) {
			final int row = (y + 9) * 2;
			int first = Integer.MAX_VALUE;
			int last = 0;
			int count = 0;
			for (int x = all[row]; x <= all[row + 1]; x++) {
				if (PathingGrid.PathingFlags.isPathingFlag(this.game.getPathingGrid().getPathing(cornerX + (x * 128) + 64,
						cornerY + (y * 128) + 64),
						PathingGrid.PathingFlags.BLIGHTED) == blighted) {
					first = Math.min(first, x);
					last = x;
					count++;
				}
			}
			if (count > 0) {
				assertEquals((last - first) + 1, count, "row " + y + " in one piece");
				rows.append(y).append(": ").append(first).append("..").append(last).append(" | ");
			}
		}
		return rows.toString();
	}

	private String cleared(final float x, final float y, final float radius) {
		this.game.setBlight(0, 0, 1000, true);
		this.game.setBlight(x, y, radius, false);
		return rows(false);
	}

	/** Measured on 1.29. */
	@Test
	void theCircleTakenAwayHasNoTopmostRow() {
		this.game.setBlight(0, 0, 600, true);
		assertEquals("5: -3..2 | 4: -4..3 | 3: -5..4 | 2: -6..5 | 1: -6..5 | 0: -6..5 | -1: -6..5 | -2: -6..5 | -3: -6..5 | "
				+ "-4: -5..4 | -5: -4..3 | -6: -3..2 | ", rows(true));
		this.game.setBlight(0, 0, 600, false);
		assertEquals("5: -3..2 | ", rows(true));
		final String of600 = "4: -4..3 | 3: -5..4 | 2: -6..5 | 1: -6..5 | 0: -6..5 | -1: -6..5 | -2: -6..5 | -3: -6..5 | "
				+ "-4: -5..4 | -5: -4..3 | -6: -3..2 | ";
		assertEquals(of600, cleared(0, 0, 600));
		assertEquals(of600, cleared(0, 0, 700));
		assertEquals(of600, cleared(32, 32, 600));
		assertEquals("3: -4..3 | 2: -4..3 | 1: -5..4 | 0: -5..4 | -1: -5..4 | -2: -5..4 | -3: -4..3 | -4: -4..3 | "
				+ "-5: -2..1 | ", cleared(0, 0, 500));
		assertEquals("2: -3..2 | 1: -4..3 | 0: -4..3 | -1: -4..3 | -2: -4..3 | -3: -3..2 | -4: -2..1 | ",
				cleared(0, 0, 400));
		assertEquals("2: -1..0 | 1: -2..1 | 0: -3..1 | -1: -3..1 | -2: -2..1 | -3: -1..0 | ", cleared(0, 0, 300));
	}

	/** Measured on 1.29: the same tiles go at corners right of and above the middle of the map as left of and below it. */
	@Test
	void theRowLeftOutIsTheTopmostOneWhereverTheCircleIs() {
		for (final float radius : new float[] { 300, 400, 500, 600 }) {
			final String expected = cleared(0, 0, radius);
			for (final float[] corner : new float[][] { { 768, 768 }, { 768, -768 }, { -768, 768 }, { -768, -768 }, { 896, 256 } }) {
				this.game.setBlightRect(new Rectangle(-2048, -2048, 4096, 4096), false);
				this.game.setBlight(corner[0], corner[1], 1000, true);
				this.game.setBlight(corner[0], corner[1], radius, false);
				assertEquals(expected, rows(false, corner[0], corner[1]), radius + " at " + corner[0] + ", " + corner[1]);
			}
			this.game.setBlightRect(new Rectangle(-2048, -2048, 4096, 4096), false);
		}
		for (final float at : new float[] { 768, -768 }) {
			this.game.setBlight(at, at, 600, true);
			this.game.setBlight(at, at, 600, false);
			assertEquals("5: -3..2 | ", rows(true, at, at));
			this.game.setBlightRect(new Rectangle(-2048, -2048, 4096, 4096), false);
		}
	}

	/**
	 * Measured on 1.29 at a corner with negative x and y: half a tile further is still that corner. Half a tile beside a
	 * corner with positive ones is not measured; the clearing rounds there as the laying does.
	 */
	@Test
	void aCircleIsTakenAwayFromTheCornerItWouldBeLaidRound() {
		for (final float[] off : new float[][] { { 64, 0 }, { 0, 64 }, { 32, 32 } }) {
			this.game.setBlight(-512, -256, 1000, true);
			this.game.setBlight(-512, -256, 600, false);
			final String atTheCorner = this.map.blight();
			this.game.setBlight(-512, -256, 1000, true);
			this.game.setBlight(-512 + off[0], -256 + off[1], 600, false);
			assertEquals(atTheCorner, this.map.blight());
			this.game.setBlightRect(new Rectangle(-2048, -2048, 4096, 4096), false);
			this.game.setBlight(-512, -256, 600, true);
			this.game.setBlight(-512 + off[0], -256 + off[1], 600, false);
			assertEquals("6: -896, 384 .. -128, 512", this.map.blight());
			this.game.setBlightRect(new Rectangle(-2048, -2048, 4096, 4096), false);
		}
	}

	/** Measured on 1.29: 68 points of 64, four to a tile, stay of a circle taken away from the next corner. */
	@Test
	void aCircleTakenAwayFromTheNextCornerLeavesSeventeenTiles() {
		this.game.setBlight(0, 0, 600, true);
		this.game.setBlight(128, 0, 600, false);
		assertTrue(this.map.blight().startsWith("17: "), this.map.blight());
	}

	@Test
	void aPointOutsideTheMapIsPulledToItsEdge() {
		this.game.setBlight(5000, 0, 1, true);
		assertEquals("2: 1920, -128 .. 2048, 128", this.map.blight());
		this.game.setBlight(5000, 0, 1, false);
		assertEquals("2: 1920, -128 .. 2048, 128", point(5000, 0));
	}

	@Test
	void aTreeTurnsWithTheBlightUnderItAndBack() {
		final CDestructableType type = TestObjects.allocate(CDestructableType.class);
		TestObjects.set(type, "pathingPixelMap", new ArgbImage(2, 2, new int[4]));
		final CDestructable tree = new CDestructable(1, 64f, 64f, 50f, type, null, null);
		this.game.getWorldCollision().addDestructable(tree);
		this.game.setBlightPoint(0, 0, true);
		assertTrue(tree.isBlighted());
		this.game.setBlightRect(new Rectangle(-128, -128, 128, 128), false);
		assertTrue(tree.isBlighted(), "the tile of the tree still has blight");
		this.game.setBlightPoint(0, 0, false);
		assertFalse(tree.isBlighted());
	}
}
