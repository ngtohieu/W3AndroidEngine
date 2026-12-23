package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/**
 * Maps register every unit they make with one trigger that stays for the whole game. A unit that is gone must not stay in
 * memory for that, nor its registrations with the trigger.
 */
class EventsOfGoneUnitsTest {
	private static final int UNITS = 200;

	private static String script(final String leave) {
		return EveryEventBothWaysTest.TYPES + EveryEventBothWaysTest.NATIVES + String.join("\n",
				"native DestroyTrigger takes trigger t returns nothing", "globals", "integer step = 0", "trigger trg = null",
				"unit array who", "event array kept", "endglobals", "function Run takes nothing returns nothing",
				"call Say(\"event of \" + I2S(GetUnitUserData(GetTriggerUnit())))", "endfunction",
				"function Make takes integer i returns nothing",
				"local unit u = CreateUnit(Player(0), 'x001', 400 + 100 * (i - i / 20 * 20), 400 + 100 * (i / 20), 0)",
				"call SetUnitUserData(u, i)",
				"set kept[i] = TriggerRegisterUnitEvent(trg, u, ConvertUnitEvent("
						+ JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER.getEventId() + "))",
				"call TriggerRegisterUnitStateEvent(trg, u, ConvertUnitState(0), ConvertLimitOp(0), 1)",
				"call TriggerRegisterUnitInRange(trg, u, 10, null)", "call TriggerRegisterDeathEvent(trg, u)",
				"set who[i] = u", "set u = null", "endfunction",
				"function Tell takes nothing returns nothing", "local integer i = 1", "set step = step + 1",
				"if step == 5 then", "loop", "exitwhen i > " + UNITS, leave, "set who[i] = null", "set i = i + 1", "endloop",
				"elseif step == 30 then", "call IssueImmediateOrder(who[0], \"stop\")", "call DestroyTrigger(trg)",
				"call IssueImmediateOrder(who[0], \"holdposition\")", "endif", "endfunction",
				"function main takes nothing returns nothing", "local integer i = 0", "set trg = CreateTrigger()",
				"call TriggerAddAction(trg, function Run)", "loop", "exitwhen i > " + UNITS, "call Make(i)",
				"set i = i + 1", "endloop", "call TimerStart(CreateTimer(), 0.05, true, function Tell)", "endfunction", "");
	}

	private static void nothingIsKept(final boolean lua) throws IOException {
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script("call RemoveUnit(who[i])")) {
			@Override
			boolean inLua() {
				return lua;
			}
		});
		game.playTo(3);
		final List<WeakReference<CUnit>> units = new ArrayList<>();
		for (final CUnit unit : game.game.getUnits()) {
			units.add(new WeakReference<>(unit));
		}
		assertEquals(UNITS + 1, units.size());
		game.playTo(20);
		// The one that stays, and the last one a search of the map was made for.
		assertTrue(held(units) <= 2);
		game.playTo(40);
		assertEquals("30: event of 0", String.join("\n", game.said));
		game.close();
	}

	private static int held(final List<WeakReference<CUnit>> units) {
		int held = 0;
		for (int i = 0; i < 10; i++) {
			System.gc();
			held = 0;
			for (final WeakReference<CUnit> unit : units) {
				held += unit.get() == null ? 0 : 1;
			}
			if (held <= 2) {
				break;
			}
		}
		return held;
	}

	@Test
	void removedUnitsLeaveMemoryInJass() throws IOException {
		nothingIsKept(false);
	}

	@Test
	void removedUnitsLeaveMemoryInLua() throws IOException {
		nothingIsKept(true);
	}

	/** An event an ability made belongs to no trigger; the ability may register it again when the unit is gone. */
	@Test
	void anEventWithoutATriggerKeepsItsUnit() throws IOException {
		final ContinuedGame game = new ContinuedGame(
				new SameScriptBothWays.Told(script("call RemoveUnit(who[i])")));
		game.playTo(3);
		final CUnit unit = game.game.getUnits().get(5);
		final CWidgetEvent event = new CWidgetEvent(game.game.getGlobalScope(), unit, null,
				JassGameEventsWar3.EVENT_WIDGET_DEATH, null);
		unit.addEvent(event);
		game.playTo(20);
		assertTrue(unit.isRemovedFromGame());
		assertSame(unit, event.getWidget());
		event.remove();
		game.close();
	}
}
