package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Registrations of events that went wrong, each in a script of a few lines, told the same in both languages. */
class EventRegistrationFaultsTest {
	private static final String START = EveryEventBothWaysTest.TYPES + EveryEventBothWaysTest.NATIVES + String.join("\n",
			"native RemoveTriggerEvent takes trigger t, event e returns nothing",
			"native GetOwningPlayer takes unit u returns player", "globals", "integer step = 0", "trigger trg = null",
			"unit who = null", "event own = null", "real watched = 0", "endglobals",
			"function Run takes nothing returns nothing", "call Say(\"event \" + I2S(GetHandleId(GetTriggerEventId())))",
			"endfunction", "");

	private static String told(final String registers, final String happens) throws IOException {
		final String script = START + String.join("\n", "function Tell takes nothing returns nothing", "set step = step + 1",
				"if step == 3 then", happens, "call Say(\"goes on\")", "endif", "endfunction",
				"function main takes nothing returns nothing",
				"set who = CreateUnit(Player(0), 'x001', 900, 900, 0)", "set trg = CreateTrigger()",
				"call TriggerAddAction(trg, function Run)", registers,
				"call TimerStart(CreateTimer(), 0.05, true, function Tell)", "endfunction", "");
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script), 8, 2);
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script));
		game.playTo(8);
		final String said = String.join("\n", game.said);
		game.close();
		return said;
	}

	/** Registered by the natives that take no limit, such an event has none to reach. */
	@Test
	void aLimitEventWithoutALimitNeverRuns() throws IOException {
		assertEquals("3: goes on", told("call TriggerRegisterUnitEvent(trg, who, ConvertUnitEvent(" + JassGameEventsWar3.EVENT_UNIT_STATE_LIMIT.getEventId() + "))\n"
				+ "call TriggerRegisterPlayerEvent(trg, Player(0), ConvertPlayerEvent("
				+ JassGameEventsWar3.EVENT_PLAYER_STATE_LIMIT.getEventId() + "))\n"
				+ "call TriggerRegisterPlayerEvent(trg, Player(0), ConvertPlayerEvent("
				+ JassGameEventsWar3.EVENT_PLAYER_ALLIANCE_CHANGED.getEventId() + "))",
				"call SetUnitState(who, ConvertUnitState(0), 60)\ncall SetPlayerState(Player(0), ConvertPlayerState(1), 900)\n"
						+ "call SetPlayerAlliance(Player(0), Player(1), ConvertAllianceType(1), true)"));
	}

	@Test
	void aRemovedUnitIsThereUntilTheStepEnds() throws IOException {
		assertEquals("3: event 75\n3: x001 of 0\n3: goes on", told(
				"call TriggerRegisterUnitEvent(trg, who, ConvertUnitEvent(75))",
				"call RemoveUnit(who)\ncall IssueImmediateOrder(who, \"stop\")\nif GetUnitTypeId(who) == 'x001' then\n"
						+ "call Say(\"x001 of \" + I2S(GetPlayerId(GetOwningPlayer(who))))\nendif"));
	}

	@Test
	void aRemovedEventRunsNoMore() throws IOException {
		assertEquals("3: event 75\n3: goes on", told("set own = TriggerRegisterUnitEvent(trg, who, ConvertUnitEvent(75))",
				"call IssueImmediateOrder(who, \"stop\")\ncall RemoveTriggerEvent(trg, own)\n"
						+ "call IssueImmediateOrder(who, \"holdposition\")"));
	}

	@Test
	void aVariableEventWithoutAComparisonEndsNoThread() throws IOException {
		assertEquals("3: goes on", told("call TriggerRegisterVariableEvent(trg, \"watched\", null, 1)",
				"set watched = 2"));
	}
}
