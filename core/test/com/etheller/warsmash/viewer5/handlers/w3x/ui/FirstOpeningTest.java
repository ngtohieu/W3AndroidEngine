package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.PortraitCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;

/** What the first opening of a window or the first portrait needs is there before it is asked for. */
class FirstOpeningTest {
	private Application app;
	private Input input;
	private Object optionsBefore;

	@BeforeEach
	void onADesktop() {
		this.app = Gdx.app;
		Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
				new Class<?>[] { Application.class },
				(proxy, method, arguments) -> method.getName().equals("getType") ? Application.ApplicationType.Desktop
						: null);
		this.input = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> method.getReturnType() == boolean.class ? (Object) false : null);
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		TestObjects.set(options, "values", new HashMap<>());
		this.optionsBefore = TestObjects.get(options, "current");
		TestObjects.set(options, "current", options);
		options.setKeyboardScroll(31);
		options.setGamma(32);
		options.setMusicVolume(33);
	}

	@AfterEach
	void restore() {
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", this.optionsBefore);
		Gdx.app = this.app;
		Gdx.input = this.input;
	}

	private static void readFrames(final InterfaceStage stage, final String frames) throws IOException {
		final DataSource files = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> method.getName().equals("getResourceAsStream") ? new ByteArrayInputStream(
						("first.toc".equals(arguments[0]) ? "first.fdf" : frames).getBytes(StandardCharsets.UTF_8))
						: method.getReturnType() == boolean.class ? (Object) true : null);
		GameUI.readTOCFile(files, stage.root.getTemplates(), "first.toc");
	}

	private static String button(final String name) {
		return "Frame \"GLUETEXTBUTTON\" \"" + name + "\" { Width 0.1, Height 0.02, }";
	}

	@Test
	void everyPageOfTheOptionsHasBeenFilledOnce() throws IOException {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final GameOptionsDialog dialog = options(stage, false);
			dialog.prepare();

			assertEquals(31, slider(stage, "KeyScrollSlider"));
			assertEquals(32, slider(stage, "GammaSlider"));
			assertEquals(33, slider(stage, "MusicVolumeSlider"));
			assertFalse(dialog.isShowing());
			assertFalse(stage.root.getFrameByName("EscMenuOptionsPanel", 0).isVisible());
			for (final String page : new String[] { "GameplayPanel", "VideoPanel", "SoundPanel", "NetworkPanel",
					"BottomButtonPanel" }) {
				assertFalse(stage.root.getFrameByName(page, 0).isVisible(), page);
			}
			assertTrue(stage.root.getFrameByName("OptionsPanel", 0).isVisible());
		}
	}

	private static GameOptionsDialog options(final InterfaceStage stage, final boolean touch) throws IOException {
		readFrames(stage, "Frame \"FRAME\" \"Backing\" { }\n" //
				+ "Frame \"FRAME\" \"EscMenuOptionsPanel\" { Frame \"FRAME\" \"OptionsPanel\" { "
				+ button("GameplayButton") + button("VideoButton") + button("SoundButton") + button("NetworkButton")
				+ button("OptionsPreviousButton") + "} Frame \"FRAME\" \"GameplayPanel\" { "
				+ "Frame \"GLUECHECKBOX\" \"HealthBarsCheckBox\" { Width 0.02, Height 0.02, }"
				+ "Frame \"SLIDER\" \"KeyScrollSlider\" { SliderLayoutHorizontal, SliderMinValue 0, SliderMaxValue 100, } }"
				+ "Frame \"FRAME\" \"VideoPanel\" { "
				+ "Frame \"SLIDER\" \"GammaSlider\" { SliderLayoutHorizontal, SliderMinValue 0, SliderMaxValue 100, } }"
				+ "Frame \"FRAME\" \"SoundPanel\" { "
				+ "Frame \"SLIDER\" \"MusicVolumeSlider\" { SliderLayoutHorizontal, SliderMinValue 0, SliderMaxValue 100, } }"
				+ "Frame \"FRAME\" \"NetworkPanel\" { } Frame \"FRAME\" \"BottomButtonPanel\" { "
				+ button("OptionsOKButton") + button("OptionsCancelButton") + "} }\n"
				+ "Frame \"GLUECHECKBOX\" \"EscMenuCheckBoxTemplate\" { Width 0.02, Height 0.02, }\n"
				+ "Frame \"TEXT\" \"EscMenuLabelTextTemplate\" { FrameFont \"MasterFont\", 0.011, \"\", }\n"
				+ "Frame \"SLIDER\" \"EscMenuSliderTemplate\" { SliderLayoutHorizontal, }\n"
				+ "Frame \"TEXT\" \"EscMenuButtonTextTemplate\" { FrameFont \"MasterFont\", 0.011, \"\", }\n"
				+ "Frame \"GLUETEXTBUTTON\" \"EscMenuButtonTemplate\" { }");
		final SimpleFrame holder = (SimpleFrame) stage.root.createSimpleFrame("Holder", stage.root, 0);
		final UIFrame backing = stage.root.createFrame("Backing", holder, 0, 0);
		return new GameOptionsDialog(stage.root, stage.viewport, holder, backing,
				new GameOptionsDialog.Host() {
					@Override
					public void closed() {
					}

					@Override
					public void applied() {
					}

					@Override
					public boolean offersTouchLayoutEditor() {
						return touch;
					}
				}, true, true);
	}

	private static final class CountedLabel extends StringFrame {
		private int coloured;

		private CountedLabel() {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public void setColor(final Color color) {
			this.coloured++;
		}

		@Override
		public void setText(final String text, final GameUI gameUI, final Viewport viewport) {
		}
	}

	@Test
	void theArenaPageWritesItsTextsOnceAsItOpens() throws IOException {
		final TouchInputRouter router = new TouchInputRouter(TouchSettings.defaults(1f, ControlScheme.TOUCH), () -> 0,
				false);
		router.setTouchLayout(TouchLayout.HERO_ARENA);
		TouchInputRouter.install(router);
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final GameOptionsDialog dialog = options(stage, true);
			dialog.prepare();
			dialog.show();
			((GlueTextButtonFrame) stage.root.getFrameByName("GameplayButton", 0)).onClick(0);
			final CountedLabel label = TestObjects.allocate(CountedLabel.class);
			TestObjects.set(((List<?>) TestObjects.get(dialog, "arenaRows")).get(0), "label", label);
			((GlueTextButtonFrame) TestObjects.get(dialog, "arenaButton")).onClick(0);
			assertEquals(1, label.coloured);
		}
		finally {
			TouchInputRouter.install(null);
		}
	}

	@Test
	void theTouchPointIsOfferedToFingersOnly() throws IOException {
		assertFalse(touchPointBox(false));
		assertTrue(touchPointBox(true));
	}

	@Test
	void theCooldownNumbersAreOnUntilTheyAreTurnedOff() throws IOException {
		try (OwnOptions options = new OwnOptions(); InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final GameOptionsDialog dialog = options(stage, true);
			dialog.prepare();
			final CheckBoxFrame box = (CheckBoxFrame) stage.root.getFrameByName("CooldownNumbersCheckBox", 0);
			TestObjects.call(dialog, "readGameplay", new Class<?>[0]);
			assertTrue(box.isChecked());
			box.setChecked(false);
			TestObjects.call(dialog, "writeGameplay", new Class<?>[0]);
			assertFalse(GameOptions.get().isCooldownNumbers());
		}
	}

	/** The box shows what the graphics decide and leaves that so until the player presses it. */
	@Test
	void theGoldmineCounterFollowsTheGraphicsUntilItIsChosen() throws IOException {
		for (final boolean reforged : new boolean[] { true, false }) {
			try (OwnOptions options = new OwnOptions(); InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
				final GameOptionsDialog dialog = options(stage, true);
				dialog.prepare();
				final CheckBoxFrame box = (CheckBoxFrame) stage.root.getFrameByName("GoldmineCounterCheckBox", 0);
				GameOptions.get().noteStartedReforged(reforged);
				TestObjects.call(dialog, "readGameplay", new Class<?>[0]);
				assertEquals(reforged, box.isChecked());
				TestObjects.call(dialog, "writeGameplay", new Class<?>[0]);
				GameOptions.get().noteStartedReforged(!reforged);
				assertEquals(!reforged, GameOptions.get().isGoldmineCounter());
				GameOptions.get().noteStartedReforged(reforged);
				box.setChecked(!reforged);
				TestObjects.call(dialog, "writeGameplay", new Class<?>[0]);
				assertEquals(!reforged, GameOptions.get().isGoldmineCounter());
			}
		}
	}

	/** Whether the gameplay page has the box; if so it shows the option and changes it. */
	private static boolean touchPointBox(final boolean fingers) throws IOException {
		TouchInputRouter.install(new TouchInputRouter(
				TouchSettings.defaults(1, fingers ? ControlScheme.TOUCH : ControlScheme.MOUSE_KEYBOARD), () -> 0L, false));
		try (OwnOptions options = new OwnOptions(); InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final GameOptionsDialog dialog = options(stage, true);
			dialog.prepare();
			final CheckBoxFrame box = (CheckBoxFrame) stage.root.getFrameByName("SmashTouchPoint", 0);
			if (box == null) {
				return false;
			}
			assertFalse(box.isChecked());
			for (final boolean on : new boolean[] { true, false }) {
				box.setChecked(on);
				TestObjects.call(dialog, "writeGameplay", new Class<?>[0]);
				assertEquals(on, GameOptions.get().isShowTouchPoint());
				box.setChecked(!on);
				TestObjects.call(dialog, "readGameplay", new Class<?>[0]);
				assertEquals(on, box.isChecked());
			}
			return true;
		}
		finally {
			TouchInputRouter.install(null);
		}
	}

	private static int slider(final InterfaceStage stage, final String name) {
		return ((ScrollBarFrame) stage.root.getFrameByName(name, 0)).getValue();
	}

	private static boolean broken(final TextAreaFrame area, final String paragraph) {
		return ((Map<?, ?>) TestObjects.get(area, "wrapped")).containsKey('\n' + paragraph);
	}

	@Test
	void theTextOfTheFirstQuestIsBrokenIntoLinesWhileTheLogIsClosed() {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final MeleeQuestDialog dialog = stage.questDialog();
			dialog.prepare();
			final boolean[] stepRuns = { true };
			dialog.setIdleHold(action -> {
				if (!stepRuns[0]) {
					action.run();
				}
				return !stepRuns[0];
			});
			final CQuest optional = quest(stage, "Find the ring", false);
			quest(stage, "Hold the pass", true);
			final TextAreaFrame display = (TextAreaFrame) TestObjects.get(dialog, "display");

			dialog.update();
			assertFalse(broken(display, "Hold the pass"), "read while a step ran");
			stepRuns[0] = false;
			dialog.update();
			assertTrue(broken(display, "Hold the pass"));
			assertEquals("", display.getText());

			dialog.setVisible(true);
			assertEquals("Hold the pass", display.getText());
			dialog.setVisible(false);
			// from here on an opening costs little, and the log is left alone until it is opened
			optional.setDescription("Find both rings");
			dialog.update();
			assertFalse(broken(display, "Find both rings"));
		}
	}

	@Test
	void theQuestOfALoadedGameIsShownByTheFirstOpening() {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final MeleeQuestDialog dialog = stage.questDialog();
			quest(stage, "Hold the pass", true);
			dialog.setSelected(quest(stage, "Find the ring", false));
			dialog.prepare();
			dialog.setVisible(true);
			assertEquals("Find the ring", ((TextAreaFrame) TestObjects.get(dialog, "display")).getText());
		}
	}

	private static CQuest quest(final InterfaceStage stage, final String description, final boolean required) {
		final CQuest quest = stage.simulation.getQuestLog().createQuest();
		quest.setTitle(description);
		quest.setDescription(description);
		quest.setIconPath(InterfaceStage.ICON);
		quest.setRequired(required);
		quest.setDiscovered(true);
		quest.setEnabled(true);
		return quest;
	}

	@Test
	void theMessageLogLaysItsLinesOutOnceAsItOpens() throws IOException {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			readFrames(stage, "Frame \"FRAME\" \"LogDialog\" { Width 0.4, Height 0.4, "
					+ "Frame \"TEXTAREA\" \"LogArea\" { Width 0.36, Height 0.1, FrameFont \"MasterFont\", 0.011, \"\", "
					+ "TextAreaLineHeight 0.013, TextAreaMaxLines 128, SetPoint TOPLEFT, \"LogDialog\", TOPLEFT, 0.02, -0.02, "
					+ "TextAreaScrollBar \"LogBar\", Frame \"SCROLLBAR\" \"LogBar\" { Width 0.012, SliderMinValue 0, "
					+ "SliderMaxValue 100, SliderInitialValue 50, } } " + button("LogOkButton") + "}");
			final MeleeMessageLog log = new MeleeMessageLog(stage.root, stage.viewport);
			log.prepare();
			for (int i = 0; i < 40; i++) {
				log.add("Message " + i);
			}
			final TextAreaFrame area = (TextAreaFrame) TestObjects.get(log, "area");
			final ScrollBarFrame bar = area.getScrollBarFrame();
			final int[] layouts = new int[1];
			bar.setChangeListener((gameUI, viewport, value) -> {
				layouts[0]++;
				area.onChange(gameUI, viewport, value);
			});
			log.setVisible(true);
			assertEquals(0, layouts[0]);
			assertEquals(0, bar.getValue());
			assertTrue(area.getText().endsWith("Message 39"));

			// scrolled up and opened again, it shows the last lines again
			bar.setValue(stage.root, stage.viewport, 100);
			log.setVisible(false);
			log.setVisible(true);
			assertEquals(0, bar.getValue());
		}
	}

	@Test
	void aPortraitIsMadeAndLetGoOfAgain() {
		final MeleeUIInfoPanel.Portrait portrait = TestObjects.allocate(MeleeUIInfoPanel.Portrait.class);
		final PortraitCameraManager camera = new PortraitCameraManager();
		TestObjects.set(camera, "camera", new Camera());
		TestObjects.set(camera, "position", new Vector3());
		TestObjects.set(camera, "target", new Vector3());
		TestObjects.set(camera, "worldUp", new Vector3(0, 0, 1));
		TestObjects.set(camera, "quatHeap", new Quaternion());
		TestObjects.set(camera, "quatHeap2", new Quaternion());
		TestObjects.set(portrait, "portraitCameraManager", camera);
		TestObjects.set(portrait, "portraitScene", TestObjects.allocate(StillScene.class));
		final CountedModel model = TestObjects.allocate(CountedModel.class);
		TestObjects.set(model, "cameras", new ArrayList<>());
		TestObjects.set(model, "bounds", new Bounds());
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "portraitModel", model);
		TestObjects.set(type, "portraitLoaded", true);
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "portraitType", type);
		final RenderWidget.UnitAnimationListenerImpl animation = TestObjects
				.allocate(RenderWidget.UnitAnimationListenerImpl.class);
		TestObjects.set(animation, "secondaryAnimationTags", EnumSet.noneOf(AnimationTokens.SecondaryTag.class));
		TestObjects.set(unit, "unitAnimationListenerImpl", animation);
		TestObjects.set(unit, "currentColor", new float[] { 1, 1, 1, 1 });

		portrait.prepare(unit);
		assertEquals(1, model.made);
		assertNull(portrait.modelInstance);

		portrait.setSelectedUnit(unit);
		assertEquals(2, model.made);
		final MdxComplexInstance shown = portrait.modelInstance;
		portrait.prepare(unit);
		assertSame(shown, portrait.modelInstance);
	}

	private static final class CountedModel extends MdxModel {
		private int made;

		private CountedModel() {
			super(null, null, null, null, null);
		}

		@Override
		public ModelInstance addInstance() {
			this.made++;
			return TestObjects.allocate(StillInstance.class);
		}
	}

	private static final class StillInstance extends MdxComplexInstance {
		private StillInstance() {
			super(null);
		}

		@Override
		public boolean setScene(final Scene scene) {
			return true;
		}

		@Override
		public void setBlendTime(final float blendTime) {
		}

		@Override
		public MdxComplexInstance setSequenceLoopMode(final SequenceLoopMode mode) {
			return this;
		}

		@Override
		public MdxComplexInstance setVertexColor(final float[] color) {
			return this;
		}

		@Override
		public MdxComplexInstance setTeamColor(final int id) {
			return this;
		}

		@Override
		public void hide() {
		}
	}

	private static final class StillScene extends SimpleScene {
		private StillScene() {
			super(null, null);
		}

		@Override
		public boolean removeInstance(final ModelInstance instance) {
			return true;
		}
	}
}
