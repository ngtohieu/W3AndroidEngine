package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

class ControlGroupPassengerTest {
	private static RenderUnit member() {
		final RenderUnit member = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(member, "simulationUnit", TestObjects.allocate(CUnit.class));
		return member;
	}

	@Test
	void whoIsInsideATransportIsNotSelectedWithItsGroup() {
		final RenderUnit outside = member();
		final RenderUnit inside = member();
		final List<RenderUnit> group = new ArrayList<>(List.of(inside, outside));
		final War3ID id = War3ID.fromString("Sch3");
		final CAbilityCargoHold hold = new CAbilityCargoHold(1, id, id, 8, 0.5f, 100f, EnumSet.of(CTargetType.GROUND));
		hold.addUnit(TestObjects.allocate(CUnit.class), inside.getSimulationUnit());
		assertEquals(List.of(outside), MeleeUIControlGroups.selectable(group));
		assertEquals(2, group.size());
		hold.removeUnit(inside.getSimulationUnit());
		assertEquals(List.of(inside, outside), MeleeUIControlGroups.selectable(group));
	}
}
