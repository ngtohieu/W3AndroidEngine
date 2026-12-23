package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

class GameCameraManagerSettledTest {
	private Field currentField;
	private Object savedOptions;

	@BeforeEach
	void useDefaultOptions() throws Exception {
		this.currentField = GameOptions.class.getDeclaredField("current");
		this.currentField.setAccessible(true);
		this.savedOptions = this.currentField.get(null);
		final Constructor<GameOptions> constructor = GameOptions.class.getDeclaredConstructor();
		constructor.setAccessible(true);
		this.currentField.set(null, constructor.newInstance());
	}

	@AfterEach
	void restoreOptions() throws Exception {
		this.currentField.set(null, this.savedOptions);
	}

	private static GameCameraManager manager() {
		final CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		final GameCameraManager manager = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		manager.target = new com.badlogic.gdx.math.Vector3();
		manager.position = new com.badlogic.gdx.math.Vector3();
		// the first advance puts the camera at its preset
		manager.frameTime(0.016f, true);
		return manager;
	}

	@Test
	void aCameraAtItsPresetIsSettled() {
		assertTrue(manager().isSettled());
	}

	@Test
	void theShownTargetStaysOnTheGameCamerasWhileAUnitGivesThePicture() {
		final GameCameraManager manager = manager();
		manager.camera = new Camera();
		TestObjects.set(manager, "worldUp", new Vector3(0, 0, 1));
		final Vector3 eye = new Vector3(100, -900, 1300);
		final Vector3 target = new Vector3(100, 200, 30);
		final Class<?>[] types = { Vector3.class, Vector3.class };
		TestObjects.call(manager, "placeCamera", types, eye, target);
		assertEquals(target, manager.getShownTarget());
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "frameMode", true);
		TestObjects.set(unit, "location", new float[3]);
		manager.setOrientController(unit, 0, 0);
		TestObjects.call(manager, "placeCamera", types, eye, target);
		assertEquals(target, manager.getShownTarget());
	}

	@Test
	void aPanIsUnderWayUntilTheCameraReachesThePoint() {
		final GameCameraManager manager = manager();
		manager.panTo(3000, 0);
		assertFalse(manager.isSettled());
		manager.frameTime(0.5f, true);
		assertFalse(manager.isSettled(), "1500 of 3000 units");
		manager.frameTime(0.6f, true);
		assertTrue(manager.isSettled());
	}

	@Test
	void aFieldMovingAtTheCameraRatesIsUnderWayUntilItArrives() {
		final GameCameraManager manager = manager();
		manager.setField(com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField.TARGET_DISTANCE,
				3000, 2);
		manager.frameTime(0.016f, true);
		assertFalse(manager.isSettled());
		for (int i = 0; i < 200; i++) {
			manager.frameTime(0.016f, true);
		}
		assertTrue(manager.isSettled());
	}
}
