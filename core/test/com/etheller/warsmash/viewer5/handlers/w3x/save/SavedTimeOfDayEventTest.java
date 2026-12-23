package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.scope.variableevent.VariableEvent;
import com.etheller.warsmash.testing.TestObjects;

/** A trigger's time of day event of a save from before it had a timer still loads, and waits for its moment. */
class SavedTimeOfDayEventTest {
	private static final String EVENT_CLASS = "com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation$TimeOfDayVariableEvent";

	private static VariableEvent event(final CLimitOp op, final double limit) throws Exception {
		final VariableEvent event = (VariableEvent) TestObjects.allocate(Class.forName(EVENT_CLASS));
		TestObjects.set(event, "trigger", new Trigger());
		TestObjects.set(event, "limitOp", op);
		TestObjects.set(event, "doubleValue", limit);
		return event;
	}

	@Test
	void anEventWithoutATimerLoads() throws Exception {
		final VariableEvent saved = event(CLimitOp.EQUAL, 9.02);
		final VariableEvent loaded = event(CLimitOp.LESS_THAN, 1);
		InPlaceOldSave.of(saved, "event").without(saved.getClass(), "crossing", "registeredOnLimit").loadInto(loaded,
				"event");
		assertEquals(CLimitOp.EQUAL, loaded.getLimitOp());
		assertEquals(9.02, loaded.getDoubleValue());
		assertNotNull(loaded.getTrigger());
		assertNull(TestObjects.get(loaded, "crossing"));
		assertEquals(false, TestObjects.get(loaded, "registeredOnLimit"));
	}
}
