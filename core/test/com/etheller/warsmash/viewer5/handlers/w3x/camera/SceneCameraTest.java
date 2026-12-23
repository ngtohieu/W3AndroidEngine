package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The camera of a map's scenes: moves one after another and several at once, of no time, of a long time, in a pause. */
class SceneCameraTest {
	private static final int STEPS_A_SECOND = 20;

	private Field currentField;
	private Object savedOptions;
	private int tick;
	private GameCameraManager camera;

	@BeforeEach
	void makeCamera() throws Exception {
		this.currentField = GameOptions.class.getDeclaredField("current");
		this.currentField.setAccessible(true);
		this.savedOptions = this.currentField.get(null);
		final Constructor<GameOptions> constructor = GameOptions.class.getDeclaredConstructor();
		constructor.setAccessible(true);
		this.currentField.set(null, constructor.newInstance());
		this.camera = newCamera();
	}

	@AfterEach
	void restoreOptions() throws Exception {
		this.currentField.set(null, this.savedOptions);
	}

	private GameCameraManager newCamera() {
		this.tick = 0;
		final CameraPreset preset = new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0);
		final GameCameraManager made = new GameCameraManager(new CameraPreset[] { preset },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		made.target = new Vector3();
		made.position = new Vector3();
		made.setStepClock(() -> this.tick, (x, y) -> 0);
		play(made, 1);
		return made;
	}

	private void play(final GameCameraManager played, final int steps) {
		for (int i = 0; i < steps; i++) {
			this.tick++;
			played.syncToGameStep();
		}
	}

	private void seconds(final float seconds) {
		play(this.camera, Math.round(seconds * STEPS_A_SECOND));
	}

	private float rotation() {
		return (float) Math.toDegrees(this.camera.getField(CCameraField.ROTATION));
	}

	private void assertRotation(final float degrees, final String when) {
		final float off = Math.abs(rotation() - degrees) % 360;
		assertEquals(0, Math.min(off, 360 - off), 0.5f, when + ": " + rotation());
	}

	@Test
	void aTurnToAnAnglePastAFullCircleTakesItsTime() {
		this.camera.setField(CCameraField.ROTATION, 540, 3);
		seconds(1);
		assertRotation(120, "a third of the way");
		seconds(1);
		assertRotation(150, "two thirds of the way");
		seconds(1.1f);
		assertRotation(180, "there");
	}

	@Test
	void aTurnGoesOnFromAnAngleOnItsWayTheOtherWayRound() {
		this.camera.setField(CCameraField.ROTATION, 280, 4);
		seconds(3.5f);
		assertRotation(301.25f, "turning back past 0");
		this.camera.setField(CCameraField.ROTATION, 200, 0);
		this.camera.setField(CCameraField.ROTATION, 90, 0);
		this.camera.setField(CCameraField.ROTATION, 300, 3);
		seconds(2);
		assertRotation(350, "backwards");
		this.camera.setField(CCameraField.ROTATION, 180, 10);
		seconds(8);
		assertRotation(214, "still backwards");
		this.camera.setField(CCameraField.ROTATION, 304, 3);
		seconds(1);
		assertRotation(244, "forwards again");
	}

	@Test
	void aResetWithATimeBelowZeroBringsTheGameCameraBackAtOnce() {
		this.camera.setField(CCameraField.TARGET_DISTANCE, 900, 0);
		this.camera.setField(CCameraField.ROTATION, 45, 0);
		this.camera.resetToGameCamera(-1);
		seconds(5);
		assertEquals(1650, this.camera.getField(CCameraField.TARGET_DISTANCE), 0.01f);
		assertRotation(90, "after the reset");
		assertTrue(this.camera.isSettled());
	}

	@Test
	void aPanEndsAtBoundsSetWhileItRuns() {
		this.camera.setCameraBounds(new Rectangle(-4000, -4000, 8000, 8000));
		this.camera.panToTimed(2000, 1000, 2);
		seconds(1);
		this.camera.setCameraBounds(new Rectangle(-1200, -1200, 2400, 2400));
		seconds(2);
		assertEquals(1200, this.camera.target.x, 0.01f);
		assertTrue(this.camera.isSettled(), "arrived");
		this.camera.setCameraBounds(new Rectangle(-4000, -4000, 8000, 8000));
		seconds(2);
		assertEquals(1200, this.camera.target.x, 0.01f, "no pan is left to go on");
	}

	private interface Order {
		void give(GameCameraManager to);
	}

	/** Orders of a script for given steps, several in one step now and then. */
	private static List<List<Order>> randomScene(final Random random, final RenderUnit unit, final int steps) {
		final float[] times = { 0, 0, 0.01f, 0.05f, 0.7f, 2, 5, 600 };
		final List<List<Order>> scene = new ArrayList<>();
		for (int step = 0; step < steps; step++) {
			final List<Order> orders = new ArrayList<>();
			for (int n = random.nextInt(12) == 0 ? 1 + random.nextInt(3) : 0; n > 0; n--) {
				final float time = times[random.nextInt(times.length)];
				final float x = random.nextInt(8000) - 4000;
				final float y = random.nextInt(8000) - 4000;
				final float angle = random.nextInt(1400) - 500;
				final CCameraField field = CCameraField.VALUES[random.nextInt(CCameraField.VALUES.length)];
				switch (random.nextInt(14)) {
				case 0:
					orders.add(to -> to.panToTimed(x, y, time));
					break;
				case 1:
					orders.add(to -> to.panTo(x, y));
					break;
				case 2:
					orders.add(to -> to.setField(field, angle, time));
					break;
				case 3:
					orders.add(to -> to.adjustField(field, angle, time));
					break;
				case 4:
				case 5: {
					final CustomCameraSetup setup = new CustomCameraSetup(Math.abs(angle), 50, Math.abs(y / 10), 0,
							Math.abs(x), 6000, 100, 50);
					setup.setDestPositionX(x);
					setup.setDestPositionY(y);
					orders.add(to -> to.applyCameraSetupForceDuration(setup, true, time));
					break;
				}
				case 6: {
					final CustomCameraSetup setup = new CustomCameraSetup(310, 60, Math.abs(angle), 0, 1000, 6000, 100, 0);
					orders.add(to -> to.applyCameraSetup(setup, false, false));
					break;
				}
				case 7:
					orders.add(to -> to.resetToGameCamera(time));
					break;
				case 8:
					orders.add(GameCameraManager::stopPan);
					break;
				case 9:
					orders.add(to -> to.setRotateMode(x, y, angle, time));
					break;
				case 10:
					orders.add(to -> to.setTargetController(unit, x / 10, y / 10, angle > 0));
					break;
				case 11:
					orders.add(to -> to.setCameraBounds(new Rectangle(-3000, -3000, 6000 - Math.abs(x), 6000 - Math.abs(y))));
					break;
				case 12:
					orders.add(to -> to.setSourceNoise(Math.abs(x) / 100, Math.abs(y), angle > 0));
					break;
				default:
					orders.add(to -> to.setOrientController(angle > 0 ? unit : null, x / 10, y / 10));
					break;
				}
			}
			scene.add(orders);
		}
		return scene;
	}

	private static final CCameraField[] READ = { CCameraField.TARGET_DISTANCE, CCameraField.ANGLE_OF_ATTACK,
			CCameraField.ROTATION, CCameraField.FIELD_OF_VIEW, CCameraField.ZOFFSET, CCameraField.ROLL };

	private static void read(final GameCameraManager from, final List<Float> to) {
		to.add(from.getNoisyTargetX());
		to.add(from.getNoisyTargetY());
		to.add(from.getNoisyTargetZ());
		to.add(from.getEyeX());
		to.add(from.getEyeY());
		to.add(from.getEyeZ());
		for (final CCameraField field : READ) {
			to.add(from.getField(field));
		}
	}

	/** What the scripts read at every step of the scene, with the frames of the given rate between the steps. */
	private List<Float> pathOf(final List<List<Order>> scene, final double framesAStep) {
		final GameCameraManager made = newCamera();
		TestObjects.set(made, "camera", new com.etheller.warsmash.viewer5.Camera());
		TestObjects.set(made, "worldUp", new Vector3(0, 0, 1));
		made.resize(new Rectangle(0, 0, 1600, 900));
		final List<Float> path = new ArrayList<>();
		double frames = 0;
		for (final List<Order> orders : scene) {
			this.tick++;
			for (final Order order : orders) {
				made.runAtSimulationStep(() -> order.give(made));
			}
			read(made, path);
			for (frames += framesAStep; frames >= 1; frames--) {
				made.frameTime((float) (0.05 / framesAStep), false);
				made.updateCamera();
			}
		}
		return path;
	}

	@Test
	void thePathIsTheSameAtAnyFrameRateAndSpeedAndStaysAPlace() {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "frameMode", true);
		TestObjects.set(unit, "location", new float[] { 700, -300, 0 });
		for (int seed = 0; seed < 60; seed++) {
			final List<List<Order>> scene = randomScene(new Random(seed), unit, 600);
			final List<Float> path = pathOf(scene, 1);
			for (final float value : path) {
				assertTrue(Math.abs(value) < 100000, "seed " + seed + ": " + value);
			}
			// 60 and 144 frames a second, and 60 at three times and at half the speed
			for (final double framesAStep : new double[] { 3, 7.2, 1, 6 }) {
				assertEquals(path, pathOf(scene, framesAStep), "seed " + seed);
			}
			assertFalse(path.contains(Float.NaN));
		}
	}
}
