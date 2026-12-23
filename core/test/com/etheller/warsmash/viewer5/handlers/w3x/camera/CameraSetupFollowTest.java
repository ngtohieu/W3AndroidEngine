package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

class CameraSetupFollowTest {
	private static final float UNIT_X = 700;
	private static final float UNIT_Y = -300;
	private static final float SETUP_X = 2000;
	private static final float SETUP_Y = 1000;

	private Field currentField;
	private Object savedOptions;
	private RenderUnit unit;
	private GameCameraManager manager;

	@BeforeEach
	void followAUnit() throws Exception {
		this.currentField = GameOptions.class.getDeclaredField("current");
		this.currentField.setAccessible(true);
		this.savedOptions = this.currentField.get(null);
		final Constructor<GameOptions> constructor = GameOptions.class.getDeclaredConstructor();
		constructor.setAccessible(true);
		this.currentField.set(null, constructor.newInstance());

		this.unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(this.unit, "frameMode", true);
		TestObjects.set(this.unit, "location", new float[] { UNIT_X, UNIT_Y, 0 });

		final CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		this.manager = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		this.manager.target = new Vector3();
		this.manager.position = new Vector3();
		this.manager.setTargetController(this.unit, 0, 0, false);
		this.manager.frameTime(0.016f, true);
		assertCameraAt(UNIT_X, UNIT_Y);
	}

	@AfterEach
	void restoreOptions() throws Exception {
		this.currentField.set(null, this.savedOptions);
	}

	private static CustomCameraSetup setup() {
		final CustomCameraSetup setup = new CustomCameraSetup(304, 70, 90, 0, 1650, 5000, 100, 0);
		setup.setDestPositionX(SETUP_X);
		setup.setDestPositionY(SETUP_Y);
		return setup;
	}

	private void assertCameraAt(final float x, final float y) {
		assertEquals(x, this.manager.target.x, 0.01f);
		assertEquals(y, this.manager.target.y, 0.01f);
	}

	private void assertStaysAtTheSetup() {
		assertNull(this.manager.getTargetControllerUnit());
		this.manager.frameTime(2, true);
		assertCameraAt(SETUP_X, SETUP_Y);
	}

	private void assertStillFollows() {
		assertSame(this.unit, this.manager.getTargetControllerUnit());
		this.manager.frameTime(2, true);
		assertCameraAt(UNIT_X, UNIT_Y);
	}

	@Test
	void aSetupThatPlacesTheCameraEndsTheFollow() {
		this.manager.applyCameraSetup(setup(), true, false);
		assertCameraAt(SETUP_X, SETUP_Y);
		assertStaysAtTheSetup();
	}

	@Test
	void aSetupThatPansTheCameraEndsTheFollow() {
		this.manager.applyCameraSetup(setup(), true, true);
		assertStaysAtTheSetup();
	}

	@Test
	void aSetupForcedAtOnceEndsTheFollow() {
		this.manager.applyCameraSetupForceDuration(setup(), true, 0);
		assertCameraAt(SETUP_X, SETUP_Y);
		assertStaysAtTheSetup();
	}

	@Test
	void aSetupForcedOverATimeEndsTheFollow() {
		this.manager.applyCameraSetupForceDuration(setup(), true, 1);
		assertStaysAtTheSetup();
	}

	@Test
	void aSetupWithoutThePanKeepsTheFollow() {
		this.manager.applyCameraSetup(setup(), false, false);
		assertStillFollows();
		this.manager.applyCameraSetup(setup(), false, true);
		assertStillFollows();
		this.manager.applyCameraSetupForceDuration(setup(), false, 0);
		assertStillFollows();
		this.manager.applyCameraSetupForceDuration(setup(), false, 1);
		assertStillFollows();
	}

	@Test
	void theRotateModeKeepsTheFollow() {
		this.manager.setRotateMode(0, 0, 1, 1);
		assertStillFollows();
	}
}
