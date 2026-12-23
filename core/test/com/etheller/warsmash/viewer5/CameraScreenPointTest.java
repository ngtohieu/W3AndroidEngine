package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;

class CameraScreenPointTest {
	private static final int WINDOW_HEIGHT = 700;

	private Graphics savedGraphics;

	@BeforeEach
	void openWindow() {
		this.savedGraphics = Gdx.graphics;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(CameraScreenPointTest.class.getClassLoader(),
				new Class<?>[] { Graphics.class }, (proxy, method, args) -> {
					if (method.getName().equals("getHeight")) {
						return WINDOW_HEIGHT;
					}
					throw new UnsupportedOperationException(method.getName());
				});
	}

	@AfterEach
	void closeWindow() {
		Gdx.graphics = this.savedGraphics;
	}

	private static Camera camera(final Rectangle viewport) {
		final Camera camera = new Camera();
		camera.viewport(viewport);
		camera.ortho(-400, 400, -300, 300, -1000, 1000);
		camera.update();
		return camera;
	}

	private static void assertScreenPoint(final float x, final float y, final Camera camera, final Vector3 world) {
		final Vector2 screen = camera.worldToScreen(new Vector2(), world);
		assertEquals(x, screen.x, 0f);
		assertEquals(y, screen.y, 0f);
	}

	@Test
	void aViewBesideASideBarStartsAtItsLeftEdge() {
		final Camera camera = camera(new Rectangle(100, 40, 800, 600));
		assertScreenPoint(500, 360, camera, new Vector3(0, 0, 0));
		assertScreenPoint(100, 660, camera, new Vector3(-400, -300, 0));
		assertScreenPoint(900, 60, camera, new Vector3(400, 300, 0));
	}

	@Test
	void aViewAtTheLeftOfTheWindowKeepsItsPoints() {
		final Camera camera = camera(new Rectangle(0, 40, 800, 600));
		assertScreenPoint(400, 360, camera, new Vector3(0, 0, 0));
		assertScreenPoint(0, 660, camera, new Vector3(-400, -300, 0));
	}

	@Test
	void theRayThroughAScreenPointMeetsThePointItCameFrom() {
		final Camera camera = camera(new Rectangle(100, 40, 800, 600));
		final Vector2 screen = camera.worldToScreen(new Vector2(), new Vector3(120, -75, 0));
		// The ray takes y from the bottom of the window.
		final float[] ray = camera.screenToWorldRay(new float[6], screen.set(screen.x, WINDOW_HEIGHT - screen.y));
		assertEquals(120, ray[0], 0.01f);
		assertEquals(-75, ray[1], 0.01f);
	}

	@Test
	void aGameCameraFindsAMapPointAgainWhereverItsViewBegins() {
		for (final Rectangle viewport : new Rectangle[] { new Rectangle(0, 0, 933, 700), new Rectangle(233, 0, 933, 700),
				new Rectangle(0, 87, 933, 525), new Rectangle(140, 60, 800, 600), new Rectangle(35, 150, 800, 450) }) {
			final Camera camera = new Camera();
			camera.viewport(viewport);
			camera.perspective((float) Math.toRadians(44), viewport.width / viewport.height, 16, 10000);
			camera.moveToAndFace(new Vector3(500, -1100, 1600), new Vector3(500, 200, 0), new Vector3(0, 0, 1));
			camera.update();
			for (final Vector3 world : new Vector3[] { new Vector3(500, 200, 0), new Vector3(-150, 520, 0),
					new Vector3(1000, -120, 0) }) {
				final Vector2 screen = camera.worldToScreen(new Vector2(), world);
				final float fromBottom = WINDOW_HEIGHT - screen.y;
				assertTrue(viewport.contains(screen.x, fromBottom), viewport + " shows " + world);
				final float[] ray = camera.screenToWorldRay(new float[6], screen.set(screen.x, fromBottom));
				final float along = ray[2] / (ray[2] - ray[5]);
				// a screen point is a whole pixel, which is up to four units of the ground here
				assertEquals(world.x, ray[0] + (along * (ray[3] - ray[0])), 4f, viewport + " at " + world);
				assertEquals(world.y, ray[1] + (along * (ray[4] - ray[1])), 4f, viewport + " at " + world);
			}
		}
	}
}
