package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;

/** The frame that shows on the minimap what the camera sees. */
class MeleeUIMinimapCameraTest {
	/** 128 tiles are 256 units on this minimap: 64 world units to one. */
	private static final Rectangle MINIMAP = new Rectangle(10, 20, 256, 256);
	private static final float SCALE = 64f;
	private MeleeUIMinimap minimap;

	private static final class Lines extends SpriteBatch {
		private List<Rectangle> made;

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
			assertEquals(4f, r + g + b + a);
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			this.made.add(new Rectangle(x, y, width, height));
		}
	}

	@BeforeEach
	void setUp() {
		this.minimap = new MeleeUIMinimap(new Rectangle(MINIMAP), new Rectangle(0, 0, 128 * 128, 128 * 128), null,
				new Texture[0], new Texture[6]);
		TestObjects.set(this.minimap, "lineTexture", TestObjects.allocate(Texture.class));
		this.minimap.setScreenPixel(0.5f, 0.25f);
	}

	/** The usual camera over the target, turned by the angle: 1650 away, looking 56 degrees down. */
	private static Camera camera(final Vector3 target, final double turned) {
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 1600, 1200));
		camera.perspective((float) Math.toRadians(50), 1600f / 1200f, 100, 5000);
		final double down = Math.toRadians(56);
		final double ahead = Math.toRadians(90 + turned);
		final Vector3 eye = new Vector3((float) (target.x - (1650 * Math.cos(down) * Math.cos(ahead))),
				(float) (target.y - (1650 * Math.cos(down) * Math.sin(ahead))),
				(float) (target.z + (1650 * Math.sin(down))));
		camera.moveToAndFace(eye, target, new Vector3(0, 0, 1));
		camera.update();
		return camera;
	}

	private List<Rectangle> lines(final Vector3 target, final double turned) {
		MeleeUIMinimapPanel.frameView(this.minimap, camera(target, turned), target, new Vector2(), new float[6]);
		final Lines batch = TestObjects.allocate(Lines.class);
		batch.made = new ArrayList<>();
		TestObjects.call(this.minimap, "drawCameraFrame", new Class<?>[] { SpriteBatch.class }, batch);
		return batch.made;
	}

	private static Rectangle around(final List<Rectangle> lines) {
		final Rectangle all = new Rectangle(lines.get(0));
		for (final Rectangle line : lines) {
			assertTrue((line.width == 0.5f) || (line.height == 0.25f), "one pixel thick: " + line);
			all.merge(line);
		}
		return all;
	}

	@Test
	void theUsualCameraGivesARectangleRoundItsTarget() {
		final Vector3 target = new Vector3(6400, 9600, 128);
		final List<Rectangle> lines = lines(target, 0);
		assertEquals(4, lines.size());
		final Rectangle frame = around(lines);
		assertEquals(MINIMAP.x + (target.x / SCALE), frame.x + (frame.width / 2), 0.01f);
		assertEquals(MINIMAP.y + (target.y / SCALE), frame.y + (frame.height / 2), 0.01f);
		// The upper corners of the view see furthest to the sides; it is seen from 1368 above the target.
		final double up = Math.toRadians(56 - 25);
		final double low = Math.toRadians(56 + 25);
		final double height = 1650 * Math.sin(Math.toRadians(56));
		assertEquals((height / Math.tan(up)) - (height / Math.tan(low)), frame.height * SCALE, 5);
		final double farSide = (height / Math.sin(up)) * Math.cos(Math.toRadians(25)) * Math.tan(Math.toRadians(25))
				* (1600.0 / 1200);
		assertEquals(2 * farSide, frame.width * SCALE, 5);
	}

	@Test
	void aTurnedCameraKeepsAnUprightLargerRectangle() {
		final Vector3 target = new Vector3(8000, 8000, 0);
		final Rectangle straight = around(lines(target, 0));
		final List<Rectangle> lines = lines(target, 45);
		assertEquals(4, lines.size());
		final Rectangle turned = around(lines);
		assertEquals(MINIMAP.x + (target.x / SCALE), turned.x + (turned.width / 2), 0.01f);
		assertEquals(MINIMAP.y + (target.y / SCALE), turned.y + (turned.height / 2), 0.01f);
		assertTrue(turned.height > (1.2f * straight.height), turned + " " + straight);
		assertEquals(turned.width, turned.height, 0.05f * turned.width);
	}

	@Test
	void aSideOutsideTheMapIsNotDrawn() {
		final List<Rectangle> atTheLeft = lines(new Vector3(0, 8000, 0), 0);
		assertEquals(3, atTheLeft.size());
		assertEquals(MINIMAP.x, around(atTheLeft).x, 0.001f);
		assertEquals(2, lines(new Vector3(128 * 128, 128 * 128, 0), 0).size());
		assertEquals(0, lines(new Vector3(-20000, 8000, 0), 0).size());
	}

	@Test
	void anEdgeThatMissesTheGroundEndsAtTheFarCorner() {
		final Vector3 target = new Vector3(8000, 8000, 0);
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 1000, 1000));
		camera.perspective((float) Math.toRadians(90), 1, 10, 1000);
		// Level view: the lower edges meet the ground 100 ahead, the upper ones end 1000 ahead and 1000 to the side.
		camera.moveToAndFace(new Vector3(8000, 7000, 100), new Vector3(8000, 8000, 100), new Vector3(0, 0, 1));
		camera.update();
		MeleeUIMinimapPanel.frameView(this.minimap, camera, target, new Vector2(), new float[6]);
		assertEquals(1000, (float) TestObjects.get(this.minimap, "cameraHalfWidth"), 2);
		assertEquals(450, (float) TestObjects.get(this.minimap, "cameraHalfHeight"), 2);
	}
}
