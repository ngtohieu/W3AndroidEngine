package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The smoothing factor a script gives the game camera. */
class CameraSmoothingFactorTest {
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

	private static <T extends CameraManager> T placed(final T manager, final float width, final float height) {
		manager.camera = new Camera();
		manager.target = new Vector3();
		manager.position = new Vector3();
		manager.worldUp = new Vector3(0, 0, 1);
		manager.quatHeap = new com.badlogic.gdx.math.Quaternion();
		manager.quatHeap2 = new com.badlogic.gdx.math.Quaternion();
		manager.camera.viewport(new Rectangle(0, 0, width, height));
		return manager;
	}

	private static GameCameraManager gameCamera(final float width, final float height) {
		final CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		final GameCameraManager manager = placed(new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1)), width, height);
		manager.setStepClock(() -> 0, (x, y) -> 0);
		// the first advance puts the camera at its preset
		manager.frameTime(0.016f, true);
		return manager;
	}

	@Test
	void theSmoothingFactorIsKeptBetweenZeroAndTen() {
		final GameCameraManager manager = gameCamera(1024, 768);
		final float[][] setAndKept = { { -1, 0 }, { 0, 0 }, { 2.5f, 2.5f }, { 10, 10 }, { 60, 10 } };
		for (final float[] pair : setAndKept) {
			manager.setSmoothingFactor(pair[0]);
			assertEquals(pair[1], (float) TestObjects.get(manager, "smoothingFactor"), "set to " + pair[0]);
		}
	}
}
