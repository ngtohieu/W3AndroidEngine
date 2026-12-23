package com.etheller.warsmash.parsers.jass;

import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;

import net.warsmash.parsers.jass.SmashJassParser;

/** Two maps with a script of their own for timing the simulation step: a fight full of triggers and a tower map. */
public final class ScriptBenchWorld {
	private static final String[] TYPES = { "agent", "event", "player", "widget", "unit", "destructable", "item",
			"ability", "buff", "force", "group", "trigger", "triggercondition", "triggeraction", "timer", "location",
			"region", "rect", "boolexpr", "sound", "conditionfunc", "filterfunc", "unitpool", "itempool", "gamestate",
			"eventid", "camerasetup", "effect", "weathereffect", "terraindeformation", "fogmodifier", "dialog", "button",
			"quest", "questitem", "defeatcondition", "timerdialog", "leaderboard", "multiboard", "multiboarditem",
			"trackable", "gamecache", "texttag", "lightning", "image", "ubersplat", "hashtable", "framehandle",
			"minimapicon", "commandbuttoneffect", "abilitytype", "orderbutton", "orderbuttontype", "behavior",
			"behaviorexpr", "iconui", "abilitytypeleveldata", "targettype", "targettypes", "texttagconfigtype",
			"activeability", "localstore", "destructablebuff", "abtimeofdayevent", "worldeditordatatype", "gameobject",
			"projectile", "abilityprojectile", "nonstackingstatbonus", "nonstackingstatbonustype", "statemod",
			"statemodtype", "datafieldletter", "autocasttype", "abconftype", "abilitybuilderconfiguration", "abtimer",
			"abilitydisabletype", "resourcetype", "intexpr", "handlelist", "behaviorcategory", "abilitycategory",
			"stringlist", "abilitytarget", "abilitytargetvisitor", "primarytag", "primarytags", "secondarytag",
			"secondarytags", "rangedbehavior", "abstractrangedbehavior" };
	/** The types of the constants, in the order the engine is handed them. */
	private static final String[] VALUE_TYPES = { "race", "alliancetype", "racepreference", "igamestate", "fgamestate",
			"playerstate", "playerscore", "playergameresult", "unitstate", "aidifficulty", "gameevent", "playerevent",
			"playerunitevent", "unitevent", "limitop", "widgetevent", "dialogevent", "unittype", "gamespeed",
			"gamedifficulty", "gametype", "mapflag", "mapvisibility", "mapsetting", "mapdensity", "mapcontrol",
			"playerslotstate", "volumegroup", "camerafield", "playercolor", "placement", "startlocprio", "raritycontrol",
			"blendmode", "texmapflags", "effecttype", "fogstate", "version", "itemtype", "attacktype", "damagetype",
			"weapontype", "soundtype", "pathingtype" };

	private static final String NATIVES = String.join("\n", //
			"native ConvertUnitEvent takes integer i returns unitevent", //
			"native ConvertAttackType takes integer i returns attacktype", //
			"native ConvertDamageType takes integer i returns damagetype", //
			"native ConvertWeaponType takes integer i returns weapontype", //
			"native R2I takes real a returns integer", //
			"native Sin takes real a returns real", //
			"native Cos takes real a returns real", //
			"native GetHandleId takes handle h returns integer", //
			"native CreateTrigger takes nothing returns trigger", //
			"native EnableTrigger takes trigger t returns nothing", //
			"native DisableTrigger takes trigger t returns nothing", //
			"native TriggerAddAction takes trigger t, code c returns triggeraction", //
			"native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition", //
			"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event", //
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event", //
			"native Condition takes code c returns conditionfunc", //
			"native Filter takes code c returns filterfunc", //
			"native GetTriggerUnit takes nothing returns unit", //
			"native GetFilterUnit takes nothing returns unit", //
			"native GetEventDamage takes nothing returns real", //
			"native GetEventDamageSource takes nothing returns unit", //
			"native CreateTimer takes nothing returns timer", //
			"native TimerStart takes timer t, real s, boolean p, code c returns nothing", //
			"native GetExpiredTimer takes nothing returns timer", //
			"native CreateGroup takes nothing returns group", //
			"native GroupEnumUnitsInRect takes group g, rect r, boolexpr f returns nothing", //
			"native GroupEnumUnitsInRange takes group g, real x, real y, real r, boolexpr f returns nothing", //
			"native GroupRemoveUnit takes group g, unit u returns nothing", //
			"native FirstOfGroup takes group g returns unit", //
			"native Rect takes real a, real b, real c, real d returns rect", //
			"native CreateRegion takes nothing returns region", //
			"native RegionAddRect takes region r, rect q returns nothing", //
			"native InitHashtable takes nothing returns hashtable", //
			"native SaveInteger takes hashtable h, integer a, integer b, integer v returns nothing", //
			"native SaveReal takes hashtable h, integer a, integer b, real v returns nothing", //
			"native LoadInteger takes hashtable h, integer a, integer b returns integer", //
			"native LoadReal takes hashtable h, integer a, integer b returns real", //
			"native GetUnitTypeId takes unit u returns integer", //
			"native GetUnitX takes unit u returns real", //
			"native GetUnitY takes unit u returns real", //
			"native SetUnitX takes unit u, real x returns nothing", //
			"native SetUnitY takes unit u, real y returns nothing", //
			"native SetUnitPosition takes unit u, real x, real y returns nothing", //
			"native GetWidgetLife takes widget w returns real", //
			"native SetWidgetLife takes widget w, real l returns nothing", //
			"native GetOwningPlayer takes unit u returns player", //
			"native IsUnitEnemy takes unit u, player p returns boolean", //
			"native UnitDamageTarget takes unit u, widget w, real a, boolean k, boolean r, attacktype b, damagetype d, weapontype e returns boolean", //
			"native IssuePointOrder takes unit u, string o, real x, real y returns boolean", //
			"native GetUnitCurrentOrder takes unit u returns integer", //
			"");

	/**
	 * Every hit runs a trigger that keeps sums in a hash table, heals and now and then hits again; twenty timers, each
	 * 0.03 s, fly a carrier in a circle and search what is under it with a filter.
	 */
	private static final String FIGHT = String.join("\n", //
			"globals", //
			"    hashtable gTable = InitHashtable()", //
			"    trigger gHit = CreateTrigger()", //
			"    group gGroup = CreateGroup()", //
			"    unit array gCarrier", //
			"    real array gX", //
			"    real array gY", //
			"    real array gAngle", //
			"    unit gOwner = null", //
			"    boolexpr gFilter = null", //
			"    integer gCarriers = 0", //
			"    integer gHits = 0", //
			"    integer gFound = 0", //
			"endglobals", //
			"function Hit takes nothing returns boolean", //
			"    local unit target = GetTriggerUnit()", //
			"    local unit source = GetEventDamageSource()", //
			"    local real damage = GetEventDamage()", //
			"    local integer id = GetHandleId(target)", //
			"    local integer hits = LoadInteger(gTable, id, 1) + 1", //
			"    if damage > 0 then", //
			"        set gHits = gHits + 1", //
			"        call SaveReal(gTable, id, 0, LoadReal(gTable, id, 0) + damage)", //
			"        call SaveInteger(gTable, id, 1, hits)", //
			"        if hits == hits / 5 * 5 then", //
			"            call DisableTrigger(gHit)", //
			"            call UnitDamageTarget(source, target, damage * 0.5, true, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))", //
			"            call EnableTrigger(gHit)", //
			"        endif", //
			"        if GetWidgetLife(target) < 300 then", //
			"            call SetWidgetLife(target, 900)", //
			"        endif", //
			"    endif", //
			"    set target = null", //
			"    set source = null", //
			"    return false", //
			"endfunction", //
			"function Wanted takes nothing returns boolean", //
			"    return GetWidgetLife(GetFilterUnit()) > 0.405 and IsUnitEnemy(GetFilterUnit(), GetOwningPlayer(gOwner))", //
			"endfunction", //
			"function Fly takes nothing returns nothing", //
			"    local integer i = LoadInteger(gTable, GetHandleId(GetExpiredTimer()), 0)", //
			"    local unit u", //
			"    set gAngle[i] = gAngle[i] + 0.05", //
			"    set gOwner = gCarrier[i]", //
			"    call SetUnitX(gOwner, gX[i] + 300 * Cos(gAngle[i]))", //
			"    call SetUnitY(gOwner, gY[i] + 300 * Sin(gAngle[i]))", //
			"    call GroupEnumUnitsInRange(gGroup, GetUnitX(gOwner), GetUnitY(gOwner), 200, gFilter)", //
			"    loop", //
			"        set u = FirstOfGroup(gGroup)", //
			"        exitwhen u == null", //
			"        call GroupRemoveUnit(gGroup, u)", //
			"        set gFound = gFound + 1", //
			"        call UnitDamageTarget(gOwner, u, 1, false, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))", //
			"    endloop", //
			"    set u = null", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    local group all = CreateGroup()", //
			"    local unit u", //
			"    local timer t", //
			"    set gFilter = Filter(function Wanted)", //
			"    call TriggerAddCondition(gHit, Condition(function Hit))", //
			"    call GroupEnumUnitsInRect(all, Rect(0, 0, 12288, 12288), null)", //
			"    loop", //
			"        set u = FirstOfGroup(all)", //
			"        exitwhen u == null", //
			"        call GroupRemoveUnit(all, u)", //
			"        if GetUnitTypeId(u) == 'x007' then", //
			"            set gCarrier[gCarriers] = u", //
			"            set gX[gCarriers] = GetUnitX(u)", //
			"            set gY[gCarriers] = GetUnitY(u)", //
			"            set gAngle[gCarriers] = gCarriers * 0.3", //
			"            set t = CreateTimer()", //
			"            call SaveInteger(gTable, GetHandleId(t), 0, gCarriers)", //
			"            call TimerStart(t, 0.03, true, function Fly)", //
			"            set gCarriers = gCarriers + 1", //
			"        else", //
			"            call TriggerRegisterUnitEvent(gHit, u, ConvertUnitEvent(52))", //
			"        endif", //
			"    endloop", //
			"endfunction", //
			"");

	/** The fight again, as a map with a Lua script has it. */
	private static final String LUA_FIGHT = String.join("\n", //
			"gTable = InitHashtable()", //
			"gHit = CreateTrigger()", //
			"gGroup = CreateGroup()", //
			"gCarrier, gX, gY, gAngle = {}, {}, {}, {}", //
			"gCarriers, gHits, gFound = 0, 0, 0", //
			"function Hit()", //
			"    local target = GetTriggerUnit()", //
			"    local source = GetEventDamageSource()", //
			"    local damage = GetEventDamage()", //
			"    local id = GetHandleId(target)", //
			"    local hits = LoadInteger(gTable, id, 1) + 1", //
			"    if damage > 0 then", //
			"        gHits = gHits + 1", //
			"        SaveReal(gTable, id, 0, LoadReal(gTable, id, 0) + damage)", //
			"        SaveInteger(gTable, id, 1, hits)", //
			"        if hits % 5 == 0 then", //
			"            DisableTrigger(gHit)", //
			"            UnitDamageTarget(source, target, damage * 0.5, true, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))", //
			"            EnableTrigger(gHit)", //
			"        end", //
			"        if GetWidgetLife(target) < 300 then", //
			"            SetWidgetLife(target, 900)", //
			"        end", //
			"    end", //
			"    return false", //
			"end", //
			"function Wanted()", //
			"    return GetWidgetLife(GetFilterUnit()) > 0.405 and IsUnitEnemy(GetFilterUnit(), GetOwningPlayer(gOwner))", //
			"end", //
			"function Fly()", //
			"    local i = LoadInteger(gTable, GetHandleId(GetExpiredTimer()), 0)", //
			"    gAngle[i] = gAngle[i] + 0.05", //
			"    gOwner = gCarrier[i]", //
			"    SetUnitX(gOwner, gX[i] + 300 * Cos(gAngle[i]))", //
			"    SetUnitY(gOwner, gY[i] + 300 * Sin(gAngle[i]))", //
			"    GroupEnumUnitsInRange(gGroup, GetUnitX(gOwner), GetUnitY(gOwner), 200, gFilter)", //
			"    while true do", //
			"        local u = FirstOfGroup(gGroup)", //
			"        if u == nil then break end", //
			"        GroupRemoveUnit(gGroup, u)", //
			"        gFound = gFound + 1", //
			"        UnitDamageTarget(gOwner, u, 1, false, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))", //
			"    end", //
			"end", //
			"function main()", //
			"    local all = CreateGroup()", //
			"    gFilter = Filter(Wanted)", //
			"    TriggerAddCondition(gHit, Condition(Hit))", //
			"    GroupEnumUnitsInRect(all, Rect(0, 0, 12288, 12288), nil)", //
			"    while true do", //
			"        local u = FirstOfGroup(all)", //
			"        if u == nil then break end", //
			"        GroupRemoveUnit(all, u)", //
			"        if GetUnitTypeId(u) == FourCC('x007') then", //
			"            gCarrier[gCarriers] = u", //
			"            gX[gCarriers] = GetUnitX(u)", //
			"            gY[gCarriers] = GetUnitY(u)", //
			"            gAngle[gCarriers] = gCarriers * 0.3", //
			"            local t = CreateTimer()", //
			"            SaveInteger(gTable, GetHandleId(t), 0, gCarriers)", //
			"            TimerStart(t, 0.03, true, Fly)", //
			"            gCarriers = gCarriers + 1", //
			"        else", //
			"            TriggerRegisterUnitEvent(gHit, u, ConvertUnitEvent(52))", //
			"        end", //
			"    end", //
			"end", //
			"");

	/** The runners go from corner to corner of a winding path, sent on by the region at each, and begin again. */
	private static final String TOWERS = String.join("\n", //
			"globals", //
			"    hashtable gTable = InitHashtable()", //
			"    real array gX", //
			"    real array gY", //
			"    region array gCorner", //
			"    group gAll = CreateGroup()", //
			"    integer gCorners = 8", //
			"    integer gHits = 0", //
			"    integer gFound = 0", //
			"endglobals", //
			"function Go takes unit u returns nothing", //
			"    local integer to = LoadInteger(gTable, GetHandleId(u), 0)", //
			"    call IssuePointOrder(u, \"move\", gX[to], gY[to])", //
			"endfunction", //
			"function Corner takes nothing returns nothing", //
			"    local unit u = GetTriggerUnit()", //
			"    local integer id = GetHandleId(u)", //
			"    local integer to = LoadInteger(gTable, id, 0)", //
			"    if GetUnitTypeId(u) == 'x006' and GetUnitX(u) > gX[to] - 500 and GetUnitX(u) < gX[to] + 500 and GetUnitY(u) > gY[to] - 500 and GetUnitY(u) < gY[to] + 500 then", //
			"        set to = to + 1", //
			"        set gHits = gHits + 1", //
			"        if to == gCorners then", //
			"            call SaveInteger(gTable, id, 0, 1)", //
			"            call SetUnitPosition(u, gX[0], gY[0])", //
			"        else", //
			"            call SaveInteger(gTable, id, 0, to)", //
			"        endif", //
			"        call Go(u)", //
			"    endif", //
			"    set u = null", //
			"endfunction", //
			"function Runner takes nothing returns boolean", //
			"    return GetUnitTypeId(GetFilterUnit()) == 'x006' and GetUnitCurrentOrder(GetFilterUnit()) == 0", //
			"endfunction", //
			"function Idle takes nothing returns nothing", //
			"    local unit u", //
			"    call GroupEnumUnitsInRect(gAll, Rect(0, 0, 12288, 12288), Filter(function Runner))", //
			"    loop", //
			"        set u = FirstOfGroup(gAll)", //
			"        exitwhen u == null", //
			"        call GroupRemoveUnit(gAll, u)", //
			"        set gFound = gFound + 1", //
			"        call Go(u)", //
			"    endloop", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    local trigger t = CreateTrigger()", //
			"    local unit u", //
			"    local integer i = 0", //
			"    loop", //
			"        exitwhen i == gCorners", //
			"        set gX[i] = 3000", //
			"        if i - i / 4 * 4 == 1 or i - i / 4 * 4 == 2 then", //
			"            set gX[i] = 8000", //
			"        endif", //
			"        set gY[i] = 3000 + 1200 * (i / 2)", //
			"        set gCorner[i] = CreateRegion()", //
			"        call RegionAddRect(gCorner[i], Rect(gX[i] - 320, gY[i] - 320, gX[i] + 320, gY[i] + 320))", //
			"        call TriggerRegisterEnterRegion(t, gCorner[i], null)", //
			"        set i = i + 1", //
			"    endloop", //
			"    call TriggerAddAction(t, function Corner)", //
			"    call GroupEnumUnitsInRect(gAll, Rect(0, 0, 12288, 12288), Filter(function Runner))", //
			"    loop", //
			"        set u = FirstOfGroup(gAll)", //
			"        exitwhen u == null", //
			"        call GroupRemoveUnit(gAll, u)", //
			"        call SaveInteger(gTable, GetHandleId(u), 0, R2I((GetUnitY(u) - 2400) / 1200) * 2 + 1)", //
			"        call Go(u)", //
			"    endloop", //
			"    call TimerStart(CreateTimer(), 1, true, function Idle)", //
			"endfunction", //
			"");

	/** Many small ones: 2000 timers of 0.03 s, a trigger for each unit's hits and a grid of 300 regions. */
	private static final String TIMERS = String.join("\n", //
			"globals", //
			"    integer gHits = 0", //
			"    integer gFound = 0", //
			"    integer gTicks = 0", //
			"endglobals", //
			"function Tick takes nothing returns nothing", //
			"    set gTicks = gTicks + 1", //
			"endfunction", //
			"function Hit takes nothing returns nothing", //
			"    set gHits = gHits + 1", //
			"endfunction", //
			"function Enter takes nothing returns nothing", //
			"    set gFound = gFound + 1", //
			"endfunction", //
			"function Clocks takes nothing returns nothing", //
			"    local integer i = 0", //
			"    loop", //
			"        exitwhen i == 2000", //
			"        call TimerStart(CreateTimer(), 0.03, true, function Tick)", //
			"        set i = i + 1", //
			"    endloop", //
			"endfunction", //
			"function Regions takes nothing returns nothing", //
			"    local trigger t = CreateTrigger()", //
			"    local region r", //
			"    local real x", //
			"    local real y", //
			"    local integer i = 0", //
			"    call TriggerAddAction(t, function Enter)", //
			"    loop", //
			"        exitwhen i == 300", //
			"        set x = 1000 + (i - i / 20 * 20) * 512", //
			"        set y = 1000 + i / 20 * 640", //
			"        set r = CreateRegion()", //
			"        call RegionAddRect(r, Rect(x, y, x + 384, y + 384))", //
			"        call TriggerRegisterEnterRegion(t, r, null)", //
			"        set i = i + 1", //
			"    endloop", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    local group all = CreateGroup()", //
			"    local trigger t", //
			"    local unit u", //
			"    call GroupEnumUnitsInRect(all, Rect(0, 0, 12288, 12288), null)", //
			"    loop", //
			"        set u = FirstOfGroup(all)", //
			"        exitwhen u == null", //
			"        call GroupRemoveUnit(all, u)", //
			"        set t = CreateTrigger()", //
			"        call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(52))", //
			"        call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(62))", //
			"        call TriggerAddAction(t, function Hit)", //
			"    endloop", //
			"    call Clocks()", //
			"    call Regions()", //
			"endfunction", //
			"");

	private ScriptBenchWorld() {
	}

	/** Two lines of soldiers and archers on each other and the twenty carriers of the script. */
	public static StepBenchWorld fight(final int units) throws IOException {
		return fight(units, false);
	}

	/** The same fight with its script in Lua. */
	public static StepBenchWorld luaFight(final int units) throws IOException {
		return fight(units, true);
	}

	private static StepBenchWorld fight(final int units, final boolean lua) throws IOException {
		final StepBenchWorld world = new StepBenchWorld();
		for (int i = 0; i < units; i++) {
			final int player = i & 1;
			final float side = player == 0 ? 1 : -1;
			world.unit((i % 3) == 0 ? StepBenchWorld.ARCHER : StepBenchWorld.SOLDIER, player,
					(StepBenchWorld.SIZE / 2) - (side * (120 + (((i / 2) / 25) * 80))), 3000 + (((i / 2) % 25) * 200));
		}
		for (int i = 0; i < 20; i++) {
			world.unit(StepBenchWorld.CARRIER, i & 1, StepBenchWorld.SIZE / 2, 3000 + (i * 250));
		}
		run(world, lua ? LUA_FIGHT : FIGHT, lua);
		return world;
	}

	/** Sixty towers along the path of the runners. */
	public static StepBenchWorld towers(final int runners) throws IOException {
		final StepBenchWorld world = new StepBenchWorld();
		for (int i = 0; i < 60; i++) {
			world.unit(StepBenchWorld.TOWER, 0, 3400 + ((i % 15) * 300), 3600 + ((i / 15) * 1200));
		}
		for (int i = 0; i < runners; i++) {
			// along the four long parts of the path, two abreast
			world.unit(StepBenchWorld.RUNNER, 1, 3500 + ((i / 8) * 100), 2970 + ((i % 4) * 1200) + (((i / 4) % 2) * 60));
		}
		run(world, TOWERS, false);
		return world;
	}

	/** The battle, its units with a trigger each, among many timers and regions. */
	public static StepBenchWorld timers(final int units) throws IOException {
		final StepBenchWorld world = new StepBenchWorld(units);
		run(world, TIMERS, false);
		return world;
	}

	/** What the script has done: the hits or corners its triggers saw and the units its searches found. */
	public static String describe(final StepBenchWorld world) {
		return " hits " + count(world, "gHits") + " found " + count(world, "gFound");
	}

	private static int count(final StepBenchWorld world, final String variable) {
		if (world.lua != null) {
			final LuaState state = world.lua.getLuaState();
			state.getGlobal(variable);
			final int count = (int) state.toInteger(-1);
			state.pop(1);
			return count;
		}
		return world.game.getGlobalScope().getAssignableGlobal(variable).getValue()
				.visit(IntegerJassValueVisitor.getInstance());
	}

	private static void run(final StepBenchWorld world, final String script, final boolean lua) throws IOException {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		globals.registerHandleType("handle");
		final StringBuilder source = new StringBuilder();
		for (final String type : TYPES) {
			globals.registerHandleType(type);
			source.append("type ").append(type).append(" extends ")
					.append(type.equals("unit") ? "widget" : type.endsWith("func") ? "boolexpr" : "handle").append('\n');
		}
		final List<Object> values = new ArrayList<>();
		values.add(program);
		for (final String type : VALUE_TYPES) {
			final HandleJassType handleType = globals.registerHandleType(type);
			values.add(handleType);
			source.append("type ").append(type).append(" extends handle\n");
		}
		values.add(world.getRaces());
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.simulation = world.game;
		final Jass2.CommonEnvironment environment = TestObjects.allocate(Jass2.CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "war3MapViewer", viewer);
		TestObjects.set(environment, "simulation", world.game);
		try {
			for (final Method method : ConversionNatives.class.getDeclaredMethods()) {
				if (method.getName().equals("registerTypingNatives")) {
					method.invoke(null, values.toArray());
				}
			}
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		ConversionNatives.registerConversionAndStringNatives(program, null);
		new ScriptNatives(environment).register();
		new TimerNatives(environment).register();
		new GroupNatives(environment).register();
		new OrderNatives(environment).register();
		new PlayerNatives(environment).register();
		new RegionNatives(environment).register();
		new TriggerNatives(environment).register();
		new HashtableNatives(environment).register();
		new UnitNatives(environment).register();
		world.game.setGlobalScope(globals);
		new SmashJassParser(new StringReader(source + NATIVES + (lua ? "" : script))).scanAndParse("bench.j", program);
		program.initialize();
		// New units join the game in the first step.
		world.game.update();
		if (lua) {
			world.lua = new LuaEnvironment(globals, new LuaEnvironment.Host() {
				@Override
				public LuaRandomSource random() {
					return () -> 4;
				}

				@Override
				public void print(final String text) {
				}

				@Override
				public double gameSeconds() {
					return world.game.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME;
				}

				@Override
				public long startTimeSeconds() {
					return 1_000_000;
				}

				@Override
				public void watchReleases(final Consumer<Object> listener) {
					world.game.getHandleIdAllocator().setReleaseListener(listener);
				}
			});
			world.lua.runNow(world.lua.loadChunk(script.getBytes(StandardCharsets.UTF_8), "bench.lua"));
			world.lua.queue(world.lua.getGlobalFunction("main"), true);
			world.game.startScriptOnFirstStep();
			return;
		}
		globals.queueThread(globals.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
		world.game.startScriptOnFirstStep();
	}
}
