package com.etheller.warsmash.viewer5.handlers.w3x.save;

/**
 * A tower defence played by its own script, for {@link LongScene}: every wave is made, walks past the towers and is
 * removed at the end of its way or killed on it. The script lets go of all it makes, as a careful map does: what grows
 * nevertheless is the engine's.
 */
final class TowerDefence extends ContinuedGame.Story {
	private static final String BUILDING = String.join("\n", "isbldg=1", "defType=fort", "collision=36", "sight=900",
			"nsight=600", "targType=structure", "type=mechanical", "pathTex=own4", "race=human", "death=2",
			"preventPlace=unbuildable");

	private static final String NATIVES = String.join("\n", "type destructable extends widget",
			"type filterfunc extends boolexpr", "type region extends agent", "type rect extends agent",
			"type group extends agent", "type force extends agent", "type location extends agent",
			"type hashtable extends agent", "type texttag extends handle", "type triggeraction extends handle",
			"type triggercondition extends agent", "type fogmodifier extends agent", "type fogstate extends handle",
			"type unitevent extends eventid", "type damagetype extends handle", //
			"native Filter takes code c returns filterfunc", "native ConvertUnitEvent takes integer i returns unitevent",
			"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
			"native DestroyTrigger takes trigger t returns nothing",
			"native GetTriggeringTrigger takes nothing returns trigger",
			"native TriggerSleepAction takes real timeout returns nothing",
			"native CreateTimer takes nothing returns timer", "native GetExpiredTimer takes nothing returns timer",
			"native TimerStart takes timer t, real timeout, boolean periodic, code f returns nothing",
			"native DestroyTimer takes timer t returns nothing",
			"native Rect takes real a, real b, real c, real d returns rect", "native RemoveRect takes rect r returns nothing",
			"native CreateRegion takes nothing returns region", "native RemoveRegion takes region r returns nothing",
			"native RegionAddRect takes region r, rect q returns nothing",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native CreateGroup takes nothing returns group", "native GroupAddUnit takes group g, unit u returns boolean",
			"native GroupRemoveUnit takes group g, unit u returns boolean",
			"native GroupEnumUnitsInRange takes group g, real x, real y, real r, boolexpr f returns nothing",
			"native ForGroup takes group g, code c returns nothing", "native DestroyGroup takes group g returns nothing",
			"native FirstOfGroup takes group g returns unit", "native GetEnumUnit takes nothing returns unit",
			"native GetFilterUnit takes nothing returns unit", "native GetUnitX takes unit u returns real",
			"native GetUnitY takes unit u returns real", "native GetOwningPlayer takes unit u returns player",
			"native GetUnitTypeId takes unit u returns integer", "native GetKillingUnit takes nothing returns unit",
			"native GetDyingUnit takes nothing returns unit", "native GetTrainedUnit takes nothing returns unit", "native Location takes real x, real y returns location",
			"native RemoveLocation takes location l returns nothing",
			"native GetLocationX takes location l returns real",
			"native CreateForce takes nothing returns force", "native DestroyForce takes force f returns nothing",
			"native ForceAddPlayer takes force f, player p returns nothing",
			"native InitHashtable takes nothing returns hashtable",
			"native SaveInteger takes hashtable h, integer a, integer b, integer v returns nothing",
			"native LoadInteger takes hashtable h, integer a, integer b returns integer",
			"native SaveUnitHandle takes hashtable h, integer a, integer b, unit u returns boolean",
			"native LoadUnitHandle takes hashtable h, integer a, integer b returns unit",
			"native FlushChildHashtable takes hashtable h, integer a returns nothing",
			"native GetRandomInt takes integer a, integer b returns integer",
			"native GetRandomReal takes real a, real b returns real",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
			"native UnitApplyTimedLife takes unit u, integer b, real t returns nothing",
			"native UnitAddAbility takes unit u, integer a returns boolean",
			"native UnitRemoveAbility takes unit u, integer a returns boolean",
			"native SetUnitUserData takes unit u, integer i returns nothing",
			"native SetUnitScale takes unit u, real x, real y, real z returns nothing",
			"native IsUnitType takes unit u, integer t returns boolean",
			"native IssuePointOrder takes unit u, string order, real x, real y returns boolean",
			"native IssueTargetOrder takes unit u, string order, widget w returns boolean",
			"native IssueImmediateOrder takes unit u, string order returns boolean",
			"native IssueImmediateOrderById takes unit u, integer order returns boolean",
			"native CreateItem takes integer id, real x, real y returns item", "native RemoveItem takes item i returns nothing",
			"native UnitAddItem takes unit u, item i returns boolean",
			"native UnitItemInSlot takes unit u, integer s returns item",
			"native UnitUseItem takes unit u, item i returns boolean",
			"native CreateDestructable takes integer id, real x, real y, real face, real scale, integer variation returns destructable",
			"native KillDestructable takes destructable d returns nothing",
			"native DestructableRestoreLife takes destructable d, real life, boolean birth returns nothing",
			"native CreateTextTag takes nothing returns texttag",
			"native SetTextTagPermanent takes texttag t, boolean flag returns nothing",
			"native SetTextTagLifespan takes texttag t, real lifespan returns nothing",
			"native SetTextTagPos takes texttag t, real x, real y, real height returns nothing",
			"native DestroyTextTag takes texttag t returns nothing",
			"native ConvertFogState takes integer i returns fogstate",
			"native CreateFogModifierRect takes player p, fogstate s, rect r, boolean shared, boolean after returns fogmodifier",
			"native FogModifierStart takes fogmodifier m returns nothing",
			"native DestroyFogModifier takes fogmodifier m returns nothing",
			"native ExecuteFunc takes string name returns nothing", "");

	private static final String SCRIPT = String.join("\n", "globals", "hashtable table", "group wave", "unit collector",
			"destructable array trees", "integer waves = 0", "integer killed = 0", "integer gone = 0", "integer hired = 0",
			"unit hall", "real sumX = 0", "endglobals",
			// a number that floats up over a unit
			"function FloatText takes real x, real y returns nothing", "local texttag t = CreateTextTag()",
			"call SetTextTagPos(t, x, y, 20)", "call SetTextTagPermanent(t, false)", "call SetTextTagLifespan(t, 1.5)",
			"set t = null", "endfunction",
			"function TagOver takes nothing returns nothing", "local timer t = GetExpiredTimer()", "call DestroyTimer(t)",
			"set t = null", "endfunction",
			// each attacker of a wave has a trigger of its own, which goes with it
			"function Hurt takes nothing returns nothing", "local integer id = GetHandleId(GetTriggerUnit())",
			"call SaveInteger(table, id, 1, LoadInteger(table, id, 1) + 1)",
			"if GetRandomInt(1, 4) == 1 then", "call FloatText(GetUnitX(GetTriggerUnit()), GetUnitY(GetTriggerUnit()))", "endif",
			"endfunction",
			"function LetGo takes unit u returns nothing", "call FlushChildHashtable(table, GetHandleId(u))",
			"call GroupRemoveUnit(wave, u)", "endfunction",
			"function Rotten takes nothing returns nothing", "local timer t = GetExpiredTimer()",
			"local integer id = GetHandleId(t)", "call RemoveUnit(LoadUnitHandle(table, id, 0))",
			"call FlushChildHashtable(table, id)", "call DestroyTimer(t)", "set t = null", "endfunction",
			"function OneItemLess takes nothing returns nothing", "local item i = CreateItem('xi03', GetRandomReal(300, 3700), 3800)",
			"call TriggerSleepAction(8)", "call RemoveItem(i)", "set i = null", "endfunction",
			"function Died takes nothing returns nothing", "local unit u = GetDyingUnit()", "local timer t",
			"set killed = killed + 1", "call LetGo(u)",
			"if GetRandomInt(1, 6) == 1 then", "call UnitAddItem(collector, CreateItem('xi02', GetUnitX(u), GetUnitY(u)))", "endif",
			"if GetRandomInt(1, 12) == 1 then", "call ExecuteFunc(\"OneItemLess\")", "endif",
			"if GetRandomInt(1, 2) == 1 then", "set t = CreateTimer()", "call SaveUnitHandle(table, GetHandleId(t), 0, u)",
			"call TimerStart(t, 1, false, function Rotten)", "endif", "set t = null", "set u = null", "endfunction",
			"function IsEnemy takes nothing returns boolean",
			"return GetOwningPlayer(GetFilterUnit()) == Player(1)", "endfunction",
			"function Shake takes nothing returns nothing", "set sumX = sumX + GetUnitX(GetEnumUnit())",
			"if GetRandomInt(1, 8) == 1 then", "call UnitAddAbility(GetEnumUnit(), 'Aarm')", "else",
			"call UnitRemoveAbility(GetEnumUnit(), 'Aarm')", "endif", "endfunction",
			// a search round a tower, and a caster made for one spell
			"function Search takes nothing returns nothing", "local group g = CreateGroup()",
			"local location l = Location(GetRandomReal(400, 3600), 1500)", "local unit target", "local unit caster",
			"local force f = CreateForce()", "local rect r = Rect(500, 500, 900, 900)", "local region z = CreateRegion()",
			"local fogmodifier m", "call ForceAddPlayer(f, Player(0))", "call RegionAddRect(z, r)",
			"call GroupEnumUnitsInRange(g, GetLocationX(l), 1500, 700, Filter(function IsEnemy))",
			"set target = FirstOfGroup(g)", "if target != null then",
			"set caster = CreateUnit(Player(0), 'x006', GetUnitX(target), GetUnitY(target) + 200, 0)",
			"call IssueTargetOrder(caster, \"thunderbolt\", target)", "call UnitApplyTimedLife(caster, 'BTLF', 4)", "endif",
			"call ForGroup(g, function Shake)",
			"set m = CreateFogModifierRect(Player(0), ConvertFogState(4), r, true, false)", "call FogModifierStart(m)",
			"call DestroyFogModifier(m)", "call DestroyGroup(g)", "call RemoveLocation(l)", "call DestroyForce(f)",
			"call RemoveRegion(z)", "call RemoveRect(r)", "set g = null", "set l = null", "set target = null",
			"set caster = null", "set f = null", "set r = null", "set z = null", "set m = null", "endfunction",
			"function UseItems takes nothing returns nothing", "local integer i = 0", "local item it", "loop",
			"exitwhen i > 5", "set it = UnitItemInSlot(collector, i)", "if it != null then",
			"call UnitUseItem(collector, it)", "call RemoveItem(it)", "endif", "set i = i + 1", "endloop", "set it = null",
			"endfunction",
			"function Trees takes nothing returns nothing", "local integer i = GetRandomInt(0, 29)",
			"call KillDestructable(trees[i])", "call TriggerSleepAction(6)",
			"call DestructableRestoreLife(trees[i], 0, true)", "endfunction",
			"function Hire takes nothing returns nothing",
			"local unit u = CreateUnit(Player(0), 'x001', GetRandomReal(500, 3500), 900, 90)", "set hired = hired + 1",
			"call IssuePointOrder(u, \"attack\", 2000, 1500)", "call UnitApplyTimedLife(u, 'BTLF', 45)",
			"call IssueImmediateOrderById(hall, 'x004')", "set u = null", "endfunction",
			"function Trained takes nothing returns nothing", "call UnitApplyTimedLife(GetTrainedUnit(), 'BTLF', 40)",
			"endfunction",
			"function OneOfWave takes nothing returns nothing", "local unit u", "local trigger t",
			"local integer kind = GetRandomInt(1, 3)", "if kind == 1 then", "set kind = 'x003'", "elseif kind == 2 then",
			"set kind = 'x005'", "else", "set kind = 'x007'", "endif",
			"set u = CreateUnit(Player(1), kind, 200, GetRandomReal(1300, 1700), 0)",
			"call SaveInteger(table, GetHandleId(u), 1, 0)", "call GroupAddUnit(wave, u)", "call SetUnitUserData(u, waves)",
			"call IssuePointOrder(u, \"move\", 3900, 1500)",
			"call UnitApplyTimedLife(u, 'BTLF', 45)",
			"set t = CreateTrigger()", "call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(52))",
			"call TriggerAddAction(t, function Hurt)", "loop", "exitwhen IsGone(u)", "call TriggerSleepAction(2)", "endloop",
			"call DestroyTrigger(t)", "set t = null", "set u = null", "endfunction",
			"function Wave takes nothing returns nothing", "local integer i = 0", "set waves = waves + 1", "loop",
			"exitwhen i >= 14", "call ExecuteFunc(\"OneOfWave\")", "set i = i + 1", "endloop", "endfunction",
			"function AtTheEnd takes nothing returns nothing", "if GetOwningPlayer(GetTriggerUnit()) == Player(1) then",
			"set gone = gone + 1", "call LetGo(GetTriggerUnit())", "call RemoveUnit(GetTriggerUnit())", "endif", "endfunction",
			"function Every takes real seconds, code c returns nothing", "call TimerStart(CreateTimer(), seconds, true, c)",
			"endfunction",
			"function StartTrees takes nothing returns nothing", "call ExecuteFunc(\"Trees\")", "endfunction",
			"function main takes nothing returns nothing", "local integer i = 0", "local trigger t", "local region r",
			"set table = InitHashtable()", "set wave = CreateGroup()", "loop", "exitwhen i >= 30",
			"set trees[i] = CreateDestructable('xt01', 300 + 110 * i, 3400, 0, 1, 0)", "set i = i + 1", "endloop",
			"set i = 0", "loop", "exitwhen i >= 14",
			"call CreateUnit(Player(0), 'x0b2', 600 + 224 * i, 1088 + 768 * (i - (i / 2) * 2), 270)", "set i = i + 1", "endloop",
			"set hall = CreateUnit(Player(0), 'x0b1', 2048, 512, 270)",
			"set collector = CreateUnit(Player(0), 'Xh01', 2048, 3000, 270)",
			"set t = CreateTrigger()",
			"call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(20), null)",
			"call TriggerAddAction(t, function Died)", "set t = CreateTrigger()",
			"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(34), null)",
			"call TriggerAddAction(t, function Trained)", "set t = CreateTrigger()", "set r = CreateRegion()",
			"call RegionAddRect(r, Rect(3700, 1100, 4000, 1900))", "call TriggerRegisterEnterRegion(t, r, null)",
			"call TriggerAddAction(t, function AtTheEnd)", "call Every(6, function Wave)", "call Every(0.5, function Search)",
			"call Every(5, function UseItems)", "call Every(3, function StartTrees)", "call Every(4, function Hire)",
			"set t = null", "set r = null", "endfunction", "");

	@Override
	String units() {
		return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "type=", //
				"[x003]", OldSaveWorld.FIGHTER, "weapsOn=0", "acquire=0", "spd=220", "HP=420", //
				"[x004]", OldSaveWorld.FIGHTER, "rangeN1=500", "weapTp1=missile", "atkType1=pierce", "Missilespeed=600",
				"Missilearc=0.1", "launchZ=60", "MissileHoming=1", "bldtm=3", "goldcost=0", "fused=0", //
				"[x005]", OldSaveWorld.FIGHTER, "weapsOn=0", "acquire=0", "spd=300", "HP=150", //
				"[x007]", OldSaveWorld.FIGHTER, "weapsOn=0", "acquire=0", "spd=180", "HP=900", "abilList=AHad", //
				"[x006]", OldSaveWorld.FIGHTER, "weapsOn=0", "acquire=0", "manaN=400", "mana0=400", "abilList=AHtb,Aloc", //
				"[Xh01]", OldSaveWorld.FIGHTER, "STR=22", "AGI=13", "INT=17", "Primary=STR", "manaN=0", "Propernames=First",
				"nameCount=1", "abilList=AInv", //
				"[x0b1]", BUILDING, "HP=1500", "Trains=x004", "fmade=90", //
				"[x0b2]", BUILDING, "HP=500", "weapsOn=1", "atkType1=pierce", "weapTp1=msplash", "cool1=1", "dmgpt1=0.3",
				"dmgplus1=14", "dice1=1", "sides1=5", "rangeN1=700", "targs1=ground", "acquire=700", "Missilespeed=900",
				"MissileHoming=1", "Farea1=40", "Harea1=80", "Qarea1=120", "Hfact1=0.5", "Qfact1=0.25",
				"splashTargs1=ground,enemies", "abilList=Aslo", "manaN=9000", "mana0=9000", "regenMana=5");
	}

	@Override
	String items() {
		return String.join("\n", "[xi02]", "Name=Potion", "abilList=AIab", "HP=75", "droppable=1", "uses=2",
				"class=Permanent", "Level=1", //
				"[xi03]", "Name=Ring", "HP=75", "droppable=1", "class=Permanent", "Level=1");
	}

	@Override
	String destructables() {
		return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
	}

	@Override
	String abilities() {
		return String.join("\n", "[Aslo]", "code=Aslo", "levels=1", "Rng1=600", "Dur1=6", "HeroDur1=6", "Cost1=1",
				"Cool1=1", "targs1=ground,enemy", "DataA1=0.3", "DataB1=0.25", "BuffID1=Bslo", //
				"[AHad]", "code=AHad", "levels=1", "Area1=500", "targs1=ground,friend,self", "DataA1=1.5", "BuffID1=BHad", //
				"[AHtb]", "code=AHtb", "levels=1", "Rng1=1000", "Dur1=1", "HeroDur1=1", "Cost1=5", "Cool1=1", "DataA1=40",
				"Missilespeed=600", "MissileHoming=1", "targs1=ground,enemy", "BuffID1=BPSE", //
				"[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1", //
				"[Aloc]", "code=Aloc", "levels=1", //
				"[Aarm]", "code=AIde", "levels=1", "DataA1=1", //
				"[AIab]", "code=AIab", "levels=1", "DataA1=1", "DataB1=1", "DataC1=1");
	}

	@Override
	boolean needsDescribedSpells() {
		return true;
	}

	@Override
	String script() {
		return NATIVES + SCRIPT.replace("function LetGo ", String.join("\n", "function IsGone takes unit u returns boolean",
				"return GetUnitTypeId(u) == 0 or LoadInteger(table, GetHandleId(u), 2) == 0", "endfunction", "function LetGo "))
				.replace("call SaveInteger(table, GetHandleId(u), 1, 0)", "call SaveInteger(table, GetHandleId(u), 2, 1)");
	}

	@Override
	void before(final int step, final ContinuedGame game) {
		if (step == 5) {
			for (int i = 0; i < 14; i += 3) {
				game.order(game.unit("x0b2", 0, i), "Aslo", com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds.slowon,
						false);
			}
			game.game.getPlayer(0).setGold(1000000);
		}
	}

	static String describe(final ContinuedGame game) {
		final StringBuilder text = new StringBuilder();
		for (final String name : new String[] { "waves", "killed", "gone", "hired" }) {
			text.append(name).append(' ').append(game.game.getGlobalScope().getGlobal(name)).append(' ');
		}
		return text.toString().trim();
	}
}
