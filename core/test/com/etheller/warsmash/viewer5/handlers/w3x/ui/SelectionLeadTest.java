package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitStateListener;

/** Who leads a selection when its lead leaves it without the selection being made anew (a worker goes aboard a transport). */
class SelectionLeadTest {
	private static final CUnitType FOOTMAN = TestObjects.allocate(CUnitType.class);
	private static final CUnitType PEASANT = TestObjects.allocate(CUnitType.class);

	private static final Integer BUILD = 7;

	private static RenderUnit unit(final CUnitType type) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "stateListenersUpdates", new ArrayList<>());
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		return render;
	}

	private static Class<?> simThreadType() {
		try {
			return War3MapViewer.class.getDeclaredField("simThread").getType();
		}
		catch (final NoSuchFieldException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The interface with two selected units, drawing from a frame older than the selection. */
	private static MeleeUI selection(final RenderUnit lead, final RenderUnit other, final UnitFrameState units) {
		TestObjects.set(lead.getSimulationUnit(), "handleId", 100);
		TestObjects.set(other.getSimulationUnit(), "handleId", 101);
		final SimFrame frame = TestObjects.allocate(SimFrame.class);
		TestObjects.set(frame, "units", units);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "selected", new ArrayList<>(Arrays.asList(lead, other)));
		TestObjects.set(viewer, "presentation", Proxy.newProxyInstance(PresentationClock.class.getClassLoader(),
				new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> frame));
		final Object thread = TestObjects.allocate(simThreadType());
		TestObjects.set(thread, "free", TestObjects.allocate(SimThread.class));
		TestObjects.set(viewer, "simThread", thread);

		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "war3MapViewer", viewer);
		TestObjects.set(ui, "renderThread", Thread.currentThread());
		TestObjects.set(ui, "panelSetGate", new PanelSetGate());
		TestObjects.set(ui, "simulationCalls", new ConcurrentLinkedQueue<>());
		TestObjects.set(ui, "shownStepCalls", new ArrayDeque<>());
		TestObjects.set(ui, "unitView", new UnitFrameView(viewer));
		TestObjects.set(ui, "subMenuOrderIdStack", new ArrayList<>(Collections.singletonList(BUILD)));
		TestObjects.set(ui, "controlGroups", new ArrayList<>());
		TestObjects.set(ui, "inventoryIcons", new CommandCardIcon[0][0]);
		TestObjects.set(ui, "groups", TestObjects.allocate(MeleeUIControlGroups.class));
		final UiFrameSource source = new UiFrameSource(new UiFrameWriter(null, null, null, null, 0));
		source.present(new UiFrameState());
		final MeleeUICommands commands = new MeleeUICommands(ui);
		TestObjects.set(commands, "frames", source);
		TestObjects.set(ui, "commands", commands);
		final MeleeUIInfoPanel panel = TestObjects.allocate(MeleeUIInfoPanel.class);
		TestObjects.set(panel, "ui", ui);
		TestObjects.set(ui, "infoPanel", panel);
		final MeleeUIInput input = TestObjects.allocate(MeleeUIInput.class);
		TestObjects.set(input, "ui", ui);
		TestObjects.set(input, "multiSelectUnitStateListeners", new ArrayList<>());
		TestObjects.set(ui, "input", input);
		ui.selectedUnits = new ArrayList<>(Arrays.asList(lead, other));
		ui.selectedUnit = lead;
		return ui;
	}

	@SuppressWarnings("unchecked")
	private static CUnitStateListener listen(final MeleeUI ui, final RenderUnit unit, final int index)
			throws ReflectiveOperationException {
		for (final Class<?> type : MeleeUIInput.class.getDeclaredClasses()) {
			if (type.getSimpleName().equals("MultiSelectUnitStateListener")) {
				final Constructor<?> made = type.getDeclaredConstructor(MeleeUIInput.class, RenderUnit.class, int.class);
				made.setAccessible(true);
				final Object listener = made.newInstance(ui.input, unit, index);
				((List<Object>) TestObjects.get(ui.input, "multiSelectUnitStateListeners")).add(listener);
				return (CUnitStateListener) listener;
			}
		}
		throw new AssertionError();
	}

	private static void hide(final UnitFrameState units, final RenderUnit unit, final int more) {
		final int row = units.addRow();
		units.handle[row] = unit.getSimulationUnit().getHandleId();
		units.flags[row] = UnitFrameState.HIDDEN | more;
	}

	@Test
	void aWorkerInsideAMineStaysSelectedInItsPlace() throws ReflectiveOperationException {
		final RenderUnit lead = unit(PEASANT);
		final RenderUnit other = unit(PEASANT);
		final UnitFrameState units = new UnitFrameState();
		final MeleeUI ui = selection(lead, other, units);
		final CUnitStateListener first = listen(ui, lead, 0);
		final CUnitStateListener second = listen(ui, other, 1);
		hide(units, lead, UnitFrameState.CONTROL_SHARED);
		first.hideStateChanged();
		ui.runSimulationCalls();
		hide(units, other, UnitFrameState.CONTROL_SHARED);
		second.hideStateChanged();
		ui.runSimulationCalls();
		assertEquals(Arrays.asList(lead, other), ui.selectedUnits);
		assertSame(lead, ui.selectedUnit);
		assertEquals(Collections.singletonList(BUILD), ui.subMenuOrderIdStack);
	}

	@Test
	void theLeadThatGoesAboardPassesTheLeadToOneStillSelected() throws ReflectiveOperationException {
		final RenderUnit lead = unit(PEASANT);
		final RenderUnit other = unit(PEASANT);
		final UnitFrameState units = new UnitFrameState();
		final MeleeUI ui = selection(lead, other, units);
		final CUnitStateListener first = listen(ui, lead, 0);
		listen(ui, other, 1);
		hide(units, lead, UnitFrameState.CONTROL_SHARED | UnitFrameState.PAUSED);
		first.hideStateChanged();
		ui.runSimulationCalls();
		assertEquals(Collections.singletonList(other), ui.selectedUnits);
		assertSame(other, ui.selectedUnit);
		assertEquals(Collections.singletonList(BUILD), ui.subMenuOrderIdStack);
	}

	@Test
	void aHiddenUnitThePlayerDoesNotControlLeaves() throws ReflectiveOperationException {
		final RenderUnit lead = unit(PEASANT);
		final RenderUnit other = unit(PEASANT);
		final UnitFrameState units = new UnitFrameState();
		final MeleeUI ui = selection(lead, other, units);
		listen(ui, lead, 0);
		final CUnitStateListener second = listen(ui, other, 1);
		hide(units, other, 0);
		second.hideStateChanged();
		ui.runSimulationCalls();
		assertEquals(Collections.singletonList(lead), ui.selectedUnits);
		assertSame(lead, ui.selectedUnit);
	}

	@Test
	void aUnitASpellTookOutOfTheGameLeaves() throws ReflectiveOperationException {
		final RenderUnit lead = unit(PEASANT);
		final RenderUnit other = unit(PEASANT);
		final MeleeUI ui = selection(lead, other, new UnitFrameState());
		listen(ui, lead, 0);
		listen(ui, other, 1).hideStateChanged();
		ui.runSimulationCalls();
		assertEquals(Collections.singletonList(lead), ui.selectedUnits);
	}

	@Test
	@SuppressWarnings("unchecked")
	void aUnitGoneAboardLeavesAlsoWhenTheSelectionWasMadeAnewMeanwhile() throws ReflectiveOperationException {
		final RenderUnit lead = unit(PEASANT);
		final RenderUnit other = unit(PEASANT);
		final UnitFrameState units = new UnitFrameState();
		final MeleeUI ui = selection(lead, other, units);
		listen(ui, lead, 0);
		final CUnitStateListener second = listen(ui, other, 1);
		hide(units, other, UnitFrameState.CONTROL_SHARED | UnitFrameState.PAUSED);
		second.hideStateChanged();
		// what a unit that left just before does: every listener of the selection is let go and made again
		final java.lang.reflect.Method dispose = second.getClass().getDeclaredMethod("dispose");
		dispose.setAccessible(true);
		dispose.invoke(second);
		((List<Object>) TestObjects.get(ui.input, "multiSelectUnitStateListeners")).clear();
		ui.runSimulationCalls();
		assertEquals(Collections.singletonList(lead), ui.selectedUnits);
	}

	@Test
	void aHideNoticePlayedAheadWaitsForItsFrame() {
		final MeleeUI ui = selection(unit(PEASANT), unit(PEASANT), new UnitFrameState());
		final SimFrame shown = ui.unitView.presentedFrame();
		final List<Integer> seen = new ArrayList<>();
		shown.tick = 4;
		ui.whenStepIsShown(5, () -> seen.add(shown.tick));
		shown.tick = 5;
		ui.runShownStepCalls();
		assertEquals(Collections.emptyList(), seen);
		shown.tick = 6;
		ui.runShownStepCalls();
		ui.runShownStepCalls();
		assertEquals(Collections.singletonList(6), seen);
	}

	@Test
	void aUnitOfTheSameKindTakesTheLead() {
		final RenderUnit footman = unit(FOOTMAN);
		final RenderUnit peasant = unit(PEASANT);
		assertSame(peasant, MeleeUIInput.nextLead(Arrays.asList(footman, peasant), unit(PEASANT)));
	}

	@Test
	void withNoneOfItsKindLeftTheFirstLeads() {
		final RenderUnit first = unit(FOOTMAN);
		assertSame(first, MeleeUIInput.nextLead(Arrays.asList(first, unit(FOOTMAN)), unit(PEASANT)));
		assertNull(MeleeUIInput.nextLead(Collections.emptyList(), unit(PEASANT)));
	}
}
