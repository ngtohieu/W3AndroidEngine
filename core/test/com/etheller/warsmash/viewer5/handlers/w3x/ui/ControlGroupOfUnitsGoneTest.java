package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

/** A control group whose hero a script took out of the game while it was alive. */
class ControlGroupOfUnitsGoneTest {
	private static RenderUnit member(final int gold, final boolean removed) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "goldCost", gold);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "abilities", new ArrayList<>());
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "removedFromGame", removed);
		final RenderUnit member = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(member, "simulationUnit", unit);
		return member;
	}

	@Test
	void aUnitThatIsGoneIsNoLongerOfTheGroup() {
		final RenderUnit gone = member(400, true);
		final RenderUnit here = member(100, false);
		assertSame(here.getSimulationUnit(), MeleeUIControlGroups.strongestUnit(List.of(gone, here)));
		assertNull(MeleeUIControlGroups.strongestUnit(List.of(gone)));

		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "scriptUiState", new ScriptUiState());
		TestObjects.set(ui, "war3MapViewer", viewer);
		TestObjects.set(ui, "unitView", new UnitFrameView(viewer));
		TestObjects.set(ui, "controlGroups", new ArrayList<>(List.of(new ArrayList<>(List.of(gone)))));
		final MeleeUIControlGroups groups = new MeleeUIControlGroups(ui);
		assertEquals(1, groups.livingCount(List.of(gone, here)));
		assertFalse(groups.selectControlGroup(0));
	}
}
