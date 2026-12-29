package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableActionFrame;

/** The tool tip of the command button under a resting mouse when a frame brings another card. */
class HoveredButtonTipTest {
	private final UiFrameState frame = new UiFrameState();
	private final UiFrameSource source = new UiFrameSource(TestObjects.allocate(UiFrameWriter.class));
	private MeleeUI ui;
	private boolean shown = true;
	private int read;
	private Object optionsBefore;

	@BeforeEach
	void setUp() throws ClassNotFoundException {
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		TestObjects.set(options, "values", new HashMap<>());
		this.optionsBefore = TestObjects.get(options, "current");
		TestObjects.set(options, "current", options);
		TestObjects.set(this.source.writer(), "panelWriter", TestObjects.allocate(PlayerPanelWriter.class));
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "uiFrameSource", this.source);
		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", viewer);
		TestObjects.set(this.ui, "timerDialogs", new ArrayList<>());
		TestObjects.set(this.ui, "controlGroups", new ArrayList<>());
		TestObjects.set(this.ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(this.ui, "groups", new MeleeUIControlGroups(this.ui));
		this.ui.selectedUnits = new ArrayList<>();
		final Object thread = TestObjects
				.allocate(Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerSimThread"));
		TestObjects.set(thread, "free", TestObjects.allocate(SimThread.class));
		TestObjects.set(viewer, "simThread", thread);
		final PanelSetGate gate = new PanelSetGate();
		gate.update(1, 1, 1, 1, 0);
		TestObjects.set(this.ui, "panelSetGate", gate);
		TestObjects.set(this.ui, "tooltipFrame", new SimpleFrame("tip", null));
		TestObjects.set(this.ui, "goldIcon", hidden());
		TestObjects.set(this.ui, "simpleBuildTimeIndicator", hidden());
		TestObjects.set(this.ui, "simpleBuildingBuildTimeIndicator", hidden());
		TestObjects.set(this.ui, "simpleProgressIndicator", hidden());
		TestObjects.set(this.ui, "goldIcon", new SimpleFrame("gold", null));
		this.ui.goldIcon.setVisible(false);
		TestObjects.set(this.ui, "commands", new MeleeUICommands(this.ui));
		TestObjects.set(this.ui, "infoPanel", new MeleeUIInfoPanel(this.ui));
		TestObjects.set(this.ui, "tooltips", new MeleeUITooltips(this.ui));
		TestObjects.set(this.ui, "mouseOverUIFrame", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { ClickableActionFrame.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "isVisibleOnScreen":
						return this.shown;
					case "getToolTip":
						this.read++;
						return null;
					default:
						return method.getReturnType() == int.class ? (Object) 0 : null;
					}
				}));
		this.ui.tooltipFrame.setVisible(true);
		this.frame.activeUnit = 1;
		this.frame.active.unitHandle = 1;
		this.source.present(this.frame);
		TestObjects.set(this.ui.infoPanel, "shownActiveUnit", 1);
		TestObjects.set(this.ui.infoPanel, "shownLayoutVersion", 0);
	}

	@AfterEach
	void restoreOptions() {
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", this.optionsBefore);
	}

	private static SimpleStatusBarFrame hidden() {
		return TestObjects.allocate(SimpleStatusBarFrame.class);
	}

	@Test
	void anotherCardIsReadAgainForTheTip() {
		this.ui.infoPanel.updateBuildTimeIndicators();
		assertEquals(0, this.read);
		this.frame.commandCard.layoutVersion = 1;
		this.source.present(this.frame);
		this.ui.infoPanel.updateBuildTimeIndicators();
		assertEquals(1, this.read);
	}

	@Test
	void theTipOfAButtonThatIsGoneGoesToo() {
		this.shown = false;
		this.ui.infoPanel.updateBuildTimeIndicators();
		assertTrue(this.ui.tooltipFrame.isVisible());
		this.frame.commandCard.layoutVersion = 1;
		this.source.present(this.frame);
		this.ui.infoPanel.updateBuildTimeIndicators();
		assertFalse(this.ui.tooltipFrame.isVisible());
	}
}
