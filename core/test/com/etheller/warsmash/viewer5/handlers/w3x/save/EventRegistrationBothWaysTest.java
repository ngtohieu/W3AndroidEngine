package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * What a script may do with the registration of an event: make it twice, for a unit that is dead or gone, for a player no
 * one plays; and change its triggers while the event runs. Told the same in both languages and after a save.
 */
class EventRegistrationBothWaysTest {
	private static final int END = 160;

	private static String script() {
		final StringBuilder text = new StringBuilder(EveryEventBothWaysTest.TYPES + EveryEventBothWaysTest.NATIVES);
		text.append(String.join("\n", "native RemoveDestructable takes destructable d returns nothing",
				"native GetOwningPlayer takes unit u returns player", "native RemoveRegion takes region r returns nothing",
				"native DisableTrigger takes trigger t returns nothing", "native EnableTrigger takes trigger t returns nothing",
				"native DestroyTrigger takes trigger t returns nothing",
				"native RemoveTriggerEvent takes trigger t, event e returns nothing",
				"native TriggerClearActions takes trigger t returns nothing",
				"native TriggerClearConditions takes trigger t returns nothing", "globals", "integer step = 0",
				"trigger array trg", "unit array who", "region array area", "event own = null", "item own2 = null", "destructable tree = null", "real watched = 0",
				"string log = \"\"", "endglobals",
				"function T takes nothing returns string", "local integer i = 1", "loop", "exitwhen i > 40",
				"if trg[i] == GetTriggeringTrigger() then", "return I2S(i)", "endif", "set i = i + 1", "endloop",
				"return \"?\"", "endfunction",
				"function Run takes nothing returns nothing",
				"call Say(T() + \" event \" + I2S(GetHandleId(GetTriggerEventId())) + \" unit \" + I2S(GetUnitUserData(GetTriggerUnit())))",
				"endfunction", "function Make takes integer i returns trigger", "set trg[i] = CreateTrigger()",
				"call TriggerAddAction(trg[i], function Run)", "return trg[i]", "endfunction",
				"function New takes integer i, integer p returns unit",
				"set who[i] = CreateUnit(Player(p), 'x001', 600 + i * 150, 900 + p * 150, 0)",
				"call SetUnitUserData(who[i], i)", "return who[i]", "endfunction",
				"function E takes integer i, unit u, integer e returns event",
				"return TriggerRegisterUnitEvent(trg[i], u, ConvertUnitEvent(e))", "endfunction",
				"function P takes integer i, integer p, integer e returns event",
				"return TriggerRegisterPlayerUnitEvent(trg[i], Player(p), ConvertPlayerUnitEvent(e), null)", "endfunction",
				"function None takes event e returns string", "if e == null then", "return \"no event\"", "endif",
				"return \"an event\"", "endfunction",
				// 5 to 9 listen to one death: 5 turns 6 off, 7 on, ends 8 and makes 20; 9 stays
				"function Changes takes nothing returns nothing", "call Say(\"5 changes the others\")",
				"call DisableTrigger(trg[6])", "call EnableTrigger(trg[7])", "call DestroyTrigger(trg[8])",
				"call Make(20)", "call E(20, who[5], UD)", "call E(20, who[6], UD)", "endfunction",
				"function EndsItself takes nothing returns nothing", "call Say(\"10 ends itself\")",
				"call DestroyTrigger(GetTriggeringTrigger())",
				"call Say(\"10 goes on with \" + I2S(GetUnitUserData(GetTriggerUnit())))", "call TriggerSleepAction(0.3)",
				"call Say(\"10 wakes with \" + I2S(GetUnitUserData(GetTriggerUnit())))", "endfunction",
				"function Second takes nothing returns nothing",
				"call Say(\"10 second action with \" + I2S(GetUnitUserData(GetTriggerUnit())))", "endfunction",
				"function DropsItsEvent takes nothing returns nothing", "call Say(\"11 drops its event\")",
				"call RemoveTriggerEvent(trg[11], own)", "endfunction", "function Never takes nothing returns boolean",
				"return false", "endfunction", "function ClosesItself takes nothing returns nothing",
				"call Say(\"12 closes itself\")", "call TriggerAddCondition(trg[12], Condition(function Never))",
				"call TriggerClearActions(trg[12])", "call TriggerAddAction(trg[12], function Run)", "endfunction",
				"function Opens takes nothing returns nothing", "call TriggerClearConditions(trg[12])", "endfunction",
				"function Tell takes nothing returns nothing", "set step = step + 1",
				"if step == 5 then", "call KillUnit(who[1])",
				"elseif step == 7 then", "call Say(\"on a dead unit \" + None(E(4, who[1], UD)))",
				"call Say(\"on a dead unit \" + None(E(4, who[1], UY)))", "call TriggerRegisterDeathEvent(trg[4], who[1])",
				"elseif step == 10 then", "call KillUnit(who[5])", "elseif step == 12 then", "call KillUnit(who[6])",
				"elseif step == 14 then", "call KillUnit(who[7])",
				"elseif step == 16 then", "call IssueImmediateOrder(who[8], \"stop\")",
				"call IssueImmediateOrder(who[8], \"holdposition\")",
				"elseif step == 18 then", "call IssueImmediateOrder(who[9], \"stop\")",
				"call IssueImmediateOrder(who[9], \"holdposition\")", "call Opens()",
				"call IssueImmediateOrder(who[9], \"stop\")",
				"elseif step == 20 then", "call SetUnitOwner(who[10], Player(1), true)", "elseif step == 22 then",
				"call KillUnit(who[10])", "elseif step == 24 then", "call KillUnit(who[11])",
				"elseif step == 30 then", "call RemoveUnit(who[12])", "call IssueImmediateOrder(who[12], \"stop\")",
				"call Say(\"removed \" + I2S(GetUnitTypeId(who[12])) + \" of \" + I2S(GetPlayerId(GetOwningPlayer(who[12]))))",
				"set own2 = CreateItem('xi01', 900, 1800)", "call SetItemUserData(own2, 6)", "call RemoveItem(own2)",
				"call Say(\"removed item \" + I2S(GetItemTypeId(own2)) + \" \" + I2S(GetItemUserData(own2)) + \" \" + R2S(GetWidgetLife(own2)))",
				"set tree = CreateDestructable('xt01', 3000, 3000, 0, 1, 0)", "call RemoveDestructable(tree)",
				"call Say(\"removed tree \" + R2S(GetWidgetLife(tree)))",
				"elseif step == 34 then", "call Say(\"on a gone unit \" + None(E(16, who[12], UD)))",
				"call Say(\"on a gone unit \" + None(TriggerRegisterDeathEvent(trg[16], who[12])))",
				"call Say(\"on a gone unit \" + None(TriggerRegisterUnitInRange(trg[16], who[12], 300, null)))",
				"call Say(\"on a gone unit \" + None(TriggerRegisterUnitStateEvent(trg[16], who[12], ConvertUnitState(0), ConvertLimitOp(0), 50)))",
				"call KillUnit(who[12])", "call SetUnitOwner(who[12], Player(1), true)",
				"call SetUnitState(who[12], ConvertUnitState(0), 10)", "call IssueImmediateOrder(who[12], \"stop\")",
				"call SetUnitPosition(who[12], 1000, 1000)",
				"call UnitDamageTarget(who[13], who[12], 50, false, false, null, null, null)",
				"elseif step == 40 then", "call SetUnitPosition(who[13], 2700, 2700)",
				"elseif step == 42 then", "call RemoveRegion(area[1])", "call SetUnitPosition(who[13], 1200, 2700)",
				"call Say(\"on a removed region \" + None(TriggerRegisterEnterRegion(trg[17], area[1], null)))",
				"call SetUnitPosition(who[13], 2700, 2700)",
				"elseif step == 46 then", "call SetPlayerState(Player(0), ConvertPlayerState(1), 900)",
				"call SetPlayerAlliance(Player(0), Player(1), ConvertAllianceType(1), true)",
				"call SetUnitState(who[13], ConvertUnitState(0), 60)", "call KillUnit(who[14])",
				"elseif step == 50 then", "set watched = 2", "set watched = 0", "call Say(\"goes on after the change\")", "endif", "endfunction",
				"function main takes nothing returns nothing", "local integer i = 1",
				// twice for the unit, twice for its player, once for its life
				"call New(1, 0)", "call Make(1)", "call E(1, who[1], UD)", "call E(1, who[1], UD)", "call Make(2)",
				"call P(2, 0, PD)", "call P(2, 0, PD)", "call Make(3)", "call TriggerRegisterDeathEvent(trg[3], who[1])",
				"call TriggerRegisterDeathEvent(trg[3], who[1])", "call Make(4)",
				"call New(5, 1)", "call New(6, 1)", "set trg[5] = CreateTrigger()", "call TriggerAddAction(trg[5], function Changes)",
				"call Make(6)", "call Make(7)", "call Make(8)", "call Make(9)", "set i = 5", "loop", "exitwhen i > 9",
				"call E(i, who[5], UD)", "set i = i + 1", "endloop", "call E(6, who[6], UD)", "call E(7, who[6], UD)",
				"call E(8, who[6], UD)", "call DisableTrigger(trg[7])",
				"call New(7, 1)", "set trg[10] = CreateTrigger()", "call TriggerAddAction(trg[10], function EndsItself)",
				"call TriggerAddAction(trg[10], function Second)", "call E(10, who[7], UD)", "call P(10, 1, PD)",
				"call New(8, 0)", "set trg[11] = CreateTrigger()", "call TriggerAddAction(trg[11], function DropsItsEvent)",
				"set own = E(11, who[8], UO)", "call New(9, 0)", "set trg[12] = CreateTrigger()",
				"call TriggerAddAction(trg[12], function ClosesItself)", "call E(12, who[9], UO)",
				"call New(10, 0)", "call Make(13)", "call E(13, who[10], UD)", "call P(13, 0, PD)", "call Make(14)",
				"call P(14, 1, PD)", "call P(14, 1, PO)", "call P(13, 0, PO)",
				"call Make(15)", "call Say(\"for a player not in use \" + None(P(15, 9, PD)))",
				"call Say(\"for a player not in use \" + None(TriggerRegisterPlayerStateEvent(trg[15], Player(9), ConvertPlayerState(1), ConvertLimitOp(4), 10)))",
				"call New(11, 9)", "call New(12, 0)", "call Make(16)", "set i = 52", "call New(13, 0)", "call New(14, 0)",
				"loop", "exitwhen i > 88", "call E(16, who[12], i)", "set i = i + 1", "endloop",
				"call TriggerRegisterUnitInRange(trg[16], who[12], 300, null)",
				"call TriggerRegisterUnitStateEvent(trg[16], who[12], ConvertUnitState(0), ConvertLimitOp(0), 50)",
				"call Make(17)", "set area[1] = CreateRegion()", "call RegionAddRect(area[1], Rect(2600, 2600, 2800, 2800))",
				"call TriggerRegisterEnterRegion(trg[17], area[1], null)", "call TriggerRegisterLeaveRegion(trg[17], area[1], null)",
				"call Make(18)", "call Say(\"no unit \" + None(E(18, null, UD)))", "call Say(\"no player \" + None(TriggerRegisterPlayerUnitEvent(trg[18], null, ConvertPlayerUnitEvent(PD), null)))",
				"call Say(\"no event id \" + None(TriggerRegisterUnitEvent(trg[18], who[14], null)))",
				"call Say(\"no trigger \" + None(TriggerRegisterUnitEvent(null, who[14], ConvertUnitEvent(UD))))",
				"call Make(21)", "call Say(\"no comparison \" + None(TriggerRegisterVariableEvent(trg[21], \"watched\", null, 1)))",
				"call Say(\"a comparison there is not \" + None(TriggerRegisterVariableEvent(trg[21], \"watched\", ConvertLimitOp(9), 1)))",
				"call Say(\"no such variable \" + None(TriggerRegisterVariableEvent(trg[21], \"unwatched\", ConvertLimitOp(2), 1)))",
				"call Say(\"no comparison \" + None(TriggerRegisterGameStateEvent(trg[21], ConvertFGameState(2), null, 13)))",
				"call Say(\"no comparison \" + None(TriggerRegisterPlayerStateEvent(trg[21], Player(0), ConvertPlayerState(1), null, 13)))",
				"call Say(\"no comparison \" + None(TriggerRegisterUnitStateEvent(trg[21], who[13], ConvertUnitState(0), null, 13)))",
				"call Make(19)", "call Say(\"a limit without a value \" + None(E(19, who[13], LU)))",
				"call Say(\"a limit without a value \" + None(TriggerRegisterPlayerEvent(trg[19], Player(0), ConvertPlayerEvent(LP))))",
				"call Say(\"a limit without a value \" + None(TriggerRegisterPlayerEvent(trg[19], Player(0), ConvertPlayerEvent(LA))))",
				"call Say(\"a limit without a value \" + None(P(19, 0, LP)))", "call Say(\"a limit without a value \" + None(P(19, 0, LA)))",
				"call TimerStart(CreateTimer(), 0.05, true, function Tell)", "endfunction", ""));
		return text.toString().replace(", UD)", ", " + id(JassGameEventsWar3.EVENT_UNIT_DEATH) + ")")
				.replace(", UY)", ", " + id(JassGameEventsWar3.EVENT_UNIT_DECAY) + ")")
				.replace(", UO)", ", " + id(JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER) + ")")
				.replace(", PD)", ", " + id(JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH) + ")")
				.replace("(PD)", "(" + id(JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH) + ")")
				.replace("(UD)", "(" + id(JassGameEventsWar3.EVENT_UNIT_DEATH) + ")")
				.replace(", PO)", ", " + id(JassGameEventsWar3.EVENT_PLAYER_UNIT_CHANGE_OWNER) + ")").replace("LU)", id(JassGameEventsWar3.EVENT_UNIT_STATE_LIMIT) + ")")
				.replace("LP)", id(JassGameEventsWar3.EVENT_PLAYER_STATE_LIMIT) + ")")
				.replace("LA)", id(JassGameEventsWar3.EVENT_PLAYER_ALLIANCE_CHANGED) + ")");
	}

	private static int id(final JassGameEventsWar3 event) {
		return event.getEventId();
	}

	private static final String TOLD = String.join("\n",
			"0: for a player not in use an event",
			"0: for a player not in use an event",
			"0: no unit an event",
			"0: no player no event",
			"0: no event id no event",
			"0: no trigger no event",
			"0: no comparison no event",
			"0: a comparison there is not no event",
			"0: no such variable an event",
			"0: no comparison no event",
			"0: no comparison no event",
			"0: no comparison an event",
			"0: a limit without a value an event",
			"0: a limit without a value an event",
			"0: a limit without a value an event",
			"0: a limit without a value an event",
			"0: a limit without a value an event",
			"0: 16 event 61 unit 10",
			"0: 16 event 61 unit 13",
			"0: 16 event 61 unit 14",
			"5: 3 event 89 unit 1",
			"5: 3 event 89 unit 1",
			"5: 2 event 20 unit 1",
			"5: 2 event 20 unit 1",
			"5: 13 event 20 unit 1",
			"5: 1 event 53 unit 1",
			"5: 1 event 53 unit 1",
			"7: on a dead unit an event",
			"7: on a dead unit an event",
			"10: 10 ends itself",
			"10: 10 goes on with 5",
			"10: 14 event 20 unit 5",
			"10: 5 changes the others",
			"10: 7 event 53 unit 5",
			"10: 9 event 53 unit 5",
			"12: 14 event 20 unit 6",
			"12: 7 event 53 unit 6",
			"12: 20 event 53 unit 6",
			"14: 14 event 20 unit 7",
			"16: 11 drops its event",
			"18: 12 closes itself",
			"18: 12 event 75 unit 9",
			"19: 10 wakes with 5",
			"19: 10 second action with 5",
			"20: 14 event " + JassGameEventsWar3.EVENT_PLAYER_UNIT_CHANGE_OWNER.getHandleId() + " unit 10",
			"21: 16 event 60 unit 12",
			"22: 14 event 20 unit 10",
			"22: 13 event 53 unit 10",
			"24: 15 event 20 unit 11",
			"30: 16 event 75 unit 12",
			"30: removed 2016423985 of 0",
			"30: removed item 0 0 0.000",
			"30: removed tree 0.000",
			"34: on a gone unit an event",
			"34: on a gone unit no event",
			"34: on a gone unit no event",
			"34: on a gone unit no event",
			"40: 17 event 5 unit 13",
			"42: on a removed region no event",
			"46: 2 event 20 unit 14",
			"46: 2 event 20 unit 14",
			"46: 13 event 20 unit 14",
			"46: 4 event 54 unit 1",
			"50: goes on after the change");

	@Test
	void whatTheTriggersAreTold() throws IOException {
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script()));
		game.playTo(END);
		assertEquals(TOLD, String.join("\n", game.said));
	}

	@Test
	void theSameInLuaAndAfterASave() throws IOException {
		final String script = script();
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script), END, 9, 15, 33, 41, 45);
	}
}
