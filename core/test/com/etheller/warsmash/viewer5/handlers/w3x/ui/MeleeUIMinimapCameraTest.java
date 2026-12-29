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
		// The upper corners of the framed part see furthest to the sides; it is seen from 1368 above the target.
		final double half = Math.atan(0.95 * Math.tan(Math.toRadians(25)));
		final double up = Math.toRadians(56) - half;
		final double low = Math.toRadians(56) + half;
		final double height = 1650 * Math.sin(Math.toRadians(56));
		assertEquals((height / Math.tan(up)) - (height / Math.tan(low)), (frame.height + (1.5 * 0.25)) * SCALE, 5);
		final double farSide = (height / Math.sin(up)) * Math.cos(half) * Math.tan(half)
				* (1600.0 / 1200);
		assertEquals(2 * farSide, (frame.width + (1.5 * 0.5)) * SCALE, 5);
	}

	/** The picture between the top bar and the console at 1280x720, on a map of 16352 x 11776. */
	private static Rectangle at720(final double distance, final float down, final float fieldOfView, final float below,
			final float targetY) {
		return on(1280, 720, distance, down, fieldOfView, below, targetY);
	}

	private static Rectangle on(final int screenWidth, final int screenHeight, final double distance, final float down,
			final float fieldOfView, final float below, final float targetY) {
		final float unit = screenHeight / 1200f;
		final Rectangle area = new Rectangle(18.75f * unit, 13.75f * unit, 278.75f * unit, 276.25f * unit);
		final MeleeUIMinimap map = new MeleeUIMinimap(area, new Rectangle(-8192, -5888, 16352, 11776), null,
				new Texture[0], new Texture[6]);
		TestObjects.set(map, "lineTexture", TestObjects.allocate(Texture.class));
		map.setScreenPixel(1, 1);
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, below == 0 ? 134 : 0, screenWidth, (int) (0.815f * screenHeight) + below),
				below);
		camera.perspective(2 * (float) Math.atan(Math.tan(Math.toRadians(fieldOfView / 4)) * (586.8 / 550.8)),
				camera.getAspect(), 100, 5000);
		final Vector3 target = new Vector3(0, targetY, 0);
		final double angle = Math.toRadians(down);
		camera.moveToAndFace(new Vector3(0, (float) (targetY - (distance * Math.cos(angle))),
				(float) (distance * Math.sin(angle))), target, new Vector3(0, down == 90 ? 1 : 0, down == 90 ? 0 : 1));
		camera.update();
		MeleeUIMinimapPanel.frameView(map, camera, target, new Vector2(), new float[6]);
		final Lines batch = TestObjects.allocate(Lines.class);
		batch.made = new ArrayList<>();
		TestObjects.call(map, "drawCameraFrame", new Class<?>[] { SpriteBatch.class }, batch);
		final Rectangle all = new Rectangle(batch.made.get(0));
		batch.made.forEach(all::merge);
		assertEquals(map.toMinimapY(targetY), all.y + (all.height / 2), 0.01f);
		return all;
	}

	@Test
	void theFrameIsAsLargeAsTheOriginals() {
		// distance, angle down, field of view, width and height measured on 1.29
		final float[][] measured = { { 1000, 56, 70, 16, 7 }, { 1650, 56, 70, 28, 12 }, { 2500, 56, 70, 44, 18 },
				{ 3000, 56, 70, 54, 23 }, { 1000, 90, 70, 12, 5 }, { 1650, 90, 70, 22, 9 }, { 2500, 90, 70, 34, 14 },
				{ 1650, 30, 70, 50, 29 }, { 1650, 56, 40, 14, 7 } };
		for (final float[] picture : measured) {
			for (final float below : new float[] { 0, 134 }) {
				final Rectangle frame = at720(picture[0], picture[1], picture[2], below, 0);
				final String which = picture[0] + " " + picture[1] + " " + picture[2] + ": " + frame;
				assertEquals(picture[3], frame.width, 2, which);
				assertEquals(picture[4], frame.height, 2, which);
			}
		}
	}

	@Test
	void onANarrowerScreenTheFrameIsNarrower() {
		// Measured on 1.29 at 1024x768.
		final Rectangle usual = on(1024, 768, 1650, 56, 70, 0, 0);
		assertEquals(23, usual.width, 1.5f, usual.toString());
		assertEquals(13, usual.height, 1.5f, usual.toString());
		final Rectangle flat = on(1024, 768, 1650, 30, 70, 0, 0);
		assertEquals(40, flat.width, 1.5f, flat.toString());
		assertEquals(30, flat.height, 1.5f, flat.toString());
	}

	@Test
	void theFrameStandsOnTheTargetWhereverItIsOnTheMap() {
		for (final float y : new float[] { 4096, 0, -4000 }) {
			at720(1650, 56, 70, 0, y);
		}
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
		// Level view: the lower edges meet the ground 105 ahead, the upper ones end 1000 ahead and 950 to the side.
		camera.moveToAndFace(new Vector3(8000, 7000, 100), new Vector3(8000, 8000, 100), new Vector3(0, 0, 1));
		camera.update();
		MeleeUIMinimapPanel.frameView(this.minimap, camera, target, new Vector2(), new float[6]);
		assertEquals(950, (float) TestObjects.get(this.minimap, "cameraHalfWidth"), 2);
		assertEquals(447.4f, (float) TestObjects.get(this.minimap, "cameraHalfHeight"), 2);
	}
}
