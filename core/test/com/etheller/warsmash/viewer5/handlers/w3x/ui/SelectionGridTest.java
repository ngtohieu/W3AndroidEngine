package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.MultiSelectionIconListener;

/** The grid of the selected units while the frame it is drawn from is older than the selection, and its presses. */
class SelectionGridTest {
	@TempDir
	Path saves;

	private GestureEndTest.World world;
	private MeleeUI ui;
	private UiFrameState state;
	private final List<Integer> clicked = new ArrayList<>();

	private final class Icon extends MultiSelectionIcon {
		private Icon(final int index) {
			super("Icon", null, new MultiSelectionIconListener() {
				@Override
				public void multiSelectIconClicked(final int place) {
					SelectionGridTest.this.clicked.add(place);
				}

				@Override
				public void multiSelectIconPress(final int place) {
				}

				@Override
				public void multiSelectIconRelease(final int place) {
				}
			}, index);
			set(new TextureFrame("picture", this, false, null), new SimpleStatusBarFrame("life", this, true, true, 3),
					new SimpleStatusBarFrame("mana", this, true, true, 3));
		}

		@Override
		public String getSoundKey() {
			return null;
		}
	}

	@BeforeEach
	void setUp() throws IOException {
		this.world = new GestureEndTest.World(this.saves, HudStage.Data.values()[0], TouchLayout.values()[0]);
		this.ui = this.world.ui;
		final MultiSelectionIcon[] icons = new MultiSelectionIcon[4];
		final UIFrame[] highlights = new UIFrame[4];
		for (int i = 0; i < icons.length; i++) {
			icons[i] = new Icon(i);
			highlights[i] = new SimpleFrame("highlight", null);
		}
		TestObjects.set(this.ui, "selectedUnitFrames", icons);
		TestObjects.set(this.ui, "selectedUnitHighlightBackdrop", highlights);
		final MeleeUIInfoPanel panel = this.ui.infoPanel;
		TestObjects.set(panel, "cargoUnitFrames", new MultiSelectionIcon[0]);
		TestObjects.set(panel, "cargoBackdrop", new UIFrame[0]);
		TestObjects.set(panel, "smashBuffStatusBar", this.ui.unitLifeText);
		this.state = this.world.viewer.uiFrameSource().current();
		choose("own", "enemy", "building");
		this.state.activeUnit = handle("own");
		this.state.active.unitHandle = handle("own");
		this.state.active.hp = 1;
		this.state.active.maxHp = 1;
		for (final RenderUnit unit : this.ui.selectedUnits) {
			this.state.selectedDetails[this.state.selectedCount].unitHandle = unit.getSimulationUnit().getHandleId();
			this.state.selectedDetails[this.state.selectedCount].maxLife = 1;
			this.state.selectedCount++;
		}
	}

	@AfterEach
	void close() {
		this.world.close();
	}

	private RenderUnit unit(final String name) {
		return (RenderUnit) this.world.things.get(name);
	}

	private int handle(final String name) {
		return unit(name).getSimulationUnit().getHandleId();
	}

	private void choose(final String... names) {
		this.ui.selectedUnits = new ArrayList<>();
		for (final String name : names) {
			this.ui.selectedUnits.add(unit(name));
		}
		this.ui.selectedUnit = unit(names[0]);
	}

	private void show() {
		this.ui.infoPanel.reloadSelectedUnitUI(this.ui.selectedUnit);
	}

	@Test
	void aUnitThatLeftTheSelectionLeavesTheGridAtOnce() {
		show();
		assertTrue(this.ui.selectedUnitFrames[2].isVisible());
		choose("own", "building");
		show();
		assertEquals(handle("building"), this.ui.selectedUnitFrames[1].getShown());
		assertTrue(this.ui.selectedUnitFrames[1].isVisible());
		assertFalse(this.ui.selectedUnitFrames[2].isVisible());
	}

	@Test
	void aPressIsLostWhenThePlaceShowsAnotherUnitBeforeTheRelease() {
		show();
		final MultiSelectionIcon icon = this.ui.selectedUnitFrames[1];
		this.ui.input.press(icon);
		show();
		this.ui.input.release(icon, icon, Input.Buttons.LEFT);
		assertEquals(1, this.clicked.size());
		this.ui.input.press(icon);
		choose("own", "building");
		show();
		this.ui.input.release(icon, icon, Input.Buttons.LEFT);
		assertEquals(1, this.clicked.size());
	}

	@Test
	void theTimerOfASummonedUnitFollowsTheGame() {
		choose("own");
		this.state.active.timedLifeLabel = "Summoned";
		this.state.active.timedLifeRemaining = 30;
		this.state.active.timedLifeMax = 60;
		this.ui.simpleProgressIndicator = new SimpleStatusBarFrame("timer", null, true, true, 3);
		this.ui.simpleProgressIndicator.setVisible(true);
		TestObjects.set(this.ui.infoPanel, "shownActiveUnit", handle("own"));
		TestObjects.set(this.ui.infoPanel, "shownLayoutVersion", this.state.commandCard.layoutVersion);
		this.ui.infoPanel.updateBuildTimeIndicators();
		assertEquals(0.5f, value());
		this.state.active.timedLifeRemaining = 15;
		this.ui.infoPanel.updateBuildTimeIndicators();
		assertEquals(0.25f, value());
	}

	private float value() {
		return (Float) TestObjects.get(this.ui.simpleProgressIndicator, "lastValue");
	}
}
