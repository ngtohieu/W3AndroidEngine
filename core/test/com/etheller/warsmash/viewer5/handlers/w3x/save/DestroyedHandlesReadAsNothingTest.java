package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Measured on 1.29: a variable that holds a destroyed group, force, timer, location, rect, region or trigger is not
 * equal to null, but the natives read it as nothing, at once and for as long as it is held.
 */
class DestroyedHandlesReadAsNothingTest {
	private static final String SCRIPT = String.join("\n", "type group extends agent", "type force extends agent",
			"type location extends agent", "type rect extends agent", "type region extends agent",
			"type event extends agent", "type triggeraction extends handle", "type triggercondition extends handle",
			"type conditionfunc extends boolexpr",
			"native CreateUnit takes player p, integer i, real x, real y, real f returns unit",
			"native CreateGroup takes nothing returns group", "native GroupAddUnit takes group g, unit u returns boolean",
			"native IsUnitInGroup takes unit u, group g returns boolean", "native FirstOfGroup takes group g returns unit",
			"native ForGroup takes group g, code c returns nothing", "native DestroyGroup takes group g returns nothing",
			"native CreateForce takes nothing returns force", "native ForceAddPlayer takes force f, player p returns nothing",
			"native IsPlayerInForce takes player p, force f returns boolean",
			"native ForForce takes force f, code c returns nothing", "native DestroyForce takes force f returns nothing",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean b, code c returns nothing",
			"native TimerGetRemaining takes timer t returns real", "native TimerGetTimeout takes timer t returns real",
			"native DestroyTimer takes timer t returns nothing", "native Location takes real x, real y returns location",
			"native GetLocationX takes location l returns real", "native GetLocationY takes location l returns real",
			"native RemoveLocation takes location l returns nothing",
			"native Rect takes real a, real b, real c, real d returns rect", "native GetRectMinX takes rect r returns real",
			"native GetRectMaxY takes rect r returns real", "native GetRectCenterX takes rect r returns real",
			"native RemoveRect takes rect r returns nothing", "native CreateRegion takes nothing returns region",
			"native RegionAddCell takes region r, real x, real y returns nothing",
			"native IsPointInRegion takes region r, real x, real y returns boolean",
			"native IsUnitInRegion takes region r, unit u returns boolean",
			"native RemoveRegion takes region r returns nothing",
			"native Condition takes code c returns conditionfunc",
			"native TriggerAddCondition takes trigger t, boolexpr b returns triggercondition",
			"native TriggerEvaluate takes trigger t returns boolean", "native TriggerExecute takes trigger t returns nothing",
			"native IsTriggerEnabled takes trigger t returns boolean",
			"native GetTriggerExecCount takes trigger t returns integer",
			"native GetTriggerEvalCount takes trigger t returns integer",
			"native DestroyTrigger takes trigger t returns nothing",
			"native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event",
			"native TriggerSleepAction takes real r returns nothing", "globals", "unit walker", "group units",
			"force players", "timer clock", "location place", "rect area", "region cells", "trigger host",
			"integer runs = 0", "endglobals", "function Truth takes boolean b returns string", "if b then",
			"return \"true\"", "endif", "return \"false\"", "endfunction", "function Run takes nothing returns nothing",
			"set runs = runs + 1", "endfunction", "function Yes takes nothing returns boolean", "return true",
			"endfunction", "function Read takes string when returns nothing",
			"call Say(when + \" held \" + Truth(units != null and players != null and clock != null and place != null and area != null and cells != null and host != null))",
			"set runs = 0", "call ForGroup(units, function Run)",
			"call Say(when + \" group \" + Truth(IsUnitInGroup(walker, units)) + \" \" + Truth(FirstOfGroup(units) == null) + \" \" + I2S(runs))",
			"set runs = 0", "call ForForce(players, function Run)",
			"call Say(when + \" force \" + Truth(IsPlayerInForce(Player(0), players)) + \" \" + I2S(runs))",
			"call Say(when + \" timer \" + Truth(TimerGetRemaining(clock) == 0) + \" \" + R2S(TimerGetTimeout(clock)))",
			"call Say(when + \" location \" + R2S(GetLocationX(place)) + \" \" + R2S(GetLocationY(place)))",
			"call Say(when + \" rect \" + R2S(GetRectMinX(area)) + \" \" + R2S(GetRectMaxY(area)) + \" \" + R2S(GetRectCenterX(area)))",
			"call Say(when + \" region \" + Truth(IsPointInRegion(cells, 900, 900)) + \" \" + Truth(IsUnitInRegion(cells, walker)))",
			"set runs = 0", "call TriggerExecute(host)",
			"call Say(when + \" trigger \" + Truth(IsTriggerEnabled(host)) + \" \" + Truth(TriggerEvaluate(host)) + \" \" + I2S(GetTriggerExecCount(host)) + \" \" + I2S(runs))",
			"endfunction", "function Main takes nothing returns nothing", "set units = CreateGroup()",
			"call GroupAddUnit(units, walker)", "set players = CreateForce()", "call ForceAddPlayer(players, Player(0))",
			"set clock = CreateTimer()", "call TimerStart(clock, 70, false, null)", "set place = Location(300, 400)",
			"set area = Rect(100, 200, 300, 400)", "set cells = CreateRegion()", "call RegionAddCell(cells, 900, 900)",
			"set host = CreateTrigger()", "call TriggerAddCondition(host, Condition(function Yes))",
			"call TriggerAddAction(host, function Run)", "call TriggerSleepAction(0)", "call Read(\"before\")",
			"call DestroyGroup(units)", "call DestroyForce(players)", "call DestroyTimer(clock)",
			"call RemoveLocation(place)", "call RemoveRect(area)", "call RemoveRegion(cells)", "call DestroyTrigger(host)",
			"call Read(\"at once\")", "call TriggerSleepAction(0)", "call Read(\"later\")", "call TriggerSleepAction(1)",
			"call Read(\"long after\")", "endfunction", "function main takes nothing returns nothing",
			"local trigger t = CreateTrigger()", "set walker = CreateUnit(Player(0), 'x001', 900, 900, 0)",
			"call TriggerRegisterTimerEvent(t, 0.1, false)", "call TriggerAddAction(t, function Main)", "set t = null",
			"endfunction", "");

	private static final String[] BEFORE = { "held true", "group true false 1", "force true 1", "timer false 70.000",
			"location 300.000 400.000", "rect 100.000 400.000 200.000", "region true true", "trigger true true 1 1" };
	private static final String[] AFTER = { "held true", "group false true 0", "force false 0", "timer true 0.000",
			"location 0.000 0.000", "rect 0.000 0.000 0.000", "region false false", "trigger false false 0 0" };

	private static final class Story extends ContinuedGame.Story {
		private final boolean lua;

		Story(final boolean lua) {
			this.lua = lua;
		}

		@Override
		boolean inLua() {
			return this.lua;
		}

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER;
		}

		@Override
		String script() {
			return SCRIPT;
		}
	}

	private static void check(final boolean lua) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story(lua));
		game.playTo(40);
		game.close();
		final List<String> expected = new ArrayList<>();
		for (final String when : new String[] { "before", "at once", "later", "long after" }) {
			for (final String line : when.equals("before") ? BEFORE : AFTER) {
				expected.add(when + " " + line);
			}
		}
		final List<String> said = new ArrayList<>();
		for (final String line : game.said) {
			said.add(line.substring(line.indexOf(' ') + 1));
		}
		assertEquals(String.join("\n", expected), String.join("\n", said));
		assertEquals("", ContinuedGame.differences(new Story(lua), 1, 25, 1, 40));
	}

	@Test
	void everyNativeReadsThemAsNothing() throws IOException {
		check(false);
	}

	@Test
	void everyNativeReadsThemAsNothingInLua() throws IOException {
		check(true);
	}
}
