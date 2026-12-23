package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame2;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPanControls;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CBlendMode;

/** What a scene of a map puts on the screen lasts as long as the script waits for it, whatever the frame rate. */
class SceneOnScreenTest {
	private final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final GameUI root = TestObjects.allocate(GameUI.class);
	private final MeleeUICinematics cinematics = new MeleeUICinematics(this.ui);
	private SimpleFrame scenePanel;
	private MeleeUICinematics.CinematicPortrait head;
	private MeleeUIInfoPanel.Portrait portrait;

	@BeforeEach
	void makeScreen() {
		TestObjects.set(this.root, "renderBounds", new Rectangle(0, 0, 1600, 1200));
		TestObjects.set(this.root, "childFrames", new ArrayList<>());
		this.scenePanel = new SimpleFrame("CinematicScenePanel", this.root);
		this.head = new MeleeUICinematics.CinematicPortrait(TestObjects.allocate(SpriteFrame2.class), this.scenePanel);
		final SimpleScene scene = TestObjects.allocate(SimpleScene.class);
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 100, 100));
		TestObjects.set(scene, "camera", camera);
		TestObjects.set(scene, "viewer", this.viewer);
		this.portrait = new MeleeUIInfoPanel.Portrait(this.viewer, scene);
		TestObjects.set(this.viewer, "scriptDialogPause", (java.util.function.BooleanSupplier) () -> false);
		setSpeed(1, 1);
		TestObjects.set(this.ui, "war3MapViewer", this.viewer);
		TestObjects.set(this.ui, "cinematicPortrait", this.head);
		TestObjects.set(this.ui, "cineFilter", new CineFilter());
		TestObjects.set(this.ui, "cinematicPanel", new SimpleFrame("CinematicPanel", this.root));
		TestObjects.set(this.ui, "portrait", this.portrait);
		for (final String name : new String[] { "consoleUI", "resourceBar", "minimapButtonBar", "smashSimpleInfoPanel",
				"smashCommandButtons", "upperButtonBar" }) {
			TestObjects.set(this.ui, name, new SimpleFrame(name, this.root));
		}
		for (final String name : new String[] { "timeIndicator", "cursorFrame" }) {
			final SpriteFrame sprite = TestObjects.allocate(SpriteFrame.class);
			TestObjects.set(sprite, "childFrames", new ArrayList<>());
			TestObjects.set(this.ui, name, sprite);
		}
		TestObjects.set(this.ui, "meleeUIMinimap", TestObjects.allocate(MeleeUIMinimap.class));
		TestObjects.set(this.ui, "tempRect", new Rectangle());
		TestObjects.set(this.ui, "uiViewport", new HudViewport(1600, 1200, new OrthographicCamera()));
		TestObjects.set(this.ui, "infoPanel", new MeleeUIInfoPanel(this.ui));
		TestObjects.set(this.ui, "originFrames", new MeleeUIOriginFrames(this.ui));
		TestObjects.set(this.ui, "cinematics", this.cinematics);
		TestObjects.set(this.ui, "input", new MeleeUIInput(this.ui));
		final GameCameraManager cameras = TestObjects.allocate(GameCameraManager.class);
		TestObjects.set(cameras, "cameraPanControls", new CameraPanControls());
		TestObjects.set(this.ui, "cameraManager", cameras);
		TestObjects.set(this.ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(this.ui, "dragSelectPreviewUnits", new HashSet<>());
		TestObjects.set(this.ui, "userUIEnabled", true);
		TestObjects.set(this.ui, "userControlEnabled", true);
		TestObjects.set(this.viewer, "mouseHighlightSplatModelKeys", new HashSet<>());
		TestObjects.set(this.viewer, "mouseHighlightWidgets", new ArrayList<>());
		TestObjects.set(this.viewer, "scriptUiState", new ScriptUiState());
	}

	private boolean isShown(final String frame) {
		return ((UIFrame) TestObjects.get(this.ui, frame)).isVisible();
	}

	private void frames(final int frames) {
		for (int i = 0; i < frames; i++) {
			this.cinematics.advanceScene(1f / 60);
		}
	}

	@Test
	void theScoreScreenOfAGameThatEndsInAFadeStaysAlone() {
		for (final boolean show : new boolean[] { false, true }) {
			this.cinematics.showInterface(!show, 0);
			this.cinematics.showInterface(show, 2);
			frames(30);
			this.cinematics.updateInterfaceVisibility(false);
			this.ui.cinematicPanel.setVisible(false);
			final MeleeScoreScreen score = TestObjects.allocate(MeleeScoreScreen.class);
			TestObjects.set(score, "frame", new SimpleFrame("ScoreScreen", this.root));
			TestObjects.set(this.ui, "scoreScreen", score);
			frames(180);
			assertFalse(isShown("cinematicPanel"), "letterbox");
			assertFalse(isShown("consoleUI"), "console");
			TestObjects.set(this.ui, "scoreScreen", null);
		}
	}

	@Test
	void noOrderOfTheCallsLeavesAnythingOfASceneBehind() {
		final float[] times = { -1, 0, 0.01f, 0.5f, 3 };
		for (int seed = 0; seed < 300; seed++) {
			final Random random = new Random(seed);
			final CineFilter filter = this.cinematics.getCineFilter();
			for (int i = 0; i < 40; i++) {
				final boolean on = random.nextBoolean();
				final float time = times[random.nextInt(times.length)];
				switch (random.nextInt(6)) {
				case 0:
					this.cinematics.showInterface(on, time);
					break;
				case 1:
					this.cinematics.enableUserUI(on);
					break;
				case 2:
					this.cinematics.enableUserControl(on);
					break;
				case 3:
					filter.setDuration(time);
					filter.setBlendMode(CBlendMode.VALUES[random.nextInt(CBlendMode.VALUES.length)]);
					filter.display(on);
					break;
				case 4:
					this.head.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, time);
					this.head.talk(null, 1);
					break;
				default:
					frames(random.nextInt(60));
				}
			}
			final List<Runnable> end = new ArrayList<>(Arrays.asList(
					() -> this.cinematics.showInterface(true, times[random.nextInt(times.length)]),
					() -> this.cinematics.enableUserControl(true), () -> filter.display(false),
					() -> frames(random.nextInt(30))));
			Collections.shuffle(end, random);
			end.forEach(Runnable::run);
			frames(240);
			for (final String frame : new String[] { "consoleUI", "resourceBar", "minimapButtonBar",
					"smashCommandButtons", "cursorFrame", "timeIndicator" }) {
				assertTrue(isShown(frame), frame + ", seed " + seed);
			}
			assertFalse(isShown("cinematicPanel"), "letterbox, seed " + seed);
			assertFalse(this.cinematics.isInterfaceFading(), "fade, seed " + seed);
			assertEquals(1, this.cinematics.getGameInterfaceAlpha(), "seed " + seed);
			assertFalse(filter.isDisplayed(), "filter, seed " + seed);
			assertTrue((Boolean) TestObjects.get(this.ui, "userControlEnabled"), "control, seed " + seed);
		}
	}

	private void setSpeed(final float speed, final float replaySpeed) {
		TestObjects.set(this.viewer, "timeScale", speed);
		TestObjects.set(this.viewer, "replaySpeed", replaySpeed);
	}

	/** For how long the head of a line of ten seconds is on the screen. */
	private float secondsShown(final int framesASecond) {
		this.head.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, 10);
		this.head.talk(null, 8);
		int frames = 0;
		while (this.scenePanel.isVisible()) {
			this.cinematics.advanceScene(1f / framesASecond);
			frames++;
		}
		return frames / (float) framesASecond;
	}

	@Test
	void aHeadIsShownForItsTimeAtEveryFrameRateAndSpeed() {
		for (final int framesASecond : new int[] { 20, 60, 144 }) {
			assertEquals(10, secondsShown(framesASecond), 0.1f, framesASecond + " frames a second");
		}
		setSpeed(0.5f, 1);
		assertEquals(20, secondsShown(60), 0.1f, "at half the speed");
		setSpeed(1, 3);
		assertEquals(10 / 3f, secondsShown(60), 0.1f, "a replay at three times the speed");
	}

	@Test
	void aFadeKeepsStepWithTheScriptThatWaitsForIt() {
		setSpeed(2, 1);
		final CineFilter filter = (CineFilter) TestObjects.get(this.ui, "cineFilter");
		filter.setDuration(2);
		filter.display(true);
		for (int i = 0; i < 60; i++) {
			this.cinematics.advanceScene(1f / 60);
		}
		assertEquals(2, filter.capture()[4], 0.01f);
	}

	@Test
	void aLineOfAUnitWithoutAPortraitLeavesThePortraitEmptyForItsTime() {
		this.portrait.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, 2, null, 1);
		assertTrue(this.portrait.isFaceLocked());
		assertNull(this.portrait.modelInstance);
	}

	@Test
	void aSceneOfNoTimeGivesThePortraitBack() {
		this.portrait.setCinematicTalkingHead(null, 0, SequenceUtils.EMPTY, 0, null, 0);
		this.portrait.update(0.016f);
		assertTrue(this.portrait.isResetNeeded());
	}
}
