package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** One object a script gets under two types: Lua has one value for it, which has to fit wherever JASS takes it. */
class HandleTypesBothWaysTest {
	/** The game's own unit dies: the trigger tells of a widget first, then of the unit. */
	@Test
	void aUnitFirstSeenAsAWidgetIsAUnit() throws IOException {
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(String.join("\n",
				"native TriggerRegisterPlayerUnitEvent takes trigger t, player p, playerunitevent e, boolexpr f returns event",
				"native ConvertPlayerUnitEvent takes integer i returns playerunitevent",
				"native GetTriggerWidget takes nothing returns widget", "native GetTriggerUnit takes nothing returns unit",
				"native GetUnitTypeId takes unit u returns integer", "native GetWidgetX takes widget w returns real",
				"native SetUnitUserData takes unit u, integer i returns nothing",
				"native GetUnitUserData takes unit u returns integer", "globals", "widget seen = null", "endglobals",
				"function Died takes nothing returns nothing", "set seen = GetTriggerWidget()",
				"call Say(\"at \" + R2S(GetWidgetX(seen)))", "call Say(\"type \" + I2S(GetUnitTypeId(GetTriggerUnit())))",
				"call SetUnitUserData(GetTriggerUnit(), 6)", "call Say(\"data \" + I2S(GetUnitUserData(GetTriggerUnit())))",
				"if seen == GetTriggerUnit() then", "call Say(\"the same\")", "endif", "endfunction",
				"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
				"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(20), null)",
				"call TriggerAddAction(t, function Died)", "endfunction", "")) {
			@Override
			void before(final int step, final ContinuedGame game) {
				if (step == 1) {
					game.place("x001", 0, 300, 300);
				}
				else if (step == 2) {
					game.unit("x001", 0, 0).kill(game.game);
				}
			}
		}, 4, 1, 2, 3);
	}

	/** The numbers of the events are shared by the types of events. */
	@Test
	void oneNumberIsAnEventOfEveryKind() throws IOException {
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(String.join("\n",
				"type gameevent extends eventid", "type unitevent extends eventid",
				"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
				"native ConvertGameEvent takes integer i returns gameevent",
				"native ConvertUnitEvent takes integer i returns unitevent",
				"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
				"native TriggerSleepAction takes real r returns nothing",
				"native ExecuteFunc takes string f returns nothing", "globals", "gameevent first = ConvertGameEvent(53)",
				"unitevent second = ConvertUnitEvent(53)", "eventid any = null", "endglobals",
				"function Tell takes unit u returns nothing",
				"call Say(I2S(GetHandleId(TriggerRegisterUnitEvent(CreateTrigger(), u, second))))",
				"set any = first", "if any == second then", "call Say(\"the same\")", "endif",
				"call Say(I2S(GetHandleId(first)) + \" \" + I2S(GetHandleId(second)))", "endfunction",
				"function Later takes nothing returns nothing", "local unit u = CreateUnit(Player(0), 'x001', 100, 100, 0)",
				"call Tell(u)", "call TriggerSleepAction(0.2)", "call Tell(u)", "endfunction",
				"function main takes nothing returns nothing", "call ExecuteFunc(\"Later\")", "endfunction", "")), 6, 1);
	}
}
