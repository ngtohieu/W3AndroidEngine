package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * With the simulation on its own thread: the console never shows items, a card or values of one unit beside the
 * portrait of another, whichever of the two the frame at hand tells of. The frames are presented by hand.
 */
class PanelSetOneStateTest {
	private static final int OLD = 100;
	private static final int NEW = 200;

	private final List<String> changed = new ArrayList<>();
	private final PanelSetGate gate = new PanelSetGate();
	private final UiFrameSource source = new UiFrameSource(new UiFrameWriter(null, null, null, null, 0));
	private final RenderUnit oldUnit = unit(OLD);
	private final RenderUnit newUnit = unit(NEW);
	private MeleeUI ui;

	private static RenderUnit unit(final int handle) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", handle);
		TestObjects.set(unit, "stateListenersUpdates", new ArrayList<>());
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		return render;
	}

	private CommandCardIcon icon(final String name) {
		return new CommandCardIcon(name, null, null) {
			@Override
			public void clear() {
				PanelSetOneStateTest.this.changed.add(name + " cleared");
			}

			@Override
			boolean hasCooldown() {
				return true;
			}

			@Override
			void followCooldown(final float remaining, final float max, final float gameSpeed, final float timeScale,
					final long nowMillis) {
				PanelSetOneStateTest.this.changed.add(name + " cools down " + remaining);
			}
		};
	}

	@BeforeEach
	void console() throws ReflectiveOperationException {
		final Object thread = TestObjects
				.allocate(Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerSimThread"));
		TestObjects.set(thread, "free", TestObjects.allocate(SimThread.class));
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "simThread", thread);
		final SimFrame frame = TestObjects.allocate(SimFrame.class);
		TestObjects.set(frame, "units", new UnitFrameState());
		TestObjects.set(viewer, "presentation", Proxy.newProxyInstance(PresentationClock.class.getClassLoader(),
				new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> frame));
		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", viewer);
		TestObjects.set(this.ui, "panelSetGate", this.gate);
		TestObjects.set(this.ui, "arenaHudHeld", new ArenaHudModel());
		TestObjects.set(this.ui, "arenaHudOn", true);
		TestObjects.set(this.ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(this.ui, "controlGroups", new ArrayList<>());
		TestObjects.set(this.ui, "groups", TestObjects.allocate(MeleeUIControlGroups.class));
		TestObjects.set(this.ui, "unitView", new UnitFrameView(viewer));
		final CommandCardIcon[][] card = new CommandCardIcon[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH];
		for (final CommandCardIcon[] row : card) {
			Arrays.fill(row, icon("card"));
		}
		TestObjects.set(this.ui, "commandCard", card);
		final CommandCardIcon[][] items = new CommandCardIcon[MeleeUI.INVENTORY_HEIGHT][2];
		for (final CommandCardIcon[] row : items) {
			Arrays.fill(row, icon("item"));
		}
		TestObjects.set(this.ui, "inventoryIcons", items);
		TestObjects.set(this.ui, "inventoryWidth", 2);
		final MeleeUICommands commands = new MeleeUICommands(this.ui);
		TestObjects.set(commands, "frames", this.source);
		TestObjects.set(this.ui, "commands", commands);
		TestObjects.set(this.ui, "infoPanel", new MeleeUIInfoPanel(this.ui));
		final MeleeUIInput input = TestObjects.allocate(MeleeUIInput.class);
		TestObjects.set(input, "ui", this.ui);
		TestObjects.set(this.ui, "input", input);
		select(this.oldUnit);
		this.source.present(frameOf(OLD));
		this.gate.update(OLD, OLD, OLD, OLD, 0);
	}

	private void select(final RenderUnit unit) {
		this.ui.selectedUnits = new ArrayList<>(Arrays.asList(unit));
		this.ui.input.selectUnit(unit);
		assertEquals(unit, this.ui.selectedUnit);
	}

	/** What the simulation writes while the unit is selected: an inventory with one item that cools down. */
	private static UiFrameState frameOf(final int handle) {
		final UiFrameState state = new UiFrameState();
		state.activeUnit = handle;
		state.active.unitHandle = handle;
		state.active.maxHp = 100;
		state.active.hp = 50;
		state.active.maxManaInt = 100;
		state.active.inventoryShown = true;
		state.active.inventoryCapacity = 6;
		state.active.itemTypeIds[0] = 1;
		state.active.itemCooldown[0] = handle;
		state.commandCard.unitHandle = handle;
		state.arena.written = true;
		state.arena.unit = handle;
		return state;
	}

	private int arenaUnit() {
		return this.ui.arenaHudModel() == null ? 0 : this.ui.arenaHudModel().unit;
	}

	/** Everything that can reach the console between a selection and the moment its set is complete. */
	private void whatComesMeanwhile() {
		this.ui.commands.clearAndRepopulateCommandCard();
		this.ui.commands.setDraggingItem(null);
		this.ui.reloadSelectedUnitUI();
		this.ui.infoPanel.lifeChanged();
		this.ui.infoPanel.manaChanged();
	}

	@Test
	void theOldUnitsSetStaysWholeUntilTheNewOnesIsComplete() {
		assertEquals(OLD, arenaUnit());
		select(this.newUnit);
		this.changed.clear();
		assertEquals(OLD, this.ui.shownHandle());
		assertEquals(OLD, arenaUnit());
		// The frame of the new unit is there, its portrait is not.
		this.source.present(frameOf(NEW));
		whatComesMeanwhile();
		assertEquals(new ArrayList<>(), this.changed);
		assertEquals(OLD, arenaUnit());
		this.gate.update(NEW, NEW, NEW, NEW, 0);
		assertEquals(NEW, arenaUnit());
	}

	@Test
	void aFrameOfAUnitNoLongerSelectedChangesNothing() {
		select(this.newUnit);
		this.source.present(frameOf(NEW));
		this.changed.clear();
		select(this.oldUnit);
		this.ui.infoPanel.updateBuildTimeIndicators();
		this.ui.commands.setDraggingItem(null);
		assertEquals(new ArrayList<>(), this.changed);
		assertEquals(OLD, arenaUnit());
	}
}
