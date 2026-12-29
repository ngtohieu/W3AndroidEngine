package com.etheller.warsmash.parsers.jass.ai;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.BehaviorsAhead;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * Computer players of four ways to play (the first letter of their types: a, b, c, d) on a small map, without any game
 * data: types, numbers, map and scripts are made up here. The simulation, the natives and the script machine are the
 * real ones. Besides those that play a whole game there are forces like those of a mission, which send waves out of a
 * finished base, and players of a test's own script.
 */
final class AIPlayersWorld {
	static final int PLAYERS = 8;
	static final int SLOTS = 16;
	private static final int CELLS = 384;
	private static final float CENTER = CELLS * 16;
	private static final String RACES = "abcd";

	private static final String MISC = String.join("\n", "[Misc]", "AttackHalfAngle=0.5", "MaxCollisionRadius=200",
			"DecayTime=2", "BoneDecayTime=60", "DissipateTime=3", "StructureDecayTime=10", "BulletDeathTime=1",
			"CloseEnoughRange=500", "CallForHelp=600", "CreepCallForHelp=600", "AICallForHelp=600",
			"GuardDistance=600", "MaxGuardDistance=1000", "GuardReturnTime=5", "Dawn=6", "Dusk=18", "DayHours=24",
			"DayLength=480", "BuildingAngle=270", "RootAngle=225", "DamageBonusNormal=1,1.5,1,0.7,1,1,0.05,1",
			"DamageBonusPierce=2,0.75,1,0.35,1,0.5,0.05,1.5", "DamageBonusSiege=1,0.5,1,1.5,1,0.5,0.05,1.5",
			"DamageBonusMagic=1.25,0.75,2,0.35,1,0.5,0.05,1", "DamageBonusChaos=1,1,1,1,1,1,1,1",
			"DamageBonusSpells=1,1,1,1,1,0.7,0.05,1", "DamageBonusHero=1,1,1,0.5,1,1,0.05,1",
			"DamageBonusUnknown=1,1,1,1,1,1,1,1", "DefenseArmor=0.06", "EtherealDamageBonus=0,0,0,1.6,0,1.6,0",
			"NeedHeroXP=200", "NeedHeroXPFormulaA=1", "NeedHeroXPFormulaB=100", "GrantHeroXP=100,120",
			"GrantNormalXP=25", "HeroFactorXP=80,70,60", "UpkeepUsage=50,80", "UpkeepGoldTax=0,0.3",
			"UpkeepLumberTax=0,0", "MaxHeroLevel=10", "MaxUnitLevel=20", "HeroExpRange=1200", "StrAttackBonus=1",
			"StrHitPointBonus=25", "StrRegenBonus=0.05", "IntManaBonus=15", "IntRegenBonus=0.05",
			"AgiDefenseBonus=0.3", "AgiDefenseBase=-2", "AgiAttackSpeedBonus=0.02", "HeroAbilityLevelSkip=2",
			"DropItemRange=150", "GiveItemRange=150", "PickupItemRange=150", "FollowRange=300",
			"SpellCastRangeBuffer=300", "MinUnitSpeed=1", "MaxUnitSpeed=522", "MaxBldgSpeed=522",
			"HeroReviveLifeFactor=1", "HeroReviveManaStart=1", "ReviveBaseFactor=0.4", "ReviveLevelFactor=0.1", "ReviveMaxFactor=4",
			"ReviveTimeFactor=0.65", "ReviveMaxTimeFactor=2");

	private static final String WALKER = String.join("\n", "movetp=foot", "spd=270", "turnRate=0.6", "propWin=60",
			"collision=16", "cargoSize=1", "weapsOn=1", "atkType1=normal", "weapTp1=normal", "cool1=1.4", "dmgpt1=0.4",
			"backSw1=0.4",
			"dmgplus1=11", "dice1=1", "sides1=3", "rangeN1=90", "targs1=ground,structure", "acquire=500",
			"targType=ground", "defType=large", "sight=1400", "nsight=800", "deathType=3", "death=2", "HP=420",
			"regenHP=0.25", "regenType=always", "def=2", "level=2", "castpt=0.3", "castbsw=0.5", "prio=5");
	private static final String SHOOTER = String.join("\n", "rangeN1=500", "weapTp1=missile", "atkType1=pierce",
			"Missilespeed=900", "launchZ=60", "MissileHoming=1", "targs1=ground,structure,air");
	private static final String HOUSE = String.join("\n", "isbldg=1", "HP=900", "def=5", "defType=fort", "sight=900",
			"nsight=600", "targType=structure", "preventPlace=unbuildable", "death=2", "collision=72", "level=0",
			"reptm=60", "type=mechanical");

	private static final String NEUTRAL_UNITS = String.join("\n", //
			"[xMin]", "Name=Mine", HOUSE, "HP=10000", "abilList=Agld,Avul", "pathTex=own8", "canBuildOn=1", "race=other",
			"[xWel]", "Name=Well", HOUSE, "abilList=Ambt", "auto=Ambt", "manaN=100", "mana0=100", "regenMana=0.5",
			"pathTex=own4", "race=nightelf", //
			"[xBur]", "Name=Burrow", HOUSE, "abilList=Abun,Abtl,Astd", "weapsOn=1", "atkType1=pierce", "weapTp1=missile",
			"cool1=2", "dmgpt1=0.3", "dmgplus1=12", "dice1=1", "sides1=5", "rangeN1=700", "targs1=ground,air", "acquire=700",
			"Missilespeed=900", "pathTex=own4", "race=orc", //
			"[xSha]", "Name=Shade", WALKER, "weapsOn=0", "abilList=Agho", "race=undead", //
			"[xShp]", "Name=Still Shade", WALKER, "weapsOn=0", "abilList=xGh0", "race=undead", //
			"[xWar]", "Name=Ward", WALKER, "weapsOn=0", "type=ward", "race=other", //
			"[xGat]", "Name=Gate", HOUSE, "abilList=Awrp,Avul", "race=other", //
			"[ngad]", "Name=Dock", HOUSE, "HP=10000", "abilList=Aneu,Avul", "pathTex=own8", "race=other",
			"Sellunits=nzep", //
			"[nzep]", "Name=Balloon", WALKER, "weapsOn=0", "acquire=0", "movetp=fly", "moveHeight=240", "targType=air",
			"abilList=Acar,Aloa,Adro", "goldcost=240", "lumbercost=60", "bldtm=1", "stockMax=1", "stockRegen=40",
			"stockStart=0", "stockInitial=1", "race=other", //
			"[xCre]", "Name=Beast", WALKER, "HP=350", "race=creeps", "level=3", "bountyplus=20", "canSleep=0", //
			"[xCrs]", "Name=Stinger", WALKER, SHOOTER, "HP=300", "race=creeps", "level=3", "bountyplus=20");

	private static final String[] RACE_NAMES = { "human", "orc", "undead", "nightelf" };
	private static final String[] WORKER = { "abilList=Ahar,Arep", "abilList=Ahar,Arep", "abilList=Aaha,Arst",
			"abilList=Awha,Aren" };

	private static final String ABILITIES = String.join("\n", //
			"[Agld]", "code=Agld", "levels=1", "DataA1=12500", "DataB1=1", "DataC1=1", //
			"[Avul]", "code=Avul", "levels=1", "[Aalr]", "code=Aalr", "levels=1", //
			"[Ambt]", "code=Ambt", "levels=1", "Area1=400", "DataA1=0.5", "DataB1=0.5", "DataC1=10", "DataE1=1",
			"targs1=air,ground,friend,organic", //
			"[Abun]", "code=Abun", "levels=1", "DataA1=4", "Dur1=0.4", "Rng1=300", "targs1=ground,player", //
			"[Abtl]", "code=Abtl", "levels=1", "Area1=2000", "UnitID1=aWor", "DataB1=1", //
			"[Astd]", "code=Astd", "levels=1", //
			"[Agho]", "code=Agho", "levels=1", "DataA1=1", "DataB1=1", "DataC1=1", //
			"[xGh0]", "code=Agho", "levels=1", "DataA1=0", "DataB1=1", "DataC1=1", //
			"[Awrp]", "code=Awrp", "levels=1", "DataA1=200", "DataB1=200", //
			"[Aneu]", "code=Aneu", "levels=1", "DataA1=600", "DataB1=1", "DataC1=1", "DataD1=1", //
			"[Ahar]", "code=Ahar", "levels=1", "DataA1=1", "DataB1=10", "DataC1=10", "Rng1=116", "Dur1=1",
			"targs1=tree", //
			"[xAhl]", "code=Ahrl", "levels=1", "DataA1=2", "DataB1=20", "Rng1=116", "Dur1=1", "targs1=tree", //
			"[Aaha]", "code=Aaha", "levels=1", "Rng1=500", "Dur1=5", //
			"[Awha]", "code=Awha", "levels=1", "DataA1=5", "DataC1=130", "Rng1=800", "Dur1=8", "targs1=tree", //
			"[xArg]", "code=Artn", "levels=1", "DataA1=1", "DataB1=1", //
			"[xArl]", "code=Artn", "levels=1", "DataA1=0", "DataB1=1", //
			"[Abgm]", "code=Abgm", "levels=1", "DataA1=10", "DataB1=5", "DataC1=5", "DataD1=250", //
			"[Aegm]", "code=Aegm", "levels=1", "DataA1=10", "DataB1=1", //
			"[Aenc]", "code=Aenc", "levels=1", "DataA1=5", "Rng1=250", "targs1=ground,player", //
			"[Aent]", "code=Aent", "levels=1", "Rng1=1200", "UnitID1=dMin", "targs1=ground,structure,neutral", //
			"[Arep]", "code=Arep", "levels=1", "Rng1=100", "DataA1=0.35", "DataB1=1.5", "DataC1=0.15", "DataD1=0.6",
			"targs1=ground,structure,mechanical,friend,player", //
			"[Arst]", "code=Arst", "levels=1", "Rng1=100", "DataA1=0.35", "DataB1=1.5",
			"targs1=ground,structure,mechanical,friend,player", //
			"[Aren]", "code=Aren", "levels=1", "Rng1=100", "DataA1=0.35", "DataB1=1.5",
			"targs1=ground,structure,mechanical,friend,player", //
			"[Acar]", "code=Acar", "levels=1", "DataA1=8", "Rng1=200", "targs1=ground,friend", //
			"[Aloa]", "code=Aloa", "levels=1", "Rng1=200", "targs1=ground,player", //
			"[Adro]", "code=Adro", "levels=1", "Rng1=200", //
			"[AHds]", "code=AHds", "levels=3", "Dur1=30", "HeroDur1=30", "Cost1=25", "Cool1=35", "BuffID1=BHds",
			"reqLevel=1", //
			"[AHwe]", "code=AHwe", "levels=3", "Dur1=60", "HeroDur1=60", "Cost1=20", "Cool1=20", "DataA1=1",
			"UnitID1=aFoo", "BuffID1=BHwe", "reqLevel=1", //
			"[AHad]", "code=AHad", "levels=3", "Area1=900", "targs1=ground,friend,self", "DataA1=1.5",
			"BuffID1=BHad", "reqLevel=1", //
			"[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1");

	private static final String TREES = String.join("\n", "[xTre]", "Name=Tree", "HP=600", "targType=tree",
			"pathTex=own4");

	private static final String NATIVES = String.join("\n", //
			"native Sleep takes real seconds returns nothing", "native StartThread takes code func returns nothing",
			"native MeleeDifficulty takes nothing returns integer", "native SetMeleeAI takes nothing returns nothing",
			"native CreateCaptains takes nothing returns nothing",
			"native GetUnitCount takes integer id returns integer",
			"native GetUnitCountDone takes integer id returns integer",
			"native GetTownUnitCount takes integer id, integer tn, boolean dn returns integer",
			"native GetUnitGoldCost takes integer id returns integer",
			"native GetUnitWoodCost takes integer id returns integer",
			"native SetProduce takes integer qty, integer id, integer town returns boolean",
			"native SetUpgrade takes integer id returns boolean",
			"native GetUpgradeLevel takes integer id returns integer",
			"native GetUpgradeGoldCost takes integer id returns integer",
			"native SetHeroLevels takes code func returns nothing", "native GetHeroLevelAI takes nothing returns integer",
			"native SetNewHeroes takes boolean state returns nothing",
			"native SetPeonsRepair takes boolean state returns nothing",
			"native SetHeroesTakeItems takes boolean state returns nothing",
			"native SetHeroesFlee takes boolean state returns nothing",
			"native SetUnitsFlee takes boolean state returns nothing",
			"native SetGroupsFlee takes boolean state returns nothing",
			"native SetIgnoreInjured takes boolean state returns nothing",
			"native SetWatchMegaTargets takes boolean state returns nothing",
			"native SetTargetHeroes takes boolean state returns nothing",
			"native ClearHarvestAI takes nothing returns nothing",
			"native HarvestGold takes integer town, integer peons returns nothing",
			"native HarvestWood takes integer town, integer peons returns nothing",
			"native TownHasMine takes integer townid returns boolean",
			"native TownHasHall takes integer townid returns boolean",
			"native TownThreatened takes nothing returns boolean", "native GetMinesOwned takes nothing returns integer",
			"native GetNextExpansion takes nothing returns integer", "native GetExpansionFoe takes nothing returns unit",
			"native GetExpansionPeon takes nothing returns unit",
			"native SetExpansion takes unit peon, integer id returns boolean",
			"native InitAssault takes nothing returns nothing",
			"native AddAssault takes integer qty, integer id returns boolean",
			"native AddDefenders takes integer qty, integer id returns boolean",
			"native RemoveInjuries takes nothing returns nothing", "native CaptainIsFull takes nothing returns boolean",
			"native CaptainIsEmpty takes nothing returns boolean",
			"native CaptainGroupSize takes nothing returns integer",
			"native CaptainReadiness takes nothing returns integer",
			"native CaptainRetreating takes nothing returns boolean",
			"native CaptainAtGoal takes nothing returns boolean",
			"native CaptainInCombat takes boolean attack_captain returns boolean",
			"native CaptainIsHome takes nothing returns boolean", "native CaptainGoHome takes nothing returns nothing",
			"native ClearCaptainTargets takes nothing returns nothing",
			"native AttackMoveKill takes unit target returns nothing",
			"native GetCreepCamp takes integer min, integer max, boolean flyers_ok returns unit",
			"native StartGetEnemyBase takes nothing returns nothing",
			"native WaitGetEnemyBase takes nothing returns boolean", "native GetEnemyBase takes nothing returns unit",
			"native GetEnemyExpansion takes nothing returns unit", "native GetMegaTarget takes nothing returns unit",
			"native UnitAlive takes unit id returns boolean", "native PurchaseZeppelin takes nothing returns nothing",
			"native OwnGold takes nothing returns integer", "native OwnWood takes nothing returns integer",
			"native OwnFood takes nothing returns integer", "native OwnFoodCap takes nothing returns integer",
			"native IsPeaceful takes nothing returns boolean",
			"native SetCampaignAI takes nothing returns nothing",
			"native SetReplacementCount takes integer qty returns nothing",
			"native GroupTimedLife takes boolean state returns nothing",
			"native SetSlowChopping takes boolean state returns nothing",
			"native SetRandomPaths takes boolean state returns nothing",
			"native SetSmartArtillery takes boolean state returns nothing",
			"native StopGathering takes nothing returns nothing",
			"native AddGuardPost takes integer id, real x, real y returns nothing",
			"native FillGuardPosts takes nothing returns nothing", "native ReturnGuardPosts takes nothing returns nothing",
			"native SetCaptainHome takes integer which, real x, real y returns nothing",
			"native ResetCaptainLocs takes nothing returns nothing",
			"native ShiftTownSpot takes real x, real y returns nothing",
			"native TeleportCaptain takes real x, real y returns nothing",
			"native AttackMoveXY takes integer x, integer y returns nothing",
			"native SuicideUnit takes integer count, integer id returns nothing",
			"native SuicideUnitEx takes integer count, integer id, integer whichPlayer returns nothing",
			"native SuicidePlayer takes player id, boolean check_full returns boolean",
			"native SuicidePlayerUnits takes player id, boolean check_full returns boolean",
			"native IgnoredUnits takes integer id returns integer",
			"native CommandsWaiting takes nothing returns integer", "native GetLastCommand takes nothing returns integer",
			"native GetLastData takes nothing returns integer", "native PopLastCommand takes nothing returns nothing",
			"native Player takes integer number returns player", "native Say takes integer value returns nothing", "");

	private static final String WANT = String.join("\n", //
			"globals", "integer rounds = 0", "integer waves = 0", "integer grade = 2", "integer towns = 0", "endglobals", //
			"function heroSkill takes nothing returns integer", "local integer turn = GetHeroLevelAI()", "if turn > 3 then",
			"set turn = turn - 3", "endif", "if turn > 3 then", "set turn = turn - 3", "endif", "if turn == 1 then",
			"return 'AHds'", "elseif turn == 2 then", "return 'AHad'", "endif", "return 'AHwe'", "endfunction", //
			"function want takes integer qty, integer id, integer town returns nothing",
			"local integer have = GetUnitCount(id)", "if have >= qty then", "return", "endif",
			"if OwnGold() < GetUnitGoldCost(id) or OwnWood() < GetUnitWoodCost(id) then", "return", "endif",
			"call SetProduce(qty - have, id, town)", "endfunction", //
			"function farms takes nothing returns nothing", "if OwnFoodCap() - OwnFood() < 8 and OwnFoodCap() < 90 then",
			"if GetUnitCount(@far) == GetUnitCountDone(@far) then",
			"call want(GetUnitCount(@far) + 1, @far, 0)", "endif", "endif", "endfunction", "");

	private static final String SCRIPT = String.join("\n", //
			"function work takes nothing returns nothing", "local integer town = 1", "call ClearHarvestAI()",
			"call HarvestGold(0, 5)", "call HarvestWood(0, 2)", "loop", "exitwhen town > 6",
			"if TownHasMine(town) and (TownHasHall(town) or @minetown) then", "call HarvestGold(town, 5)", "endif",
			"set town = town + 1", "endloop", "call HarvestWood(0, 20)", "endfunction", //
			"function expand takes nothing returns nothing", "local unit foe = null",
			"if GetMinesOwned() > grade or GetNextExpansion() == -1 then", "return", "endif",
			"if GetUnitCount(@exp) != GetUnitCountDone(@exp) then", "return", "endif",
			"if OwnGold() < GetUnitGoldCost(@exp) or OwnWood() < GetUnitWoodCost(@exp) then", "return", "endif",
			"set foe = GetExpansionFoe()", "if foe == null then",
			"call SetExpansion(GetExpansionPeon(), @exp)", "endif", "endfunction", //
			"function builder takes nothing returns nothing", "loop", "set rounds = rounds + 1", "call work()",
			"call want(1, @hal, 0)", "@extra", "call want(@start, @wor, 0)", "call farms()", "call want(1, @bar, 0)",
			"call want(1, @alt, 0)", "call want(3, @foo, -1)", "call want(1, @her, -1)", "call want(1, @mil, 0)",
			"call want(3, @sho, -1)", "if rounds > 100 then", "call expand()", "call want(2, @bar, 0)",
			"call want(@crew, @wor, -1)", "call want(grade, @tow, 0)", "call want(1, @ha2, 0)",
			"call SetUpgrade(@upg)", "call want(2, @hea, -1)", "call want(3 * grade, @foo, -1)",
			"call want(3 * grade, @sho, -1)", "call want(3, @fly, -1)", "endif", "call Sleep(2)", "endloop",
			"endfunction", //
			"function pick takes nothing returns unit", "local unit target = null", "set waves = waves + 1",
			"if waves > 3 and GetMinesOwned() <= grade then", "set target = GetExpansionFoe()", "endif",
			"if target == null and (waves - (waves / 3) * 3 != 0 or IsPeaceful()) then",
			"set target = GetCreepCamp(0, 60, true)", "endif", "if target == null and not IsPeaceful() then",
			"set target = GetMegaTarget()", "if target == null then", "set target = GetEnemyExpansion()", "endif",
			"if target == null then", "call StartGetEnemyBase()", "loop", "exitwhen not WaitGetEnemyBase()",
			"call Sleep(1)", "endloop", "set target = GetEnemyBase()", "endif", "endif", "return target", "endfunction", //
			"function fight takes nothing returns nothing", "local unit target = null", "local integer time = 0",
			"call Sleep(120 - 20 * grade)", "loop", "call InitAssault()", "call AddAssault(1, @her)",
			"call AddAssault(3 * grade, @foo)", "call AddAssault(3 * grade, @sho)", "call AddAssault(2, @hea)",
			"call AddAssault(3, @fly)", "call AddDefenders(2, @foo)", "if grade < 3 then", "call RemoveInjuries()", "endif",
			"set time = 0", "loop", "exitwhen CaptainIsFull() or time > 40", "call Sleep(2)", "set time = time + 2",
			"endloop", "if not CaptainIsEmpty() and CaptainGroupSize() > 2 then", "set target = pick()",
			"if target != null then", "if grade == 3 and waves == 4 then", "call PurchaseZeppelin()", "endif",
			"call AttackMoveKill(target)", "set time = 0", "loop", "call Sleep(3)", "set time = time + 3",
			"exitwhen not UnitAlive(target) or CaptainIsEmpty() or CaptainRetreating() or time > 180",
			"if CaptainAtGoal() and not CaptainInCombat(true) then", "exitwhen time > 60", "endif", "endloop", "endif",
			"call ClearCaptainTargets()", "call CaptainGoHome()", "set time = 0", "loop",
			"exitwhen CaptainIsHome() or CaptainIsEmpty() or time > 60", "call Sleep(3)", "set time = time + 3",
			"endloop", "endif", "call Sleep(25 - 5 * grade)", "endloop", "endfunction", //
			"function main takes nothing returns nothing", "set grade = MeleeDifficulty()", "call SetMeleeAI()",
			"call SetHeroLevels(function heroSkill)", "call SetNewHeroes(true)", "call SetPeonsRepair(true)",
			"call SetHeroesTakeItems(true)", "call SetHeroesFlee(true)", "call SetUnitsFlee(grade > 1)",
			"call SetGroupsFlee(grade > 1)", "call SetIgnoreInjured(grade > 1)", "call SetWatchMegaTargets(true)",
			"call SetTargetHeroes(true)", "call CreateCaptains()", "call Sleep(1)", "call StartThread(function builder)",
			"call StartThread(function fight)", "loop", "call Sleep(1000)", "endloop", "endfunction", "");

	/** Waves out of a finished base, one way of sending them after the other, and orders of the map in between. */
	private static final String FORCE = String.join("\n", //
			"function builder takes nothing returns nothing", "loop", "call ClearHarvestAI()", "call HarvestGold(0, 5)",
			"call HarvestWood(0, 3)", "@extra", "call want(8, @wor, 0)", "call farms()", "call want(1, @bar, 0)",
			"call want(1, @alt, 0)", "call want(1, @mil, 0)", "call want(1, @her, -1)", "call want(2, @tow, 0)",
			"call want(6 + waves / 4, @foo, -1)", "call want(4 + waves / 4, @sho, -1)", "call want(1, @ha2, 0)",
			"call want(2, @hea, -1)", "call want(2, @fly, -1)", "call FillGuardPosts()", "call ReturnGuardPosts()",
			"call Sleep(3)", "endloop", "endfunction", //
			"function form takes nothing returns nothing", "local integer time = 0", "loop", "call InitAssault()",
			"call AddAssault(1, @her)", "call AddAssault(4, @foo)", "call AddAssault(3, @sho)",
			"call AddAssault(1, @hea)", "call AddAssault(1, @fly)", "exitwhen CaptainIsFull() or time > 60",
			"call RemoveInjuries()", "call Sleep(3)", "set time = time + 3", "endloop", "endfunction", //
			"function send takes nothing returns nothing", "local integer way = waves - (waves / 4) * 4",
			"local integer foe = waves - (waves / @foes) * @foes", "if way == 0 then",
			"call SuicidePlayer(Player(foe), false)", "elseif way == 1 then", "call SuicideUnitEx(4, @foo, foe)",
			"call SuicideUnitEx(3, @sho, foe)", "call SuicideUnit(1, @hea)", "elseif way == 2 then",
			"call AttackMoveXY(6144, 6144)", "else", "call SuicidePlayerUnits(Player(foe), true)", "endif",
			"endfunction", //
			"function attack takes nothing returns nothing", "local integer time = 0", "call Sleep(60)", "loop",
			"set waves = waves + 1", "call form()", "call send()", "call Say(waves)", "set time = 0", "loop", "call Sleep(5)",
			"set time = time + 5",
			"exitwhen CaptainIsEmpty() or CaptainRetreating() or time > 180 or (CaptainAtGoal() and time > 90)", "endloop",
			"call ClearCaptainTargets()", "call CaptainGoHome()", "call AddDefenders(2, @foo)", "call Sleep(20)",
			"endloop", "endfunction", //
			"function obey takes nothing returns nothing", "local integer command = 0", "local integer data = 0", "loop",
			"loop", "exitwhen CommandsWaiting() == 0", "set command = GetLastCommand()", "set data = GetLastData()",
			"call PopLastCommand()", "if command == 1 then", "call SuicideUnitEx(2, @sho, data)",
			"elseif command == 2 then", "call SetTargetHeroes(data == 1)", "elseif command == 3 then",
			"call ShiftTownSpot(6144, 6144)", "call ResetCaptainLocs()", "elseif command == 4 then",
			"call SetUnitsFlee(data == 1)", "call SetHeroesFlee(data == 1)", "call SetGroupsFlee(data == 1)", "endif",
			"endloop", "call Sleep(1)", "endloop", "endfunction", //
			"function main takes nothing returns nothing", "set grade = MeleeDifficulty()", "call SetCampaignAI()",
			"call SetReplacementCount(1)", "call GroupTimedLife(false)", "call SetSlowChopping(true)",
			"call SetRandomPaths(true)", "call SetSmartArtillery(true)", "call SetPeonsRepair(true)",
			"call SetIgnoreInjured(false)", "call SetWatchMegaTargets(false)", "call SetHeroLevels(function heroSkill)",
			"call StopGathering()", "call CreateCaptains()", "call StartThread(function builder)",
			"call StartThread(function attack)", "call StartThread(function obey)", "loop", "call Sleep(1000)", "endloop",
			"endfunction", "");

	enum Ground {
		OPEN,
		/** Walls between the players, with two gaps each a few units fit through side by side. */
		GAPS,
		/** Each player on an island of its own, water between them and round the land in the middle. */
		ISLANDS,
		/** Gold right beside the hall, for the first and the second town. */
		NEAR_MINES,
		/** A long way from the hall to the gold. */
		FAR_MINES
	}

	static final class PlayerEnvironment extends JassAIEnvironment {
		PlayerEnvironment(final JassProgram program, final CSimulation game, final int player) {
			super(program, null, null, null, game, player, null);
		}

		int errors() {
			return (int) TestObjects.get(this, "errors");
		}
	}

	private static final CUnitAnimationListener ANIMATIONS = proxy(CUnitAnimationListener.class);

	final CSimulation game;
	final List<PlayerEnvironment> ai = new ArrayList<>();
	/** What the scripts said, in the order they said it. */
	final List<Integer> said = new ArrayList<>();
	private final int players;
	private final boolean peaceful;
	private final Ground ground;
	private final Random layout;

	/**
	 * @param seed   moves races, difficulties, trees and creeps around
	 * @param peaceful whether the players leave each other alone and only fight creeps
	 */
	AIPlayersWorld(final int seed, final boolean peaceful) throws Exception {
		this(seed, peaceful, Collections.nCopies(PLAYERS, SCRIPT));
	}

	/** So many computer players that play the whole game, and after them the forces that send waves against them. */
	static AIPlayersWorld withForces(final int seed, final int players, final int forces) throws Exception {
		final List<String> scripts = new ArrayList<>(Collections.nCopies(players, SCRIPT));
		scripts.addAll(Collections.nCopies(forces, FORCE.replace("@foes", String.valueOf(players))));
		final AIPlayersWorld world = new AIPlayersWorld(seed, false, scripts);
		for (int i = players; i < (players + forces); i++) {
			world.game.getPlayer(i).setGold(50000);
			world.game.getPlayer(i).setLumber(25000);
		}
		return world;
	}

	/** Players with a hall and five workers each that run nothing but the script given; null for none. */
	static AIPlayersWorld withScripts(final String... scripts) throws Exception {
		return new AIPlayersWorld(0, false, Arrays.asList(scripts));
	}

	/** The whole game with the units, trees, abilities and upgrades of the data, made of {@link #objectTexts}. */
	static AIPlayersWorld withData(final int seed, final Warcraft3MapRuntimeObjectData data) throws Exception {
		return new AIPlayersWorld(seed, false, Collections.nCopies(PLAYERS, SCRIPT), data);
	}

	/** Four players, one of each race, that play the whole game on a map with more types of units and abilities. */
	static AIPlayersWorld withMore(final int seed, final String units, final String abilities) throws Exception {
		return new AIPlayersWorld(seed, false, Collections.nCopies(4, SCRIPT), null, units, abilities);
	}

	/** The units, trees, abilities and upgrades of the game, each as the text of its profile. */
	static String[] objectTexts() {
		final StringBuilder units = new StringBuilder(NEUTRAL_UNITS).append('\n');
		for (int i = 0; i < RACES.length(); i++) {
			units.append(raceUnits(i)).append('\n');
		}
		return new String[] { units.toString(), TREES, ABILITIES, upgrades() };
	}

	/** So many players, their races and difficulties by the seed, that play the whole game on the ground given. */
	static AIPlayersWorld on(final Ground ground, final int seed, final int players, final String units,
			final String abilities) throws Exception {
		return new AIPlayersWorld(seed, false, Collections.nCopies(players, SCRIPT), null, units, abilities, ground);
	}

	private AIPlayersWorld(final int seed, final boolean peaceful, final List<String> scripts) throws Exception {
		this(seed, peaceful, scripts, null);
	}

	private AIPlayersWorld(final int seed, final boolean peaceful, final List<String> scripts,
			final Warcraft3MapRuntimeObjectData data) throws Exception {
		this(seed, peaceful, scripts, data, "", "");
	}

	private AIPlayersWorld(final int seed, final boolean peaceful, final List<String> scripts,
			final Warcraft3MapRuntimeObjectData data, final String moreUnits, final String moreAbilities) throws Exception {
		this(seed, peaceful, scripts, data, moreUnits, moreAbilities, Ground.OPEN);
	}

	private AIPlayersWorld(final int seed, final boolean peaceful, final List<String> scripts,
			final Warcraft3MapRuntimeObjectData data, final String moreUnits, final String moreAbilities, final Ground ground)
			throws Exception {
		this.ground = ground;
		this.players = scripts.size();
		this.peaceful = peaceful;
		this.layout = new Random(seed);
		final Files before = Gdx.files;
		Gdx.files = (Files) Proxy.newProxyInstance(AIPlayersWorld.class.getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, args) -> new FileHandle(new File("assets", (String) args[0])));
		try {
			this.game = createSimulation(seed, data, moreUnits, moreAbilities);
		}
		finally {
			Gdx.files = before;
		}
		final JassProgram program = new JassProgram();
		this.game.setGlobalScope(program.getGlobalScope());
		this.game.setPlayableMapArea(this.game.getEntireMapBounds());
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "simulation", this.game);
		TestObjects.set(viewer, "worldScene",
				TestObjects.allocate(Class.forName("com.etheller.warsmash.viewer5.WorldScene")));
		place(seed);
		for (int i = 0; i < this.players; i++) {
			if (scripts.get(i) != null) {
				startComputerPlayer(program, viewer, i, race(seed, i), scripts.get(i));
			}
		}
	}

	static char race(final int seed, final int player) {
		return RACES.charAt((player + seed) % RACES.length());
	}

	static AIDifficulty difficulty(final int seed, final int player) {
		return AIDifficulty.VALUES[(player + (player / 4) + seed) % AIDifficulty.VALUES.length];
	}

	static War3ID id(final char race, final String name) {
		return War3ID.fromString(name.equals("Her") ? Character.toUpperCase(race) + "Her" : race + name);
	}

	private static String raceUnits(final int index) {
		final char r = RACES.charAt(index);
		final String race = "race=" + RACE_NAMES[index];
		final String houses = Arrays.asList("Hal", "Far", "Bar", "Alt", "Mil", "Tow").stream().map((name) -> r + name)
				.reduce((a, b) -> a + "," + b).get() + (index == 2 ? ",cMin" : "");
		final String ancient = index == 3 ? "type=ancient,mechanical" : "";
		final String returns = index == 3 ? "" : ",xArg";
		final String hall = String.join("\n", HOUSE, race, "HP=1500", "type=townhall,mechanical", "pathTex=own8",
				"collision=120", "goldcost=350", "lumbercost=180", "bldtm=100", "fmade=11", "Trains=" + r + "Wor",
				"abilList=" + (index == 3 ? "Aent" : "xArg"));
		return String.join("\n", //
				"[" + r + "Hal]", "Name=Hall", hall, "Upgrade=" + r + "Ha2", //
				"[" + r + "Ha2]", "Name=Keep", hall, "goldcost=600", "lumbercost=300", "bldtm=120",
				"DependencyOr=" + r + "Hal", "HP=2000", //
				"[" + r + "Far]", "Name=Farm", HOUSE, race, "HP=500", "fmade=8", "goldcost=80", "lumbercost=20",
				"bldtm=35", "pathTex=own4", "collision=48", //
				"[" + r + "Bar]", "Name=Barracks", HOUSE, race, ancient, "goldcost=160", "lumbercost=60", "bldtm=60",
				"pathTex=own6", "Trains=" + r + "Foo," + r + "Sho," + r + "Hea," + r + "Fly", //
				"[" + r + "Alt]", "Name=Altar", HOUSE, race, "goldcost=180", "lumbercost=50", "bldtm=60", "pathTex=own6",
				"Trains=" + Character.toUpperCase(r) + "Her", "Revive=1", //
				"[" + r + "Mil]", "Name=Mill", HOUSE, race, "goldcost=120", "bldtm=60", "pathTex=own6",
				"Researches=" + "R" + r + "01", index == 3 ? "" : "abilList=xArl", //
				"[" + r + "Tow]", "Name=Tower", HOUSE, race, ancient, "HP=500", "goldcost=100", "lumbercost=40",
				"bldtm=50", "pathTex=own4", "weapsOn=1", "atkType1=pierce", "weapTp1=missile", "cool1=1", "dmgpt1=0.3",
				"dmgplus1=12", "dice1=1", "sides1=5", "rangeN1=700", "targs1=ground,air", "acquire=700",
				"Missilespeed=900", "Requires=" + r + "Mil", //
				"[" + r + "Wor]", "Name=Worker", WALKER, race, index == 3 ? "weapsOn=0" : "", "HP=220", "acquire=0",
				"level=1", "type=peon", "Builds=" + houses, WORKER[index], "goldcost=75", "bldtm=15", "fused=1", //
				"[" + r + "Foo]", "Name=Fighter", WALKER, race, "goldcost=135", "bldtm=20", "fused=2",
				"upgrades=R" + r + "01", index == 2 ? "abilList=xAhl" : "", //
				"[" + r + "Sho]", "Name=Shooter", WALKER, SHOOTER, race, "goldcost=150", "lumbercost=20", "bldtm=25",
				"fused=2", "Requires=" + r + "Mil", "upgrades=R" + r + "01", //
				"[" + r + "Hea]", "Name=Breaker", WALKER, SHOOTER, race, "HP=700", "goldcost=220", "lumbercost=70",
				"bldtm=40", "fused=4", "spd=220", "collision=32", "Requires=" + r + "Ha2", //
				"[" + r + "Fly]", "Name=Flyer", WALKER, SHOOTER, race, "movetp=fly", "moveHeight=240", "targType=air",
				"goldcost=200", "lumbercost=30", "bldtm=30", "fused=3", "collision=24", "Requires=" + r + "Ha2", //
				"[" + Character.toUpperCase(r) + "Her]", "Name=Hero", WALKER, race, "STR=22", "AGI=13", "INT=17",
				"STRplus=2.7", "AGIplus=1.5", "INTplus=1.8", "Primary=STR", "Propernames=One,Two", "nameCount=2",
				"goldcost=425", "lumbercost=100", "bldtm=55", "fused=5", "collision=32", "HP=100", "level=5",
				"abilList=AInv", "heroAbilList=AHds,AHwe,AHad", //
				index == 2 ? String.join("\n", "[cMin]", "Name=Taken Mine", HOUSE, race, "pathTex=own8", "isBuildOn=1",
						"goldcost=255", "lumbercost=200", "bldtm=80", "abilList=Abgm") : "",
				index == 3 ? String.join("\n", "[dMin]", "Name=Grown Mine", HOUSE, race, "pathTex=own8", "goldcost=0",
						"bldtm=40", "abilList=Aegm,Aenc,Aloa") : "");
	}

	private static String upgrades() {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < RACES.length(); i++) {
			text.append("[R").append(RACES.charAt(i)).append("01]\nName=Blades,Blades\nclass=melee\nmaxlevel=3\n"
					+ "goldbase=100\nlumberbase=50\ntimebase=60\neffect1=ratx\nbase1=2\nmod1=2\nrace=")
					.append(RACE_NAMES[i]).append('\n');
		}
		return text.toString();
	}

	private static DataTable table(final String text) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	private static WarcraftData objects(final String text) throws IOException {
		final WarcraftData data = new WarcraftData((WorldEditStrings) null);
		data.add(table(text), "Profile", true);
		return data;
	}

	private static float[] around(final int index, final int count, final float radius) {
		final double angle = (2 * Math.PI * (index + 0.5)) / count;
		return new float[] { CENTER + (float) (StrictMath.cos(angle) * radius),
				CENTER + (float) (StrictMath.sin(angle) * radius) };
	}

	private CSimulation createSimulation(final int seed, final Warcraft3MapRuntimeObjectData data, final String moreUnits,
			final String moreAbilities) throws IOException {
		final CRaceManager races = new CRaceManager();
		races.addRace("Human", 1, 1);
		races.addRace("Orc", 2, 2);
		races.addRace("Undead", 3, 3);
		races.addRace("NightElf", 4, 4);
		races.build();
		final War3MapConfig config = new War3MapConfig(SLOTS);
		for (int i = 0; i < this.players; i++) {
			final CBasePlayer player = config.getPlayer(i);
			player.setController(CMapControl.COMPUTER);
			player.setSlotState(CPlayerSlotState.PLAYING);
			player.setTeam(i);
			player.setAIDifficulty(difficulty(seed, i));
			player.setRacePref(races.getRacePreferenceById(1 + ((i + seed) % RACES.length())));
			player.forceStartLocation(i);
			final float[] start = around(i, this.players, 4400);
			config.getStartLoc(i).setX(start[0]);
			config.getStartLoc(i).setY(start[1]);
		}
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(pathing());
		final CPathingTextures textures = new CPathingTextures(null);
		@SuppressWarnings("unchecked")
		final Map<String, ArgbImage> known = (Map<String, ArgbImage>) TestObjects.get(textures, "textures");
		for (int size = 4; size <= 8; size += 2) {
			final int[] footprint = new int[size * size];
			Arrays.fill(footprint, 0xFFFF00FF);
			known.put("own" + size, new ArgbImage(size, size, footprint));
		}
		final String[] texts = objectTexts();
		BehaviorsAhead.handToNextWorld();
		return new CSimulation(config, 25, 1,
				new GameDataConstants(1, races, SLOTS, null, false, false, false, 0, false, false), table(MISC),
				data == null ? objects(texts[0] + moreUnits) : data.getUnits(), objects(""),
				data == null ? objects(texts[1]) : data.getDestructibles(),
				data == null ? objects(texts[2] + '\n' + moreAbilities) : data.getAbilities(),
				data == null ? objects(texts[3]) : data.getUpgrades(),
				new DataTable(StringBundle.EMPTY), renderer(), textures, new PathingGrid(wpm, new float[] { 0, 0 }),
				terrain(), new Rectangle(0, 0, CELLS * 32, CELLS * 32), new Random(seed),
				proxy(CommandErrorListener.class));
	}

	/** Where a ship lies between the island of the player and the land in the middle. */
	float[] channel(final int player) {
		return around(player, this.players, 2720);
	}

	/** The shores of the player's island and of the land in the middle, across the channel from each other. */
	float[] shore(final int player, final boolean middle) {
		return around(player, this.players, middle ? 2350 : 3080);
	}

	private short[] pathing() {
		final short[] cells = new short[CELLS * CELLS];
		for (int i = 0; i < cells.length; i++) {
			final float x = ((i % CELLS) * 32) + 16;
			final float y = ((i / CELLS) * 32) + 16;
			if (this.ground == Ground.ISLANDS) {
				boolean land = distance(x, y, CENTER, CENTER) < 2500;
				for (int player = 0; player < this.players; player++) {
					final float[] start = around(player, this.players, 4400);
					land |= distance(x, y, start[0], start[1]) < 1450;
				}
				cells[i] = land ? PathingGrid.PathingFlags.UNSWIMABLE
						: (short) (PathingGrid.PathingFlags.UNWALKABLE | PathingGrid.PathingFlags.UNBUILDABLE);
			}
			else if (this.ground == Ground.GAPS) {
				final double away = distance(x, y, CENTER, CENTER);
				if ((away < 1200) || (Math.abs(away - 2900) < 64) || (Math.abs(away - 5000) < 64)) {
					continue;
				}
				for (int player = 0; player < this.players; player++) {
					final double angle = (2 * Math.PI * (player + 1)) / this.players;
					final double along = ((x - CENTER) * StrictMath.cos(angle)) + ((y - CENTER) * StrictMath.sin(angle));
					final double across = ((y - CENTER) * StrictMath.cos(angle)) - ((x - CENTER) * StrictMath.sin(angle));
					if ((along > 0) && (Math.abs(across) < 56)) {
						cells[i] = PathingGrid.PathingFlags.UNWALKABLE | PathingGrid.PathingFlags.UNBUILDABLE;
					}
				}
			}
		}
		return cells;
	}

	private static double distance(final float x, final float y, final float toX, final float toY) {
		return Math.sqrt(((x - toX) * (x - toX)) + ((y - toY) * (y - toY)));
	}

	private static CTerrainData terrain() throws IOException {
		final int corners = (CELLS / 4) + 1;
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			ParseUtils.writeWar3ID(out, War3ID.fromString("W3E!"));
			out.writeInt(11);
			out.write('L');
			out.writeInt(0);
			out.writeInt(1);
			ParseUtils.writeWar3ID(out, War3ID.fromString("Xgrs"));
			out.writeInt(0);
			out.writeInt(corners);
			out.writeInt(corners);
			out.writeFloat(0);
			out.writeFloat(0);
			for (int i = 0; i < (corners * corners); i++) {
				out.writeShort(8192);
				out.writeShort(8192);
				out.write(0);
				out.write(0);
				out.write(2);
			}
		}
		return new CTerrainData(
				new War3MapW3e(new LittleEndianDataInputStream(new ByteArrayInputStream(bytes.toByteArray()))), 'L');
	}

	private void place(final int seed) {
		final int passive = SLOTS - 1;
		final int hostile = SLOTS - 4;
		for (int i = 0; i < this.players; i++) {
			final float[] start = around(i, this.players, 4400);
			final char race = race(seed, i);
			final float outX = (start[0] - CENTER) / 4400;
			final float outY = (start[1] - CENTER) / 4400;
			final int mineAway = this.ground == Ground.NEAR_MINES ? 550 : this.ground == Ground.FAR_MINES ? 1400 : 800;
			final float mineX = snap(start[0] + (outX * mineAway));
			final float mineY = snap(start[1] + (outY * mineAway));
			final CUnit mine = this.game.createUnit(War3ID.fromString("xMin"), passive, mineX, mineY, 270);
			mine.setGold(12500);
			final CUnit hall = this.game.createUnit(id(race, "Hal"), i, snap(start[0]), snap(start[1]), 270);
			this.game.getPlayer(i).setUnitFoodMade(hall, 11);
			for (int w = 0; w < 5; w++) {
				this.game.createUnit(id(race, "Wor"), i, start[0] + ((w - 2) * 60) - (outX * 350),
						start[1] - (outY * 350), 0);
			}
			this.game.getPlayer(i).setGold(500);
			this.game.getPlayer(i).setLumber(300);
			trees(start[0] - (outY * 900), start[1] + (outX * 900), 24);
			trees(start[0] + (outY * 900), start[1] - (outX * 900), 24);

			final float[] second = around((2 * i) + 1, this.players * 2, secondMineAway(i));
			final CUnit other = this.game.createUnit(War3ID.fromString("xMin"), passive, snap(second[0]),
					snap(second[1]), 270);
			other.setGold(12500);
			trees(second[0] + 700, second[1], 12);
			if ((i % 2) == 0) {
				creeps(second[0] - 300, second[1] - 350, hostile);
			}
			final float[] camp = around(i, this.players, 1500 + this.layout.nextInt(500));
			creeps(camp[0], camp[1], hostile);
		}
		this.game.createUnit(War3ID.fromString("ngad"), passive, snap(CENTER), snap(CENTER), 270);
		if (this.peaceful) {
			for (int i = 0; i < this.players; i++) {
				for (int j = 0; j < this.players; j++) {
					if (i != j) {
						this.game.getPlayer(i).setAlliance(this.game.getPlayer(j), CAllianceType.PASSIVE, true);
					}
				}
			}
		}
	}

	private int secondMineAway(final int player) {
		if (this.ground == Ground.NEAR_MINES) {
			return 3500;
		}
		return this.ground == Ground.ISLANDS ? 1900 : player % 2 == 0 ? 2400 : 5400;
	}

	private static float snap(final float value) {
		return Math.round(value / 64) * 64;
	}

	private void creeps(final float x, final float y, final int player) {
		for (int i = 0; i < 4; i++) {
			this.game.createUnit(War3ID.fromString(i < 2 ? "xCre" : "xCrs"), player, x + ((i % 2) * 100),
					y + ((i / 2) * 100), 270);
		}
	}

	/** Eight trees around a free place of four cells each way. */
	void wall(final float x, final float y) {
		for (int i = 0; i < 9; i++) {
			if (i != 4) {
				tree(snap(x) + (((i % 3) - 1) * 128), snap(y) + (((i / 3) - 1) * 128));
			}
		}
	}

	/** Trees from one side of the map to the other that nobody on foot gets past. */
	void hedge(final float y) {
		for (int x = 64; x < (CELLS * 32); x += 128) {
			tree(x, y);
		}
	}

	private void tree(final float x, final float y) {
		final War3ID tree = War3ID.fromString("xTre");
		this.game.internalCreateDestructable(tree, x, y,
				this.game.getPathingGrid().blitRemovablePathingOverlayTexture(x, y, 0,
						this.game.getDestructableData().getUnitType(tree).getPathingPixelMap()),
				null);
	}

	private void trees(final float x, final float y, final int count) {
		final int columns = 4;
		for (int i = 0; i < count; i++) {
			final float treeX = snap(x + (((i % columns) - 1.5f) * 128));
			final float treeY = snap(y + (((i / columns) - 2) * 128));
			// No worker gets to a tree in the sea.
			if ((this.ground != Ground.ISLANDS)
					|| this.game.getPathingGrid().isPathable(treeX, treeY, PathingGrid.MovementType.FOOT, 0)) {
				tree(treeX, treeY);
			}
		}
	}

	/** Does nothing, whatever it is asked. */
	private static <T> T proxy(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(AIPlayersWorld.class.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> nothing(method, proxy, args)));
	}

	private static Object nothing(final Method method, final Object proxy, final Object[] args) {
		switch (method.getName()) {
		case "hashCode":
			return System.identityHashCode(proxy);
		case "equals":
			return proxy == args[0];
		case "toString":
			return "does nothing";
		default:
			break;
		}
		final Class<?> type = method.getReturnType();
		if (type == boolean.class) {
			return false;
		}
		if (type == float.class) {
			return 0f;
		}
		return type.isPrimitive() && (type != void.class) ? (Object) 0 : null;
	}
	/** Makes what the simulation asks for, and draws nothing. */
	private static SimulationRenderController renderer() {
		return (SimulationRenderController) Proxy.newProxyInstance(AIPlayersWorld.class.getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "createUnit": {
						final CSimulation game = (CSimulation) args[0];
						final War3ID id = (War3ID) args[1];
						final CUnit unit = game.internalCreateUnit(id, (Integer) args[2], (Float) args[3],
								(Float) args[4], (Float) args[5],
								game.getUnitData().getUnitType(id).getBuildingPathingPixelMap(), -1, -1);
						unit.setUnitAnimationListener(ANIMATIONS);
						return unit;
					}
					case "createItem":
						return ((CSimulation) args[0]).internalCreateItem((War3ID) args[1], (Float) args[2],
								(Float) args[3]);
					default:
						break;
					}
					final Class<?> type = method.getReturnType();
					if (type == SimulationRenderComponentModel.class) {
						return SimulationRenderComponentModel.DO_NOTHING;
					}
					if (type == SimulationRenderComponentLightning.class) {
						return SimulationRenderComponentLightning.DO_NOTHING;
					}
					if (type == SimulationRenderComponent.class) {
						return SimulationRenderComponent.DO_NOTHING;
					}
					return nothing(method, proxy, args);
				});
	}

	private void startComputerPlayer(final JassProgram mapProgram, final War3MapViewer viewer, final int player,
			final char race, final String ownScript) throws Exception {
		final JassProgram program = new JassProgram();
		program.inheritFrom(mapProgram);
		program.getGlobalScope().registerHandleType("unit");
		final HandleJassType playerType = program.getGlobalScope().registerHandleType("player");
		final PlayerEnvironment environment = new PlayerEnvironment(program, this.game, player);
		final Method shared = Class.forName("com.etheller.warsmash.parsers.jass.AINatives")
				.getDeclaredMethod("registerSharedCommonAIFunctions", JassProgram.class, War3MapViewer.class,
						WarsmashUI.class, CSimulation.class);
		shared.setAccessible(true);
		shared.invoke(null, program, viewer, null, this.game);
		program.getJassNativeManager().createNative("OwnGold",
				(arguments, scope, trigger) -> IntegerJassValue.of(this.game.getPlayer(player).getGold()));
		program.getJassNativeManager().createNative("OwnWood",
				(arguments, scope, trigger) -> IntegerJassValue.of(this.game.getPlayer(player).getLumber()));
		program.getJassNativeManager().createNative("OwnFood",
				(arguments, scope, trigger) -> IntegerJassValue.of(this.game.getPlayer(player).getFoodUsed()));
		program.getJassNativeManager().createNative("OwnFoodCap",
				(arguments, scope, trigger) -> IntegerJassValue.of(this.game.getPlayer(player).getFoodCap()));
		program.getJassNativeManager().createNative("IsPeaceful",
				(arguments, scope, trigger) -> com.etheller.interpreter.ast.value.BooleanJassValue.of(this.peaceful));
		program.getJassNativeManager().createNative("Player",
				(arguments, scope, trigger) -> new HandleJassValue(playerType,
						this.game.getPlayer(arguments.get(0).visit(IntegerJassValueVisitor.getInstance()))));
		program.getJassNativeManager().createNative("Say", (arguments, scope, trigger) -> {
			this.said.add(arguments.get(0).visit(IntegerJassValueVisitor.getInstance()));
			return null;
		});
		String script = (NATIVES + WANT + ownScript).replace("@exp", race == 'c' ? "'cMin'" : "'" + race + "Hal'")
				.replace("@start", race == 'c' ? "5" : "6 + 2 * grade")
				.replace("@crew", race == 'c' ? "5 * GetMinesOwned()" : "10 + 4 * grade")
				.replace("@minetown", race == 'c' ? "true" : "false")
				.replace("@extra", race == 'c' ? "call want(1, 'cMin', -1)" : "").replace("@upg", "'R" + race + "01'")
				.replace("@her", "'" + Character.toUpperCase(race) + "Her'").replace("@ha2", "'" + race + "Ha2'");
		for (final String name : new String[] { "Hal", "Far", "Bar", "Alt", "Mil", "Tow", "Wor", "Foo", "Sho", "Hea",
				"Fly" }) {
			script = script.replace("@" + name.toLowerCase(java.util.Locale.ROOT), "'" + race + name + "'");
		}
		new SmashJassParser(new StringReader(script)).scanAndParse("own.ai", program);
		program.initialize();
		final GlobalScope scope = program.getGlobalScope();
		scope.queueThread(scope.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
		this.game.getPlayer(player).setAiScript(environment);
		this.ai.add(environment);
	}
}
