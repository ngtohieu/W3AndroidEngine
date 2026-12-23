package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/**
 * What a script is told of units and regions whose cells come and go under them: standing and walking units, regions that
 * overlap, one of the whole map, ones outside it, one of thousands of rects. The same in both languages and after a save.
 */
class RegionsBothWaysTest {
	private static final int END = 130;

	private static final String[] NATIVES = { "type region extends agent", "type rect extends agent",
			"type location extends agent", "type event extends agent", "type triggeraction extends handle",
			"native CreateRegion takes nothing returns region", "native RemoveRegion takes region r returns nothing",
			"native RegionAddRect takes region r, rect q returns nothing",
			"native RegionClearRect takes region r, rect q returns nothing",
			"native RegionAddCell takes region r, real x, real y returns nothing",
			"native RegionClearCell takes region r, real x, real y returns nothing",
			"native RegionAddCellAtLoc takes region r, location l returns nothing",
			"native RegionClearCellAtLoc takes region r, location l returns nothing",
			"native Location takes real x, real y returns location",
			"native IsUnitInRegion takes region r, unit u returns boolean",
			"native IsPointInRegion takes region r, real x, real y returns boolean",
			"native Rect takes real a, real b, real c, real d returns rect", "native RemoveRect takes rect r returns nothing",
			"native GetWorldBounds takes nothing returns rect",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr f returns event",
			"native GetTriggeringRegion takes nothing returns region", "native GetEnteringUnit takes nothing returns unit",
			"native GetLeavingUnit takes nothing returns unit",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native SetUnitUserData takes unit u, integer i returns nothing",
			"native GetUnitUserData takes unit u returns integer", "native GetUnitX takes unit u returns real",
			"native SetUnitPosition takes unit u, real x, real y returns nothing",
			"native SetUnitX takes unit u, real x returns nothing", "native ShowUnit takes unit u, boolean b returns nothing",
			"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
			"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
			"native R2I takes real r returns integer", "native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing", "" };

	private static String script() {
		return String.join("\n", NATIVES) + String.join("\n", "globals", "unit array who", "region array area",
				"integer step = 0", "endglobals", "function Number takes nothing returns integer", "local integer i = 1",
				"loop", "exitwhen i > 12 or area[i] == GetTriggeringRegion()", "set i = i + 1", "endloop", "return i",
				"endfunction", "function In takes nothing returns nothing",
				"call Say(\"unit \" + I2S(GetUnitUserData(GetEnteringUnit())) + \" enters \" + I2S(Number()))", "endfunction",
				"function Out takes nothing returns nothing",
				"call Say(\"unit \" + I2S(GetUnitUserData(GetLeavingUnit())) + \" leaves \" + I2S(Number()))", "endfunction",
				"function Watch takes integer i returns nothing", "local trigger t = CreateTrigger()",
				"set area[i] = CreateRegion()", "call TriggerRegisterEnterRegion(t, area[i], null)",
				"call TriggerAddAction(t, function In)", "set t = CreateTrigger()",
				"call TriggerRegisterLeaveRegion(t, area[i], null)", "call TriggerAddAction(t, function Out)", "endfunction",
				"function New takes integer i, real x, real y returns nothing",
				"set who[i] = CreateUnit(Player(0), 'x001', x, y, 0)", "call SetUnitUserData(who[i], i)", "endfunction",
				"function Has takes string what, integer i, integer u returns nothing",
				"if IsUnitInRegion(area[i], who[u]) then", "call Say(what + \": unit \" + I2S(u) + \" is in \" + I2S(i))", "else",
				"call Say(what + \": unit \" + I2S(u) + \" is not in \" + I2S(i))", "endif", "endfunction",
				"function Point takes string what, integer i, real x, real y returns nothing",
				"if IsPointInRegion(area[i], x, y) then", "call Say(what + \": in \" + I2S(i))", "else",
				"call Say(what + \": not in \" + I2S(i))", "endif", "endfunction",
				"function Many takes nothing returns nothing", "local integer i = 0", "local integer j", "local rect r", "loop",
				"exitwhen i >= 50", "set j = 0", "loop", "exitwhen j >= 50",
				"set r = Rect(1600 + i * 32, 1600 + j * 32, 1631 + i * 32, 1631 + j * 32)", "call RegionAddRect(area[8], r)",
				"call RemoveRect(r)", "set j = j + 1", "endloop", "set i = i + 1", "endloop", "endfunction",
				"function Tick takes nothing returns nothing", "set step = step + 1",
				// cells under a unit that stands
				"if step == 2 then", "call Has(\"without cells\", 1, 1)", "call RegionAddRect(area[1], Rect(900, 900, 1100, 1100))",
				"call Has(\"rect added\", 1, 1)", "elseif step == 6 then", "call Say(\"the unit moves inside\")",
				"call SetUnitPosition(who[1], 1010, 1000)", "elseif step == 8 then",
				"call RegionClearRect(area[1], Rect(960, 960, 1050, 1050))", "call Has(\"rect cleared\", 1, 1)",
				"elseif step == 10 then", "call Say(\"the unit moves in the hole\")", "call SetUnitPosition(who[1], 1000, 1000)",
				"elseif step == 12 then", "call RegionAddCell(area[1], 1000, 1000)",
				"call RegionAddCellAtLoc(area[1], Location(1000, 1000))", "call Has(\"cell added twice\", 1, 1)",
				"call SetUnitPosition(who[1], 1001, 1000)", "elseif step == 14 then", "call RegionClearCell(area[1], 1000, 1000)",
				"call RegionClearCellAtLoc(area[1], Location(1000, 1000))", "call Has(\"cell cleared once\", 1, 1)",
				"call SetUnitPosition(who[1], 1000, 1000)", "elseif step == 16 then",
				"call RegionAddRect(area[1], Rect(960, 960, 1050, 1050))", "call RegionClearRect(area[1], Rect(960, 960, 1050, 1050))",
				"call SetUnitPosition(who[1], 1002, 1000)", "call Say(\"added and cleared between two moves\")",
				// a unit that walks through three that overlap, one twice under it
				"elseif step == 20 then", "call IssuePointOrder(who[2], \"move\", 1500, 1300)",
				// hidden, killed, removed inside
				"elseif step == 70 then", "call SetUnitPosition(who[3], 1300, 1300)", "call SetUnitPosition(who[4], 1300, 1300)",
				"call SetUnitPosition(who[5], 1300, 1300)", "elseif step == 72 then", "call ShowUnit(who[3], false)",
				"call Has(\"hidden\", 3, 3)", "call KillUnit(who[4])", "call Has(\"dead\", 3, 4)", "call RemoveUnit(who[5])",
				"call Has(\"removed\", 3, 5)", "elseif step == 74 then", "call ShowUnit(who[3], true)", "call Has(\"shown\", 3, 3)",
				"call SetUnitPosition(who[3], 800, 2000)", "call SetUnitX(who[4], 800)", "call Has(\"removed\", 3, 5)",
				// all of the map and nothing of it
				"elseif step == 78 then", "call RegionAddRect(area[6], GetWorldBounds())", "call Has(\"whole map\", 6, 1)",
				"call SetUnitPosition(who[1], 3000, 600)", "call RegionAddRect(area[7], Rect(-90000, -90000, -80000, -80000))",
				"call Point(\"outside\", 7, -85000, -85000)", "call RegionAddCell(area[7], -85000, -85000)",
				"call RegionClearCell(area[7], 90000, 90000)", "call Point(\"outside\", 7, -85000, -85000)",
				"call Point(\"whole map\", 6, 90000, 90000)", "call Point(\"whole map\", 6, 0, 0)", "elseif step == 80 then",
				"call RegionClearCell(area[6], 3000, 600)", "call SetUnitPosition(who[1], 3001, 600)",
				"call SetUnitPosition(who[1], 3100, 600)", "elseif step == 82 then", "call RemoveRegion(area[6])",
				"call Has(\"region removed\", 6, 1)", "call SetUnitPosition(who[1], 3000, 600)",
				// 2500 rects
				"elseif step == 84 then", "call Many()", "call Has(\"rects\", 8, 1)", "call SetUnitPosition(who[1], 2000, 2000)",
				"elseif step == 86 then", "call IssuePointOrder(who[1], \"move\", 2300, 2000)", "elseif step == 100 then",
				"call RegionClearRect(area[8], Rect(1600, 1600, 3300, 3300))", "call Has(\"all cleared\", 8, 1)",
				"call SetUnitPosition(who[1], 2010, 2000)", "elseif step == 102 then", "call RegionAddCell(area[8], 3400, 700)",
				"call Point(\"a cell\", 8, 3400, 700)", "call Point(\"between\", 8, 2600, 1300)",
				"call SetUnitPosition(who[1], 3400, 700)", "elseif step == 104 then", "call RemoveUnit(who[1])", "elseif step == 108 then", "call Say(\"goes on\")", "endif", "endfunction",
				"function main takes nothing returns nothing", "local integer i = 1", "loop", "exitwhen i > 8", "call Watch(i)",
				"set i = i + 1", "endloop", "call New(1, 1000, 1000)", "call New(2, 700, 1300)", "call New(3, 2500, 900)",
				"call New(4, 2600, 900)", "call New(5, 2700, 900)", "call RegionAddRect(area[2], Rect(900, 1200, 1100, 1400))",
				"call RegionAddRect(area[2], Rect(1000, 1200, 1200, 1400))", "call RegionAddRect(area[3], Rect(1000, 1200, 1400, 1400))",
				"call RegionAddRect(area[4], Rect(1000, 1200, 1010, 1400))", "call RegionAddRect(area[4], Rect(1300, 1200, 1310, 1400))",
				"call RegionAddCell(area[5], 1200, 1300)", "call TimerStart(CreateTimer(), 0.05, true, function Tick)",
				"endfunction", "");
	}

	private static final String TOLD = String.join("\n",
			"2: without cells: unit 1 is not in 1",
			"2: rect added: unit 1 is in 1",
			"6: the unit moves inside",
			"6: unit 1 enters 1",
			"8: rect cleared: unit 1 is in 1",
			"10: the unit moves in the hole",
			"10: unit 1 leaves 1",
			"12: cell added twice: unit 1 is in 1",
			"12: unit 1 enters 1",
			"14: cell cleared once: unit 1 is in 1",
			"14: unit 1 leaves 1",
			"16: added and cleared between two moves",
			"34: unit 2 enters 2",
			"42: unit 2 enters 3",
			"42: unit 2 enters 4",
			"44: unit 2 leaves 4",
			"56: unit 2 enters 5",
			"58: unit 2 leaves 2",
			"58: unit 2 leaves 5",
			"63: unit 2 enters 4",
			"65: unit 2 leaves 4",
			"70: unit 3 enters 3",
			"70: unit 3 enters 4",
			"70: unit 4 enters 3",
			"70: unit 5 enters 3",
			"72: hidden: unit 3 is in 3",
			"72: dead: unit 4 is in 3",
			"72: removed: unit 5 is in 3",
			"72: unit 2 leaves 3",
			"74: shown: unit 3 is in 3",
			"74: removed: unit 5 is not in 3",
			"74: unit 3 leaves 3",
			"74: unit 3 leaves 4",
			"74: unit 4 leaves 3",
			"78: whole map: unit 1 is in 6",
			"78: outside: not in 7",
			"78: outside: not in 7",
			"78: whole map: not in 6",
			"78: whole map: in 6",
			"78: unit 1 enters 6",
			"78: unit 2 enters 6",
			"80: unit 1 leaves 6",
			"80: unit 1 enters 6",
			"82: region removed: unit 1 is not in 6",
			"84: rects: unit 1 is not in 8",
			"84: unit 1 enters 8",
			"100: all cleared: unit 1 is in 8",
			"100: unit 1 leaves 8",
			"102: a cell: in 8",
			"102: between: not in 8",
			"102: unit 1 enters 8",
			"108: goes on");

	@Test
	void whatTheRegionsTell() throws IOException {
		final ContinuedGame game = new ContinuedGame(new SameScriptBothWays.Told(script()));
		game.playTo(END);
		final String told = String.join("\n", game.said);
		game.close();
		assertEquals(TOLD, told);
	}

	@Test
	void theSameInLuaAndAfterASave() throws IOException {
		final String script = script();
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script), END, 3, 9, 13, 30, 73, 79, 85, 101);
	}
}
