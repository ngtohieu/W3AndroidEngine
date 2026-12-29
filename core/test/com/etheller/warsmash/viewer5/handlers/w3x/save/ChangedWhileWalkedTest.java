package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.util.War3ID;

/**
 * Filters and actions that change what is being walked: a script that enumerates units, players, items and trees, and
 * hears of units in regions and in range, while each callback at random removes, kills, makes, moves, hides or gives
 * away the thing it is asked about or another one, destroys the group, the force, the rect, the region or the trigger
 * in use, or starts another walk. Nothing may be met twice in one walk, an event may not come twice, and the game goes
 * on the same from a save.
 */
@NoSurvivedErrors.Expected("Natives of the interface in a world without one")
class ChangedWhileWalkedTest {
	static final class Changes extends ContinuedGameTest.Scripted {
		private final boolean makesTrees;

		/** @param makesTrees whether the script makes trees; this game cannot load those, a real one makes them again first */
		Changes(final boolean makesTrees) {
			super("type destructable extends widget", "globals", "boolean makesTrees = " + makesTrees, "endglobals",
					"native GroupClear takes group g returns nothing",
					"native GroupRemoveUnit takes group g, unit u returns boolean",
					"native FirstOfGroup takes group g returns unit", "native IsUnitInGroup takes unit u, group g returns boolean",
					"native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing",
					"native GroupEnumUnitsInRange takes group g, real x, real y, real r, boolexpr f returns nothing",
					"native GroupEnumUnitsInRangeCounted takes group g, real x, real y, real r, boolexpr f, integer n returns nothing",
					"native GroupEnumUnitsOfType takes group g, string name, boolexpr f returns nothing",
					"native GroupEnumUnitsSelected takes group g, player p, boolexpr f returns nothing",
					"native BlzGroupAddGroupFast takes group a, group b returns integer",
					"native BlzGroupRemoveGroupFast takes group a, group b returns integer",
					"native ForForce takes force f, code c returns nothing",
					"native ForceEnumPlayers takes force f, boolexpr b returns nothing",
					"native ForceEnumAllies takes force f, player p, boolexpr b returns nothing",
					"native ForceEnumEnemies takes force f, player p, boolexpr b returns nothing",
					"native ForceRemovePlayer takes force f, player p returns nothing",
					"native DestroyForce takes force f returns nothing", "native GetEnumPlayer takes nothing returns player",
					"native GetFilterPlayer takes nothing returns player", "native GetPlayerId takes player p returns integer",
					"native SetUnitPosition takes unit u, real x, real y returns nothing",
					"native SetUnitX takes unit u, real x returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean c returns nothing",
					"native ShowUnit takes unit u, boolean b returns nothing",
					"native SetUnitUserData takes unit u, integer i returns nothing",
					"native GetUnitUserData takes unit u returns integer",
					"native SelectUnit takes unit u, boolean b returns nothing",
					"native CreateItem takes integer id, real x, real y returns item",
					"native RemoveItem takes item i returns nothing",
					"native SetItemPosition takes item i, real x, real y returns nothing",
					"native SetItemUserData takes item i, integer d returns nothing",
					"native GetItemUserData takes item i returns integer",
					"native UnitAddItem takes unit u, item i returns boolean",
					"native EnumItemsInRect takes rect r, boolexpr b, code c returns nothing",
					"native GetFilterItem takes nothing returns item", "native GetEnumItem takes nothing returns item",
					"native CreateDestructable takes integer id, real x, real y, real f, real s, integer v returns destructable",
					"native RemoveDestructable takes destructable d returns nothing",
					"native KillDestructable takes destructable d returns nothing",
					"native EnumDestructablesInRect takes rect r, boolexpr b, code c returns nothing",
					"native GetFilterDestructable takes nothing returns destructable",
					"native GetEnumDestructable takes nothing returns destructable",
					"native RemoveRect takes rect r returns nothing",
					"native SetRect takes rect r, real a, real b, real c, real d returns nothing",
					"native DestroyBoolExpr takes boolexpr b returns nothing",
					"native SaveGroupHandle takes hashtable h, integer a, integer b, group g returns boolean",
					"native LoadGroupHandle takes hashtable h, integer a, integer b returns group",
					"native RemoveSavedHandle takes hashtable h, integer a, integer b returns nothing",
					"native FlushChildHashtable takes hashtable h, integer a returns nothing",
					"native RemoveRegion takes region r returns nothing",
					"native RegionClearRect takes region r, rect q returns nothing",
					"native GetTriggeringRegion takes nothing returns region",
					"native GetTriggeringTrigger takes nothing returns trigger", "native GetUnitY takes unit u returns real",
					"native DisableTrigger takes trigger t returns nothing",
					"native Transform takes unit u, integer id returns nothing",
					"native GetUnitTypeId takes unit u returns integer", "globals", "unit array units", "integer serial = 0",
					"item array items", "integer itemSerial = 0", "destructable array trees", "integer treeSerial = 0",
					"hashtable seen", "hashtable inside", "integer walks = 0", "integer walk = 0", "integer depth = 0",
					"integer met = 0", "integer calls = 0", "group walked", "group kept", "force players", "rect area",
					"boolexpr filter", "boolexpr second", "region array zones", "trigger array changers", "trigger array near",
					"unit hero", "integer rounds = 0", "integer transformed = 0", "integer zoneSerial = 0", "endglobals",
					"function X takes nothing returns real", "return 700.0 + GetRandomInt(0, 25) * 48", "endfunction",
					"function Any takes nothing returns unit", "return units[GetRandomInt(1, 24)]", "endfunction",
					"function NewUnit takes integer i returns nothing",
					"set units[i] = CreateUnit(Player(GetRandomInt(0, 1)), 'x001', X(), X(), 0)", "set serial = serial + 1",
					"call SetUnitUserData(units[i], serial)", "endfunction",
					"function Once takes string what, integer id, integer stamp returns nothing", "set met = met + 1",
					"set calls = calls + id * met", "if LoadInteger(seen, stamp, id) == 1 then",
					"call Say(\"TWICE \" + what + \" \" + I2S(id))", "endif", "call SaveInteger(seen, stamp, id, 1)", "endfunction",
					"function Begin takes nothing returns integer", "set walks = walks + 1", "set depth = depth + 1",
					"return walks", "endfunction", "function End takes integer outer returns nothing",
					"call FlushChildHashtable(seen, walk)", "set walk = outer", "set depth = depth - 1", "endfunction",
					"function Change takes unit u returns nothing", "local integer what = GetRandomInt(0, 24)",
					"local integer outer = walk", "local group g", "if what == 0 then", "call RemoveUnit(u)",
					"elseif what == 1 then", "call KillUnit(u)", "elseif what == 2 then", "call RemoveUnit(Any())",
					"elseif what == 3 then", "call KillUnit(Any())", "elseif what == 4 then", "call NewUnit(GetRandomInt(1, 24))",
					"elseif what == 5 then", "call SetUnitPosition(u, X(), X())", "elseif what == 6 then",
					"call SetUnitX(Any(), X())", "elseif what == 7 then", "call SetUnitOwner(u, Player(GetRandomInt(0, 1)), true)",
					"elseif what == 8 then", "call SetUnitOwner(Any(), Player(GetRandomInt(0, 1)), true)", "elseif what == 9 then",
					"call ShowUnit(Any(), false)", "elseif what == 10 then", "call ShowUnit(Any(), true)", "elseif what == 11 then",
					"call GroupClear(walked)", "elseif what == 12 then", "call GroupAddUnit(walked, Any())",
					"elseif what == 13 then", "call GroupRemoveUnit(walked, u)", "elseif what == 14 then",
					"call GroupRemoveUnit(walked, Any())", "elseif what == 15 then", "call DestroyGroup(walked)",
					"set walked = CreateGroup()", "elseif what == 16 then", "call BlzGroupAddGroupFast(walked, walked)",
					"call BlzGroupAddGroupFast(kept, walked)", "elseif what == 17 then",
					"call BlzGroupRemoveGroupFast(walked, kept)", "elseif what == 18 then",
					"call SetRect(area, X(), X(), X(), X())", "elseif what == 19 then", "call RemoveRect(area)",
					"set area = Rect(500, 500, 2200, 2200)", "elseif what == 20 then", "call SaveGroupHandle(seen, 0, 0, walked)",
					"call RemoveSavedHandle(seen, 0, 0)", "elseif what == 21 and depth < 3 then", "set walk = Begin()",
					"call GroupEnumUnitsInRect(walked, area, filter)", "call End(outer)", "elseif what == 22 and depth < 3 then",
					"set g = CreateGroup()", "set walk = Begin()", "call GroupEnumUnitsInRange(g, X(), X(), 500, filter)",
					"call End(outer)", "call DestroyGroup(g)", "set g = null", "elseif what == 23 then",
					"call Transform(u, 'x004')", "set transformed = transformed + 1", "if GetUnitTypeId(u) != 'x004' then",
					"call Say(\"not transformed\")", "endif", "endif", "endfunction",
					"function UnitFilter takes nothing returns boolean",
					"call Once(\"unit\", GetUnitUserData(GetFilterUnit()), walk)", "call Change(GetFilterUnit())",
					"return GetRandomInt(0, 3) > 0", "endfunction", "function UnitEach takes nothing returns nothing",
					"call Once(\"each\", GetUnitUserData(GetEnumUnit()), walk)", "call Change(GetEnumUnit())", "endfunction",
					"function PlayerChange takes player p returns nothing", "local integer what = GetRandomInt(0, 9)",
					"if what == 0 then", "call ForceRemovePlayer(players, p)", "elseif what == 1 then", "call ForceClear(players)",
					"elseif what == 2 then", "call DestroyForce(players)", "set players = CreateForce()", "elseif what == 3 then",
					"call ForceAddPlayer(players, Player(GetRandomInt(0, 11)))", "endif", "endfunction",
					"function PlayerFilter takes nothing returns boolean",
					"call Once(\"player\", GetPlayerId(GetFilterPlayer()) + 1, walk)", "call PlayerChange(GetFilterPlayer())",
					"return true", "endfunction", "function PlayerEach takes nothing returns nothing",
					"call Once(\"forforce\", GetPlayerId(GetEnumPlayer()) + 1, walk)", "call PlayerChange(GetEnumPlayer())",
					"endfunction", "function NewItem takes integer i returns nothing",
					"set items[i] = CreateItem('xi01', X(), X())", "set itemSerial = itemSerial + 1",
					"call SetItemUserData(items[i], itemSerial)", "endfunction", "function ItemChange takes item i returns nothing",
					"local integer what = GetRandomInt(0, 9)", "if what == 0 then", "call RemoveItem(i)", "elseif what == 1 then",
					"call RemoveItem(items[GetRandomInt(1, 16)])", "elseif what == 2 then", "call NewItem(GetRandomInt(1, 16))",
					"elseif what == 3 then", "call SetItemPosition(i, X(), X())", "elseif what == 4 then",
					"call SetItemPosition(items[GetRandomInt(1, 16)], X(), X())", "elseif what == 5 then",
					"call UnitAddItem(hero, items[GetRandomInt(1, 16)])", "elseif what == 6 then",
					"call SetRect(area, X(), X(), X(), X())", "endif", "endfunction",
					"function ItemFilter takes nothing returns boolean",
					"call Once(\"item\", GetItemUserData(GetFilterItem()), walk)", "call ItemChange(GetFilterItem())",
					"return GetRandomInt(0, 2) > 0", "endfunction", "function ItemEach takes nothing returns nothing",
					"call Once(\"pick\", GetHandleId(GetEnumItem()), - walk)", "call ItemChange(GetEnumItem())", "endfunction",
					"function NoItem takes nothing returns nothing", "endfunction",
					"function NewTree takes integer i returns nothing", "if makesTrees then",
					"set trees[i] = CreateDestructable('xt01', X(), X(), 0, 1, 0)", "endif", "endfunction",
					"function TreeChange takes destructable d returns nothing", "local integer what = GetRandomInt(0, 7)",
					"if what == 0 then", "call RemoveDestructable(d)", "elseif what == 1 then",
					"call RemoveDestructable(trees[GetRandomInt(1, 16)])", "elseif what == 2 then", "call KillDestructable(d)",
					"elseif what == 3 then", "call NewTree(GetRandomInt(1, 16))", "elseif what == 4 then",
					"call SetRect(area, X(), X(), X(), X())", "elseif what == 5 then",
					"call EnumItemsInRect(area, null, function NoItem)", "endif", "endfunction",
					"function TreeFilter takes nothing returns boolean",
					"call Once(\"tree\", GetHandleId(GetFilterDestructable()), walk)", "call TreeChange(GetFilterDestructable())",
					"return true", "endfunction", "function TreeEach takes nothing returns nothing",
					"call Once(\"fell\", GetHandleId(GetEnumDestructable()), - walk)", "call TreeChange(GetEnumDestructable())",
					"endfunction", "function ZoneOf takes region r returns integer", "local integer i = 0", "loop",
					"exitwhen i == 6 or zones[i] == r", "set i = i + 1", "endloop", "return i", "endfunction",
					"function Entered takes nothing returns nothing", "local integer id = GetUnitUserData(GetTriggerUnit())",
					"local integer zone = LoadInteger(inside, 0, GetHandleId(GetTriggeringRegion()))",
					"if LoadInteger(inside, id, zone) == 1 then",
					"call Say(\"TWICE entered \" + I2S(id) + \" \" + I2S(ZoneOf(GetTriggeringRegion())))", "endif",
					"call SaveInteger(inside, id, zone, 1)", "call Say(\"in \" + I2S(id) + \" \" + I2S(zone))", "endfunction",
					"function LeftZone takes nothing returns nothing", "local integer id = GetUnitUserData(GetTriggerUnit())",
					"local integer zone = LoadInteger(inside, 0, GetHandleId(GetTriggeringRegion()))",
					"if id > 0 and LoadInteger(inside, id, zone) != 1 then",
					"call Say(\"TWICE left \" + I2S(id) + \" \" + I2S(ZoneOf(GetTriggeringRegion())))", "endif",
					"call SaveInteger(inside, id, zone, 2)", "call Say(\"out \" + I2S(id) + \" \" + I2S(zone))", "endfunction",
					"function NewZone takes integer i returns nothing", "local trigger t = CreateTrigger()",
					"local rect r = Rect(600 + i * 160, 600, 1300 + i * 160, 2100)", "set zones[i] = CreateRegion()",
					"call RegionAddRect(zones[i], r)", "set zoneSerial = zoneSerial + 1",
					"call SaveInteger(inside, 0, GetHandleId(zones[i]), zoneSerial)", "if i > 3 then",
					"call SetRect(r, 600, 600 + i * 100, 2100, 1200 + i * 100)", "call RegionAddRect(zones[i], r)", "endif",
					"call RemoveRect(r)", "set r = null", "call TriggerRegisterEnterRegion(t, zones[i], null)",
					"call TriggerAddAction(t, function Entered)", "set t = CreateTrigger()",
					"call TriggerRegisterLeaveRegion(t, zones[i], null)", "call TriggerAddAction(t, function LeftZone)",
					"set t = null", "endfunction", "function ZoneChange takes nothing returns nothing",
					"local integer what = GetRandomInt(0, 11)", "local integer i = GetRandomInt(0, 5)", "if what == 0 then",
					"call DestroyTrigger(GetTriggeringTrigger())", "elseif what == 1 then", "call DestroyTrigger(changers[i])",
					"elseif what == 2 then", "call RemoveRegion(zones[i])", "call NewZone(i)", "elseif what < 6 then",
					"call SetUnitPosition(GetTriggerUnit(), X(), X())", "elseif what < 8 then",
					"call SetUnitPosition(Any(), X(), X())", "elseif what == 8 then", "call SetUnitX(GetTriggerUnit(), X())",
					"elseif what == 9 then", "call RemoveUnit(GetTriggerUnit())", "elseif what == 10 then", "call KillUnit(Any())",
					"endif", "endfunction", "function NearChange takes nothing returns nothing",
					"call Say(\"near \" + I2S(GetUnitUserData(GetTriggerUnit())))", "call Change(GetTriggerUnit())",
					"call DestroyTrigger(near[GetRandomInt(0, 3)])", "endfunction", "function Round takes nothing returns nothing",
					"local integer i = 1", "set rounds = rounds + 1", "set met = 0", "set calls = 0", "loop", "exitwhen i > 24",
					"if GetUnitUserData(units[i]) == 0 or GetRandomInt(0, 20) == 0 then", "call RemoveUnit(units[i])",
					"call NewUnit(i)", "endif", "call IssuePointOrder(units[i], \"move\", X(), X())", "set i = i + 1", "endloop",
					"set i = 1", "loop", "exitwhen i > 16", "if GetItemUserData(items[i]) == 0 or GetRandomInt(0, 3) == 0 then",
					"call RemoveItem(items[i])", "call NewItem(i)", "call RemoveDestructable(trees[i])", "call NewTree(i)", "endif",
					"set i = i + 1", "endloop", "set i = GetRandomInt(0, 5)", "call DestroyTrigger(changers[i])",
					"set changers[i] = CreateTrigger()",
					"call TriggerRegisterEnterRegion(changers[i], zones[GetRandomInt(0, 5)], null)",
					"call TriggerRegisterEnterRegion(changers[i], zones[GetRandomInt(0, 5)], null)",
					"call TriggerRegisterLeaveRegion(changers[i], zones[GetRandomInt(0, 5)], null)",
					"call TriggerAddAction(changers[i], function ZoneChange)", "set i = GetRandomInt(0, 3)",
					"call DestroyTrigger(near[i])", "set near[i] = CreateTrigger()",
					"call TriggerRegisterUnitInRange(near[i], Any(), 200, null)",
					"call TriggerRegisterUnitInRange(near[i], Any(), 200, null)",
					"call TriggerAddAction(near[i], function NearChange)", "call SelectUnit(Any(), true)",
					"call SetRect(area, 500, 500, 2200, 2200)", "set walk = Begin()",
					"call GroupEnumUnitsInRect(walked, area, filter)", "call End(0)", "set walk = Begin()",
					"call GroupEnumUnitsInRange(walked, 1300, 1300, 600, filter)", "call End(0)", "set walk = Begin()",
					"call GroupEnumUnitsInRangeCounted(walked, 1300, 1300, 600, filter, 9)", "call End(0)", "set walk = Begin()",
					"call GroupEnumUnitsOfPlayer(walked, Player(0), filter)", "call End(0)", "set walk = Begin()",
					"call GroupEnumUnitsSelected(walked, Player(0), filter)", "call End(0)",
					"call GroupEnumUnitsOfPlayer(walked, Player(1), null)", "set walk = Begin()",
					"call ForGroup(walked, function UnitEach)", "call End(0)", "call ForceEnumPlayers(players, null)",
					"set walk = Begin()", "call ForForce(players, function PlayerEach)", "call End(0)", "set walk = Begin()",
					"call ForceEnumPlayers(players, second)", "call End(0)", "set walk = Begin()",
					"call ForceEnumAllies(players, Player(0), second)", "call End(0)", "call SetRect(area, 500, 500, 2200, 2200)",
					"set walk = Begin()", "call EnumItemsInRect(area, Filter(function ItemFilter), function ItemEach)",
					"call FlushChildHashtable(seen, - walk)", "call End(0)", "call SetRect(area, 500, 500, 2200, 2200)",
					"set walk = Begin()", "call EnumDestructablesInRect(area, Filter(function TreeFilter), function TreeEach)",
					"call FlushChildHashtable(seen, - walk)", "call End(0)",
					"call Say(\"round \" + I2S(rounds) + \" \" + I2S(met) + \" \" + I2S(calls))", "endfunction",
					"function KeepTree takes nothing returns nothing", "set treeSerial = treeSerial + 1",
					"set trees[treeSerial] = GetEnumDestructable()", "endfunction", "function main takes nothing returns nothing",
					"local integer i = 0", "set seen = InitHashtable()", "set inside = InitHashtable()",
					"set walked = CreateGroup()", "set kept = CreateGroup()", "set players = CreateForce()",
					"set area = Rect(500, 500, 2200, 2200)", "set filter = Filter(function UnitFilter)",
					"set second = Filter(function PlayerFilter)", "call EnumDestructablesInRect(area, null, function KeepTree)",
					"set hero = CreateUnit(Player(0), 'Xh01', 3000, 3000, 0)", "call SetUnitUserData(hero, 1000000)", "loop",
					"exitwhen i == 6", "call NewZone(i)", "set i = i + 1", "endloop",
					"call TimerStart(CreateTimer(), 0.35, true, function Round)", "endfunction");
			this.makesTrees = makesTrees;
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 0; !this.makesTrees && (i < 60); i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 700 + ((i % 8) * 170), 700 + ((i / 8) * 150), 0, 1, 0);
			}
		}

		@Override
		String units() {
			return super.units() + String.join("\n", "[Xh01]", OldSaveWorld.FIGHTER, "STR=22", "AGI=13", "INT=17",
					"Primary=STR", "Propernames=First", "nameCount=1", "abilList=AInv", "");
		}

		@Override
		String abilities() {
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "");
		}

		@Override
		String items() {
			return String.join("\n", "[xi01]", "HP=75", "droppable=1", "class=Permanent", "Level=1", "");
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=8", "targType=tree", "pathTex=own4", "");
		}
	}

	@Test
	void nothingIsMetTwice() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Changes(true));
		game.playTo(4000);
		final List<String> twice = new ArrayList<>();
		for (final String line : game.said) {
			if (line.contains("TWICE") || line.contains("not transformed")) {
				twice.add(line);
			}
		}
		game.close();
		assertEquals("", String.join("\n", twice));
	}

	private static List<String> said(final int steps, final String... script) throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGameTest.Scripted(script));
		game.playTo(steps);
		final List<String> said = new ArrayList<>();
		for (final String line : game.said) {
			said.add(line.substring(line.indexOf(' ') + 1));
		}
		game.close();
		return said;
	}

	/** Two regions side by side that a unit enters with one step, and what the trigger of the one told first, the later one, does then. */
	private static List<String> twoRegions(final String inTheFirst) throws IOException {
		return said(100, "native SetUnitPosition takes unit u, real x, real y returns nothing",
				"native RemoveRegion takes region r returns nothing",
				"native GetTriggeringRegion takes nothing returns region", "globals", "unit walker", "unit other",
				"region array zones", "boolean done = false", "endglobals",
				"function Tell takes string what returns nothing", "local string who = \"walker \"",
				"if GetTriggerUnit() == other then", "set who = \"other \"", "endif",
				"if GetTriggeringRegion() == zones[0] then", "call Say(who + what + \" 0\")",
				"elseif GetTriggeringRegion() == zones[1] then", "call Say(who + what + \" 1\")", "else",
				"call Say(who + what + \" 2\")", "endif", "endfunction",
				"function Entered takes nothing returns nothing", "call Tell(\"in\")",
				"if not done and GetTriggeringRegion() == zones[2] then", "set done = true", inTheFirst, "endif",
				"endfunction", "function LeftZone takes nothing returns nothing", "call Tell(\"out\")", "endfunction",
				"function Zone takes integer i, real from, real to returns nothing",
				"local trigger t = CreateTrigger()", "set zones[i] = CreateRegion()",
				"call RegionAddRect(zones[i], Rect(from, 500, to, 1500))",
				"call TriggerRegisterEnterRegion(t, zones[i], null)", "call TriggerAddAction(t, function Entered)",
				"set t = CreateTrigger()", "call TriggerRegisterLeaveRegion(t, zones[i], null)",
				"call TriggerAddAction(t, function LeftZone)", "endfunction",
				"function main takes nothing returns nothing",
				"set walker = CreateUnit(Player(0), 'x001', 700, 1000, 0)",
				"set other = CreateUnit(Player(0), 'x001', 3000, 3000, 0)", "call Zone(0, 600, 991)",
				"call Zone(1, 992, 1500)", "call Zone(2, 992, 1400)",
				"call IssuePointOrder(walker, \"move\", 1200, 1000)", "endfunction");
	}

	@Test
	void theUnitThatWalksGoesOnEnteringWhenItsTriggerMovesAnother() throws IOException {
		assertEquals(Arrays.asList("walker in 0", "walker in 2", "walker in 1", "walker out 0"), twoRegions(""));
		assertEquals(Arrays.asList("walker in 0", "walker in 2", "walker in 1", "walker out 0", "other in 0"),
				twoRegions("call SetUnitPosition(other, 700, 700)"));
	}

	@Test
	void aUnitMovedByItsOwnEnterTriggerLeavesEachRegionOnce() throws IOException {
		assertEquals(Arrays.asList("walker in 0", "walker in 2", "walker out 2", "walker out 0"),
				twoRegions("call SetUnitPosition(walker, 3000, 3000)"));
	}

	@Test
	void aRegionRemovedByATriggerHasNoMoreEvents() throws IOException {
		assertEquals(Arrays.asList("walker in 0", "walker in 2", "walker out 0"),
				twoRegions("call RemoveRegion(zones[1])"));
		assertEquals(Arrays.asList("walker in 0", "walker in 2", "walker in 1"),
				twoRegions("call RemoveRegion(zones[0])"));
	}

	/** Measured for the triggers of regions, timers and dialogs: one destroyed meanwhile does not run any more. */
	@Test
	void aDestroyedTriggerHearsOfNoMoreUnitsInRange() throws IOException {
		assertEquals(Arrays.asList("near"), said(20, "native GetTriggeringTrigger takes nothing returns trigger",
				"function Near takes nothing returns nothing", "call Say(\"near\")",
				"call DestroyTrigger(GetTriggeringTrigger())", "endfunction",
				"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
				"call TriggerRegisterUnitInRange(t, CreateUnit(Player(0), 'x001', 1000, 1000, 0), 500, null)",
				"call TriggerAddAction(t, function Near)", "call CreateUnit(Player(0), 'x001', 1200, 1000, 0)",
				"call CreateUnit(Player(0), 'x001', 1000, 1200, 0)", "endfunction"));
	}

	/** Measured: a unit made by a running enter trigger does not start that trigger again. */
	@Test
	void aUnitMadeInsideAnEnterTriggerStaysSilentWhenItsOwnTriggersMakeAnother() throws IOException {
		assertEquals(Arrays.asList("inner 0", "outer 1", "outer 2", "inner 3"),
				said(60, "globals", "integer made = 0", "region zone", "endglobals",
						"function Make takes string what returns nothing", "call Say(what + \" \" + I2S(made))",
						"if made < 5 then", "set made = made + 1", "call CreateUnit(Player(0), 'x001', 1200, 1000, 0)",
						"endif", "endfunction", "function Outer takes nothing returns nothing",
						"call Make(\"outer\")", "endfunction", "function Inner takes nothing returns nothing",
						"call Make(\"inner\")", "endfunction", "function main takes nothing returns nothing",
						"local trigger t = CreateTrigger()", "set zone = CreateRegion()",
						"call RegionAddRect(zone, Rect(992, 500, 1500, 1500))",
						"call TriggerRegisterEnterRegion(t, zone, null)", "call TriggerAddAction(t, function Inner)",
						"set t = CreateTrigger()", "call TriggerRegisterEnterRegion(t, zone, null)",
						"call TriggerAddAction(t, function Outer)",
						"call IssuePointOrder(CreateUnit(Player(0), 'x001', 900, 1000, 0), \"move\", 1200, 1000)",
						"endfunction"));
	}

	@Test
	void goesOnTheSameFromASave() throws IOException {
		assertEquals("", ContinuedGame.differences(new Changes(false), 5, 300, 13, 400));
	}
}
