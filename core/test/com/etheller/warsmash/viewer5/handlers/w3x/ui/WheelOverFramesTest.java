package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.input.touch.VirtualCursorAccess;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;

/** The mouse wheel in a game turns the text or list under the pointer, and the camera everywhere else. */
class WheelOverFramesTest {
	private static final String AREA = "Frame \"TEXTAREA\" \"OwnArea\" { Width 0.2, Height 0.1,"
			+ " FrameFont \"MasterFont\", 0.011, \"\", TextAreaLineHeight 0.013, TextAreaScrollBar \"OwnBar\","
			+ " Frame \"SCROLLBAR\" \"OwnBar\" { SliderLayoutVertical, SliderInitialValue 100, Width 0.012, } }\n";
	private static final float ZOOM = 5;

	@TempDir
	Path saves;

	private final List<String> events = new ArrayList<>();
	private MeleeUI ui;
	private MeleeUIInput input;

	private GameWindows windows() throws IOException {
		final GameWindows windows = new GameWindows(new HudStage(1480, 924, 200, HudStage.Data.WIDE, false, 0,
				AREA + WindowFrames.all(0.44f)), 2, this.saves);
		VirtualCursorAccess.finger(false);
		this.input = windows.input();
		this.ui = windows.hud.stage.ui;
		final GameCameraManager camera = TestObjects.allocate(GameCameraManager.class);
		TestObjects.set(camera, "presets", new CameraPreset[10]);
		TestObjects.set(camera, "zoomPosition", ZOOM);
		TestObjects.set(this.ui, "cameraManager", camera);
		TestObjects.set(this.ui, "frameEvents", java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { FrameEventSink.class }, (proxy, method, arguments) -> {
					this.events.add(method.getName() + " " + ((UIFrame) arguments[0]).getName());
					return null;
				}));
		return windows;
	}

	@AfterEach
	void noFinger() {
		VirtualCursorAccess.finger(false);
		VirtualCursorAccess.system();
	}

	private float zoom() {
		return (float) TestObjects.get(this.ui.cameraManager, "zoomPosition");
	}

	private TextAreaFrame area(final GameWindows windows) {
		final TextAreaFrame area = (TextAreaFrame) this.ui.rootFrame.createFrame("OwnArea", this.ui.rootFrame, 0, 0);
		area.addSetPoint(new SetPoint(FramePoint.CENTER, this.ui.rootFrame, FramePoint.CENTER, 0, 0));
		this.ui.rootFrame.add(area);
		this.ui.rootFrame.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		final StringBuilder text = new StringBuilder("line 0");
		for (int i = 1; i < 40; i++) {
			text.append("|nline ").append(i);
		}
		area.setText(text.toString(), this.ui.rootFrame, this.ui.uiViewport);
		VirtualCursorAccess.at(windows.pixels(area));
		return area;
	}

	@SuppressWarnings("unchecked")
	private static String top(final TextAreaFrame area) {
		return ((List<StringFrame>) TestObjects.get(area, "stringFrames")).get(0).getText();
	}

	@Test
	void aTextAreaOfAScriptScrollsAndTheCameraStays() throws IOException {
		try (GameWindows windows = windows()) {
			final TextAreaFrame area = area(windows);
			assertEquals("line 0", top(area));
			this.input.scrolled(0, 1);
			assertEquals("line 1", top(area));
			this.input.scrolled(0, 0.5f);
			assertEquals("line 1", top(area));
			this.input.scrolled(0, 0.5f);
			assertEquals("line 2", top(area));
			this.input.scrolled(0, -1);
			assertEquals("line 1", top(area));
			this.input.scrolled(0, -5);
			assertEquals("line 0", top(area));
			this.input.scrolled(0, -1);
			assertEquals(ZOOM, zoom(), "the end of the text is not the camera's");

			area.setVisible(false);
			this.input.scrolled(0, 1);
			assertEquals(ZOOM - 1, zoom());
		}
	}

	@Test
	void theScriptStillHearsOfTheWheel() throws IOException {
		try (GameWindows windows = windows()) {
			final TextAreaFrame area = area(windows);
			this.ui.mouseOverUIFrame = area.getScrollBarFrame();
			this.input.scrolled(0, 1);
			assertEquals(List.of("mouseWheel OwnBar"), this.events);
			assertEquals("line 1", top(area));
		}
	}

	@Test
	void whatLiesUnderAnotherFrameOrAPinchDoesNotScroll() throws IOException {
		try (GameWindows windows = windows()) {
			final TextAreaFrame area = area(windows);
			VirtualCursorAccess.finger(true);
			this.input.scrolled(0, 1);
			assertEquals("line 0", top(area));
			assertEquals(ZOOM - 1, zoom());
			VirtualCursorAccess.finger(false);

			final TextureFrame cover = new TextureFrame("Cover", this.ui.rootFrame, false, null);
			this.ui.rootFrame.add(cover);
			cover.getRenderBounds().set(area.getRenderBounds());
			this.input.scrolled(0, 1);
			assertEquals("line 0", top(area));
			assertEquals(ZOOM - 2, zoom());
		}
	}

	@Test
	void theMessageLogScrolls() throws IOException {
		try (GameWindows windows = windows()) {
			windows.messageLog();
			final TextAreaFrame area = (TextAreaFrame) this.ui.rootFrame.getFrameByName("LogArea", 0);
			VirtualCursorAccess.at(windows.pixels(area));
			final String before = top(area);
			this.input.scrolled(0, -1);
			assertEquals(number(before) - 1, number(top(area)));
			assertEquals(ZOOM, zoom());
		}
	}

	private static int number(final String line) {
		return Integer.parseInt(line.replaceAll("\\D", ""));
	}

	@Test
	void theQuestLogScrolls() throws IOException {
		try (GameWindows windows = windows()) {
			for (int i = 1; i <= 12; i++) {
				final CQuest quest = windows.hud.stage.simulation.getQuestLog().createQuest();
				quest.setTitle("Quest " + i);
				quest.setIconPath(InterfaceStage.ICON);
				quest.setRequired(true);
				quest.setDiscovered(true);
				quest.setEnabled(true);
				quest.setDescription("a|nb|nc|nd|ne|nf|ng|nh|ni|nj|nk|nl|nm|nn|no|np|nq|nr|ns|nt|nu|nv|nw");
				for (int row = 0; row < 8; row++) {
					quest.createItem().setDescription("Task " + row);
				}
			}
			windows.questLog();
			final Object dialog = this.ui.questDialog;
			final Object list = TestObjects.get(dialog, "mainList");
			VirtualCursorAccess.at(windows.pixels(this.ui.rootFrame.getFrameByName("QuestMainContainer", 0)));
			this.input.scrolled(0, 1);
			assertEquals(1, TestObjects.get(list, "firstRow"));
			this.input.scrolled(0, 30);
			assertEquals(9, TestObjects.get(list, "firstRow"));
			assertEquals(0, ((ScrollBarFrame) TestObjects.get(list, "scrollBar")).getValue());

			VirtualCursorAccess.at(windows.pixels(this.ui.rootFrame.getFrameByName("QuestItemListContainer", 0)));
			this.input.scrolled(0, 1);
			assertEquals(1, TestObjects.get(dialog, "firstRequirement"));

			final TextAreaFrame text = (TextAreaFrame) TestObjects.get(dialog, "display");
			VirtualCursorAccess.at(windows.pixels(text));
			final String before = top(text);
			this.input.scrolled(0, 1);
			assertTrue(top(text).compareTo(before) > 0, before + " then " + top(text));
			assertEquals(ZOOM, zoom());
		}
	}
}
