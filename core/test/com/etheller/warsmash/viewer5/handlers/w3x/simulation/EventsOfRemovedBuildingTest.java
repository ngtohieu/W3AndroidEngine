package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.event.ABWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

class EventsOfRemovedBuildingTest {
	/** An upgrade that waits for the end of a building's construction listens to it with no trigger of a script. */
	@Test
	void aBuildingAnAbilityListensToCanBeRemoved() {
		final ProductionTestGame game = ProductionTestGame.create();
		final CUnit building = game.addBuilding(ProductionTestGame.TOWN_HALL);
		final Map<String, Object> store = new HashMap<>();
		final ABWidgetEvent waiting = new ABWidgetEvent(game, building, store, 0, building,
				JassGameEventsWar3.EVENT_UNIT_CONSTRUCT_FINISH, null, null);
		building.addEvent(waiting);
		final List<String> letGo = new ArrayList<>();
		final Trigger trigger = new Trigger() {
			@Override
			public void eventGone() {
				letGo.add("once");
			}
		};
		final CWidgetEvent ofScript = new CWidgetEvent(null, building, trigger,
				JassGameEventsWar3.EVENT_UNIT_CONSTRUCT_CANCEL, null);
		building.addEvent(ofScript);
		game.removeUnit(building);
		TestObjects.call(game, "finishAddingNewUnits", new Class<?>[0]);

		assertTrue(building.isRemovedFromGame());
		assertEquals(List.of("once"), letGo);
		assertTrue(ofScript.isGone());
		// The ability can still let go of its event afterwards.
		waiting.remove();
	}
}
