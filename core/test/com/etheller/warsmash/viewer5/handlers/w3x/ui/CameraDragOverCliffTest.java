package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.SmoothedGroundHeight;

/** The height of the camera, frame by frame, while two fingers or the middle button pull it over a cliff. */
class CameraDragOverCliffTest {
	private static final int WIDTH = 2400;
	private static final int HEIGHT = 1080;
	/** Far from the middle of the map, where a float is at its coarsest. */
	private static final float START = 14000;
	private static final int STEPS_A_SECOND = 20;
	/** The cliff rises over the one tile from here on. */
	private static final float CLIFF = 14592;

	private Object optionsBefore;
	private MeleeUI ui;
	private MeleeUIInput input;
	private GameCameraManager manager;
	private Camera camera;
	private float cliffHeight;
	private int tick;

	@BeforeEach
	void keepOptions() {
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		TestObjects.set(options, "values", new HashMap<>());
		this.optionsBefore = TestObjects.get(options, "current");
		TestObjects.set(options, "current", options);
	}

	@AfterEach
	void restoreOptions() {
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", this.optionsBefore);
	}

	private float ground(final float x, final float y) {
		return Math.max(0, Math.min(1, (y - CLIFF) / 128)) * this.cliffHeight;
	}

	private void start(final float cliff) {
		this.cliffHeight = cliff;
		this.tick = 0;
		this.camera = new Camera();
		this.camera.viewport(new Rectangle(0, 0, WIDTH, HEIGHT));
		this.manager = new GameCameraManager(
				new CameraPreset[] { new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0) },
				new CameraRates(100, 100, 100, 1000, 1, 1));
		this.manager.camera = this.camera;
		TestObjects.set(this.manager, "worldUp", new Vector3(0, 0, 1));
		TestObjects.set(this.manager, "position", new Vector3());
		this.manager.target = new Vector3(0, START, 0);
		this.manager.setStepClock(() -> this.tick, new SmoothedGroundHeight(this::ground));

		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "camera", this.camera);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "worldScene", scene);
		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", viewer);
		TestObjects.set(this.ui, "cameraManager", this.manager);
		TestObjects.set(this.ui, "scoreScreen", TestObjects.allocate(MeleeScoreScreen.class));
		TestObjects.set(this.ui, "uiViewport", new ExtendViewport(1600, 1200) {
			@Override
			public Vector2 unproject(final Vector2 screenCoords) {
				return screenCoords;
			}
		});
		TestObjects.set(this.ui, "lastMouseDragStart", new Vector3());
		TestObjects.set(this.ui, "lastMouseDragCameraTargetStart", new Vector3());
		TestObjects.set(this.ui, "lastMouseClickLocation", new Vector3());
		TestObjects.set(this.ui, "userControlEnabled", true);
		this.input = new MeleeUIInput(this.ui);
		this.manager.updateCamera();
		this.camera.update();
	}

	private void press(final int y) {
		this.ui.war3MapViewer.getClickLocationOnZPlane(this.ui.lastMouseDragStart, WIDTH / 2, y, 0);
		this.ui.lastMouseDragCameraTargetStart.set(this.manager.target);
		this.input.holdCamera();
		this.ui.allowDrag = true;
		this.ui.draggingMouseButton = Input.Buttons.MIDDLE;
	}

	/** A frame of the interface: the fingers of the time since the last one, then the camera. */
	private float[] frame(final int number, final int rate, final float y) {
		if (!Float.isNaN(y)) {
			this.input.touchDragged(WIDTH / 2, 0, Math.round(y), 0);
		}
		this.tick = (int) (((long) number * STEPS_A_SECOND) / rate);
		this.manager.frameTime(1f / rate, false);
		this.manager.updateCamera();
		this.camera.update();
		this.ui.lastMouseDragCameraTargetStart.set(this.manager.target);
		return new float[] { this.manager.getShownTarget().y, this.manager.getShownTarget().z };
	}

	/** @return the farthest the camera goes back in height, and on the ground */
	private float[] drag(final float cliff, final int from, final float pixelsASecond, final int rate, final int scroll) {
		start(cliff);
		TestObjects.set(GameOptions.get(),
				"values", new HashMap<>(java.util.Map.of("mouseScroll", (Object) scroll)));
		press(from);
		final float[] back = new float[2];
		float lastY = this.manager.target.y;
		float lastZ = this.manager.getShownTarget().z;
		for (int i = 1; (from - ((pixelsASecond * i) / rate)) > 20; i++) {
			final float[] shown = frame(i, rate, from - ((pixelsASecond * i) / rate));
			back[0] = Math.max(back[0], lastZ - shown[1]);
			back[1] = Math.max(back[1], lastY - shown[0]);
			lastY = shown[0];
			lastZ = shown[1];
		}
		return back;
	}

	@Test
	void aSlowPullOverACliffRaisesTheCameraWithoutSwinging() {
		for (final int scroll : new int[] { GameOptions.NEUTRAL_SCROLL, 100 }) {
			for (final float cliff : new float[] { 128, 256, 512 }) {
				for (final int rate : new int[] { 30, 60, 120 }) {
					for (final float speed : new float[] { 15, 60, 240, 960 }) {
						final float[] back = drag(cliff, 1000, speed, rate, scroll);
						final String when = "scroll " + scroll + " cliff " + cliff + " frames " + rate + " speed " + speed;
						// what is left is the rounding of the ray under the finger, a tenth of a pixel
						final float factor = GameOptions.get().getMouseScrollFactor();
						assertEquals(0, back[0], 0.02f * factor, "height, " + when);
						assertEquals(0, back[1], 0.1f * factor, "way, " + when);
						assertTrue(this.manager.getShownTarget().z > (cliff / 2), "over the cliff, " + when);
					}
				}
			}
		}
	}

	@Test
	void theKeysRaiseTheCameraWithoutSwinging() {
		for (final int rate : new int[] { 30, 60, 120 }) {
			for (final float speed : new float[] { 0.02f, 0.2f, 1 }) {
				start(256);
				this.manager.target.y = CLIFF - 100;
				frame(0, rate, Float.NaN);
				float last = this.manager.getShownTarget().z;
				for (int i = 1; i < (rate * 4); i++) {
					this.manager.touchScroll(0, speed * 1000);
					this.manager.applyVelocity(1f / rate, false, false, false, false);
					final float height = frame(i, rate, Float.NaN)[1];
					assertTrue(height >= (last - 0.001f), "frames " + rate + " speed " + speed);
					last = height;
				}
			}
		}
	}
}
