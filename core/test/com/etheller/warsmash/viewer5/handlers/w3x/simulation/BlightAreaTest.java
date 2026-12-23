package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;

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
	void aCircleOf600TakesAwayOneOf700() {
		this.game.setBlight(100, -100, 700, true);
		assertFalse("0".equals(this.map.blight()));
		this.game.setBlight(100, -100, 600, false);
		assertEquals("0", this.map.blight());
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
