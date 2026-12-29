package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;

class GameCameraManagerStraightDownTest {
	/** Where a point north of the target and one east of it come out in the view of a camera at rotation 90. */
	private static void assertNorthUpEastRight(final float angleOfAttack) {
		final CameraPreset preset = new CameraPreset(angleOfAttack, 70, 90, 90, 90, 1990, 5500, 100, 0, 0, 0);
		final GameCameraManager manager = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		manager.camera = new Camera();
		TestObjects.set(manager, "worldUp", new Vector3(0, 0, 1));
		manager.verticalAngle = (float) Math.toRadians(angleOfAttack - 270);
		final Vector3 target = new Vector3(0, 0, 0);
		final Vector3 eye = new Vector3(0, (float) (-1990 * Math.sin(manager.verticalAngle)),
				(float) (1990 * Math.cos(manager.verticalAngle)));
		final Class<?>[] types = { Vector3.class, Vector3.class };
		TestObjects.call(manager, "placeCameraView", types, eye, target);
		final Vector3 up = new Vector3(0, 1, 0).mul(new com.badlogic.gdx.math.Quaternion(manager.camera.rotation)
				.conjugate());
		final Vector3 right = new Vector3(1, 0, 0).mul(new com.badlogic.gdx.math.Quaternion(manager.camera.rotation)
				.conjugate());
		assertTrue(up.y > 0.5f, "top of the picture at " + angleOfAttack + " goes north: " + up);
		assertTrue(right.x > 0.99f, "right of the picture at " + angleOfAttack + " goes east: " + right);
	}

	/** SetCinematicCamera: the view of a model's camera, whatever angle the game camera under it was given. */
	private static void assertModelCameraUpright(final float angleOfAttack, final float roll) {
		final CameraPreset preset = new CameraPreset(angleOfAttack, 70, 90, 90, 90, 1990, 5500, 100, 0, 0, 0);
		final GameCameraManager manager = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		manager.camera = new Camera();
		TestObjects.set(manager, "worldUp", new Vector3(0, 0, 1));
		manager.verticalAngle = (float) Math.toRadians(angleOfAttack - 270);
		TestObjects.set(manager, "cinematicCamera",
				TestObjects.allocate(com.etheller.warsmash.viewer5.handlers.mdx.Camera.class));
		TestObjects.set(manager, "cinematicRoll", roll);
		final Class<?>[] types = { Vector3.class, Vector3.class };
		TestObjects.call(manager, "placeCameraView", types, new Vector3(0, -1000, 300), new Vector3(0, 0, 0));
		final Vector3 up = new Vector3(0, 0, 1).mul(manager.camera.rotation);
		assertTrue(up.y > 0.9f, "top of the picture over a game camera at " + angleOfAttack + " goes up: " + up);
	}

	@Test
	void aModelsCameraIsNotTurnedByTheAngleOfTheGameCamera() {
		assertModelCameraUpright(304, 0);
		assertModelCameraUpright(270, 0);
		assertModelCameraUpright(250, 0);
		assertModelCameraUpright(250, 0.01f);
	}

	@Test
	void theGameAngleKeepsNorthUp() {
		assertNorthUpEastRight(304);
	}

	@Test
	void anAngleJustPastStraightDownDoesNotTurnThePictureOver() {
		assertNorthUpEastRight(269.6f);
	}

	@Test
	void straightDownThePictureTurnsWithTheRotateMode() {
		final CameraPreset preset = new CameraPreset(270, 70, 90, 90, 90, 1990, 5500, 100, 0, 0, 0);
		final GameCameraManager manager = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		manager.camera = new Camera();
		TestObjects.set(manager, "worldUp", new Vector3(0, 0, 1));
		manager.verticalAngle = 0;
		TestObjects.set(manager, "rotateModeActive", true);
		TestObjects.set(manager, "rotateTo", (float) (Math.PI / 2));
		final Class<?>[] types = { Vector3.class, Vector3.class };
		TestObjects.call(manager, "placeCamera", types, new Vector3(0, 0, 1990), new Vector3(0, 0, 0));
		// a quarter turn to the left: what was up in the picture was north and is west now
		final Vector3 up = new Vector3(-1, 0, 0).mul(manager.camera.rotation);
		assertTrue(up.y > 0.99f, "top of the turned picture goes west: " + up);
	}

	@Test
	void straightDownKeepsTheHeadingUp() {
		assertNorthUpEastRight(270);
	}
}
