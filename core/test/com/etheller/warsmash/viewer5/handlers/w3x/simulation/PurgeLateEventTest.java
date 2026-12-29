package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** The damaged events a Purge raises on its target. */
class PurgeLateEventTest extends SpellCastWorld {
	private int events;

	private void purge(final String id) throws Exception {
		setUp();
		learn(id, false);
		// Nobody hits the target with a weapon: only the Purge raises events.
		for (final CUnit unit : new CUnit[] { this.caster, this.friend, this.enemy }) {
			TestObjects.set(TestObjects.get(unit, "auto"), "autoAttack", false);
		}
		this.enemy.addEvent(new CWidgetEvent(null, this.enemy, null, JassGameEventsWar3.EVENT_UNIT_DAMAGED, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				PurgeLateEventTest.this.events++;
			}
		});
		this.events = 0;
		this.enemy.onSpellEffect(this.game, this.caster, this.ability);
	}

	@Test
	void theItemsPurgeRaisesAThirdOneThreeSecondsLater() throws Exception {
		purge("AIlp");
		assertEquals(2, this.events);
		steps(55);
		assertEquals(2, this.events);
		steps(10);
		assertEquals(3, this.events);
	}
}
