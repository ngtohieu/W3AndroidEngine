package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;

/** A camera taken from a saved game goes on step by step like the one of the game that was not saved. */
class SavedCameraTest {
	private int tick;

	private GameCameraManager manager() {
		final CameraPreset near = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		final CameraPreset far = new CameraPreset(310, 70, 90, 90, 90, 2400, 5000, 100, 0, 0, 0);
		final GameCameraManager manager = new GameCameraManager(new CameraPreset[] { near, far },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		manager.target = new Vector3();
		manager.position = new Vector3();
		manager.setStepClock(() -> this.tick, (x, y) -> x * 0.1f);
		return manager;
	}

	private static String rows(final GameCameraManager manager) {
		final StringBuilder row = new StringBuilder();
		for (final CCameraField field : CCameraField.VALUES) {
			row.append(field).append('=').append(manager.getField(field)).append(' ');
		}
		return row.append(manager.getNoisyTargetX()).append(' ').append(manager.getNoisyTargetY()).append(' ')
				.append(manager.getNoisyTargetZ()).append(' ').append(manager.getEyeX()).append(' ')
				.append(manager.getEyeY()).append(' ').append(manager.getEyeZ()).append(' ')
				.append(manager.isSettled()).toString();
	}

	private void goesOnTheSame(final RenderUnit unit, final Consumer<GameCameraManager> script) {
		this.tick = 0;
		final GameCameraManager whole = manager();
		this.tick = 5;
		script.accept(whole);
		this.tick = 15;
		final SavedCamera saved = whole.capture();
		this.tick = 0;
		final GameCameraManager loaded = manager();
		this.tick = 15;
		loaded.restore(saved, handle -> unit, file -> null);
		for (this.tick = 15; this.tick < 200; this.tick++) {
			if (unit != null) {
				((float[]) TestObjects.get(unit, "location"))[0] += 3;
			}
			assertEquals(rows(whole), rows(loaded), "step " + this.tick);
		}
	}

	@Test
	void aTimedPanGoesOn() {
		goesOnTheSame(null, camera -> camera.panToTimed(3000, -700, 4));
	}

	@Test
	void fieldsGoOnMovingToTheirValues() {
		goesOnTheSame(null, camera -> {
			camera.setField(CCameraField.TARGET_DISTANCE, 3000, 3);
			camera.setField(CCameraField.ROTATION, 200, 5);
			camera.setField(CCameraField.ZOFFSET, 400, 2);
		});
	}

	@Test
	void aSetupAppliedOverATimeArrives() {
		goesOnTheSame(null, camera -> {
			final CustomCameraSetup setup = new CustomCameraSetup(320, 60, 45, 10, 2500, 4000, 100, 50);
			setup.setDestPositionX(900);
			setup.setDestPositionY(1200);
			camera.applyCameraSetupForceDuration(setup, true, 6);
		});
	}

	@Test
	void theShakeGoesOn() {
		goesOnTheSame(null, camera -> {
			camera.setSourceNoise(20, 500, false);
			camera.setTargetNoise(5, 90, true);
		});
	}

	@Test
	void theCameraKeepsFollowingItsUnit() {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		final CUnit simulationUnit = TestObjects.allocate(CUnit.class);
		TestObjects.set(simulationUnit, "handleId", 77);
		TestObjects.set(unit, "simulationUnit", simulationUnit);
		TestObjects.set(unit, "frameMode", true);
		TestObjects.set(unit, "location", new float[3]);
		goesOnTheSame(unit, camera -> camera.setTargetController(unit, 10, 20, false));
	}

	@Test
	void theZoomTheQuickPlaceAndTheHeldFieldsAreKept() {
		final GameCameraManager whole = manager();
		whole.scrolled(-1);
		whole.setQuickPosition(500, 600);
		whole.setFieldControlledByInput(CCameraField.ROTATION, false);
		this.tick = 100;
		final SavedCamera saved = whole.capture();
		final GameCameraManager loaded = manager();
		loaded.restore(saved, handle -> null, file -> null);
		this.tick = 150;
		assertEquals(rows(whole), rows(loaded));
		assertEquals(2400f, loaded.getField(CCameraField.TARGET_DISTANCE));
		assertFalse(loaded.isFieldControlledByInput(CCameraField.ROTATION));
		assertTrue(loaded.jumpToQuickPosition());
		assertEquals(500f, loaded.target.x);
	}

	@Test
	void theKeyGoesBackThroughTheSamePlaces() {
		final GameCameraManager whole = manager();
		for (int i = 1; i <= QuickPositions.SIZE + 3; i++) {
			whole.setQuickPosition(i * 100, i * 10);
		}
		final GameCameraManager loaded = manager();
		loaded.restore(whole.capture(), handle -> null, file -> null);
		for (int i = 0; i < QuickPositions.SIZE + 2; i++) {
			assertTrue(whole.jumpToQuickPosition());
			assertTrue(loaded.jumpToQuickPosition());
			assertEquals(whole.target, loaded.target, "press " + i);
		}
	}
}
