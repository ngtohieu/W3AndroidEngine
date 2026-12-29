package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.viewer5.Camera;

public class ConsoleOpeningsTest {
	private static final float PIECE = 0.256f;

	private static float screenLeft(final float width, final float height) {
		final float screen = (0.6f * width) / height;
		return (0.8f - screen) / 2;
	}

	private static boolean open(final int width, final int height, final float artLeft, final float artRight) {
		final float left = screenLeft(width, height);
		return ConsoleOpenings.openBeside(left, 0.8f - left, artLeft, artRight);
	}

	@Test
	public void theConsoleEndsWhereItsEdgePiecesDo() {
		assertEquals(-PIECE * (14f / 1024), ConsoleOpenings.leftEdge(1010, 1024, PIECE), 1e-6f);
		assertEquals(0.8f + (PIECE * (52f / 1024)), ConsoleOpenings.rightEdge(51, 1024, 0.8f, PIECE), 1e-6f);
		// pieces with nothing on them end the console at its 4:3 sides
		assertEquals(0, ConsoleOpenings.leftEdge(1024, 1024, PIECE), 0);
		assertEquals(0.8f, ConsoleOpenings.rightEdge(-1, 1024, 0.8f, PIECE), 0);
	}

	@Test
	public void worldIsSeenBesideTheConsoleOnlyOnAWiderScreen() {
		final float artLeft = ConsoleOpenings.leftEdge(1010, 1024, PIECE);
		final float artRight = ConsoleOpenings.rightEdge(51, 1024, 0.8f, PIECE);
		assertFalse(open(1024, 768, artLeft, artRight));
		assertTrue(open(1920, 1080, artLeft, artRight));
		assertTrue(open(3440, 1369, artLeft, artRight));
	}

	@Test
	public void underTheConsoleNothingIsDrawn() {
		final float left = screenLeft(3440, 1369);
		final Rectangle covered = ConsoleOpenings.covered(left, 0.8f - left, 0, 0.8f, 3440, 287,
				new Rectangle());
		assertEquals(808, covered.x, 0);
		assertEquals(1824, covered.width, 0);
		assertEquals(0, covered.y, 0);
		assertEquals(287, covered.height, 0);
	}

	/** The same pixel of the screen looks at the same place, with and without the view reaching further down. */
	@Test
	public void reachingDownDoesNotMoveThePicture() {
		final Camera framed = new Camera();
		framed.viewport(new Rectangle(0, 287, 3440, 1082));
		framed.perspective(1.2f, framed.getAspect(), 100, 5000);
		framed.update();
		final Camera open = new Camera();
		open.viewport(new Rectangle(0, 0, 3440, 1369), 287);
		open.perspective(1.2f, open.getAspect(), 100, 5000);
		open.update();
		assertEquals(framed.getAspect(), open.getAspect(), 0);
		for (final Vector2 pixel : new Vector2[] { new Vector2(0, 287), new Vector2(1720, 828),
				new Vector2(3440, 1369) }) {
			final float[] a = framed.screenToWorldRay(new float[6], pixel);
			final float[] b = open.screenToWorldRay(new float[6], pixel);
			assertArrayEquals(a, b, 0.5f);
		}
		// and the strip below is a continuation of it downwards
		final float[] edge = open.screenToWorldRay(new float[6], new Vector2(0, 287));
		final float[] below = open.screenToWorldRay(new float[6], new Vector2(0, 0));
		assertTrue(below[4] < edge[4]);
	}
}
