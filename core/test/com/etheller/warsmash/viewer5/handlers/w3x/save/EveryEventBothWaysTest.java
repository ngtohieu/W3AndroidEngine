package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * Every event a script can listen to, made by the game itself: a unit that is ordered, attacked, killed, trained, sold and
 * so on. What each trigger is told, in which step, in which order and for whose events is written down here.
 */
class EveryEventBothWaysTest {
	private static final String[][] RESPONSES = { { "unit", "GetTriggerUnit", "GetEnteringUnit", "GetLeavingUnit",
			"GetAttacker", "GetRescuer", "GetDyingUnit", "GetKillingUnit", "GetDecayingUnit", "GetDetectedUnit",
			"GetEventTargetUnit", "GetConstructingStructure", "GetCancelledStructure", "GetConstructedStructure",
			"GetResearchingUnit", "GetTrainedUnit", "GetSellingUnit", "GetSoldUnit", "GetBuyingUnit", "GetChangingUnit",
			"GetManipulatingUnit", "GetOrderedUnit", "GetOrderTargetUnit", "GetSpellAbilityUnit", "GetSpellTargetUnit",
			"GetLevelingUnit", "GetLearningUnit", "GetRevivableUnit", "GetRevivingUnit", "GetSummoningUnit",
			"GetSummonedUnit", "GetTransportUnit", "GetLoadedUnit", "GetEventDamageSource", "BlzGetEventDamageTarget",
			"GetFilterUnit", "GetEnumUnit" },
			{ "widget", "GetTriggerWidget", "GetOrderTarget" },
			{ "item", "GetSoldItem", "GetManipulatedItem", "GetOrderTargetItem", "GetSpellTargetItem",
					"BlzGetStackingItemSource", "BlzGetStackingItemTarget", "BlzGetAbsorbingItem" },
			{ "destructable", "GetTriggerDestructable", "GetOrderTargetDestructable", "GetSpellTargetDestructable" },
			{ "player", "GetTriggerPlayer", "GetChangingUnitPrevOwner", "GetWinningPlayer", "GetEventDetectingPlayer" },
			{ "integer", "GetResearched", "GetTrainedUnitType", "GetIssuedOrderId", "GetSpellAbilityId", "GetLearnedSkill",
					"GetLearnedSkillLevel", "BlzGetStackingItemTargetPreviousCharges", "BlzGetTriggerPlayerMetaKey" },
			{ "real", "GetOrderPointX", "GetOrderPointY", "GetSpellTargetX", "GetSpellTargetY", "GetEventDamage",
					"BlzGetTriggerPlayerMouseX", "BlzGetTriggerPlayerMouseY" },
			{ "string", "GetEventPlayerChatString", "GetEventPlayerChatStringMatched", "BlzGetTriggerSyncPrefix",
					"BlzGetTriggerSyncData" },
			{ "boolean", "BlzGetEventIsAttack", "BlzGetManipulatedItemWasAbsorbed", "BlzGetTriggerPlayerIsKeyDown" },
			{ "gamestate", "GetEventGameState" }, { "playerstate", "GetEventPlayerState" },
			{ "unitstate", "GetEventUnitState" }, { "region", "GetTriggeringRegion" },
			{ "trackable", "GetTriggeringTrackable" }, { "timer", "GetExpiredTimer" }, { "dialog", "GetClickedDialog" },
			{ "button", "GetClickedButton" }, { "oskeytype", "BlzGetTriggerPlayerKey" },
			{ "mousebuttontype", "BlzGetTriggerPlayerMouseButton" } };

	static final String TYPES = String.join("\n", "type event extends agent", "type triggercondition extends agent",
			"type triggeraction extends handle", "type conditionfunc extends boolexpr", "type destructable extends widget",
			"type limitop extends eventid", "type region extends agent", "type rect extends agent",
			"type trackable extends agent", "type dialog extends agent", "type button extends agent",
			"type gamestate extends handle", "type igamestate extends gamestate", "type fgamestate extends gamestate",
			"type playerstate extends handle", "type unitstate extends handle", "type oskeytype extends handle",
			"type mousebuttontype extends handle", "type gameevent extends eventid", "type playerevent extends eventid",
			"type unitevent extends eventid", "type alliancetype extends handle", "type playergameresult extends handle",
			"type attacktype extends handle", "type damagetype extends handle", "type weapontype extends handle", "");

	static final String NATIVES = String.join("\n", "native Condition takes code c returns conditionfunc",
			"native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition",
			"native TriggerExecute takes trigger t returns nothing", "native TriggerEvaluate takes trigger t returns boolean",
			"native TriggerSleepAction takes real r returns nothing", "native ExecuteFunc takes string f returns nothing",
			"native GetTriggeringTrigger takes nothing returns trigger",
			"native GetUnitTypeId takes unit u returns integer", "native GetUnitUserData takes unit u returns integer",
			"native SetUnitUserData takes unit u, integer i returns nothing", "native GetItemTypeId takes item i returns integer",
			"native GetItemUserData takes item i returns integer", "native SetItemUserData takes item i, integer v returns nothing",
			"native GetPlayerId takes player p returns integer", "native GetWidgetLife takes widget w returns real",
			"native ConvertUnitEvent takes integer i returns unitevent", "native ConvertPlayerEvent takes integer i returns playerevent",
			"native ConvertGameEvent takes integer i returns gameevent", "native ConvertLimitOp takes integer i returns limitop",
			"native ConvertUnitState takes integer i returns unitstate", "native ConvertPlayerState takes integer i returns playerstate",
			"native ConvertFGameState takes integer i returns fgamestate", "native ConvertAllianceType takes integer i returns alliancetype",
			"native ConvertPlayerGameResult takes integer i returns playergameresult",
			"native ConvertOsKeyType takes integer i returns oskeytype",
			"native ConvertAttackType takes integer i returns attacktype", "native ConvertDamageType takes integer i returns damagetype",
			"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
			"native TriggerRegisterPlayerEvent takes trigger t, player p, playerevent e returns event",
			"native TriggerRegisterGameEvent takes trigger t, gameevent e returns event",
			"native TriggerRegisterDeathEvent takes trigger t, widget w returns event",
			"native TriggerRegisterUnitStateEvent takes trigger t, unit u, unitstate s, limitop o, real r returns event",
			"native TriggerRegisterUnitInRange takes trigger t, unit u, real r, boolexpr f returns event",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterTimerEvent takes trigger t, real r, boolean p returns event",
			"native TriggerRegisterTimerExpireEvent takes trigger t, timer x returns event",
			"native TriggerRegisterVariableEvent takes trigger t, string v, limitop o, real r returns event",
			"native TriggerRegisterGameStateEvent takes trigger t, gamestate s, limitop o, real r returns event",
			"native TriggerRegisterPlayerStateEvent takes trigger t, player p, playerstate s, limitop o, real r returns event",
			"native TriggerRegisterPlayerAllianceChange takes trigger t, player p, alliancetype a returns event",
			"native TriggerRegisterPlayerChatEvent takes trigger t, player p, string s, boolean exact returns event",
			"native BlzTriggerRegisterPlayerKeyEvent takes trigger t, player p, oskeytype k, integer m, boolean down returns event",
			"native TriggerRegisterTrackableHitEvent takes trigger t, trackable x returns event",
			"native TriggerRegisterTrackableTrackEvent takes trigger t, trackable x returns event",
			"native TriggerRegisterCommandEvent takes trigger t, integer a, string o returns event",
			"native TriggerRegisterUpgradeCommandEvent takes trigger t, integer a returns event",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native CreateItem takes integer id, real x, real y returns item",
			"native CreateDestructable takes integer id, real x, real y, real f, real s, integer v returns destructable",
			"native KillDestructable takes destructable d returns nothing", "native KillUnit takes unit u returns nothing",
			"native RemoveUnit takes unit u returns nothing", "native RemoveItem takes item i returns nothing",
			"native SetUnitPosition takes unit u, real x, real y returns nothing",
			"native UnitAddItem takes unit u, item i returns boolean", "native UnitRemoveItem takes unit u, item i returns nothing",
			"native UnitUseItem takes unit u, item i returns boolean",
			"native BlzUnitEquipItem takes unit u, item i returns boolean", "native BlzUnitUnequipItem takes unit u, item i returns nothing",
			"native IssueNeutralImmediateOrderById takes player p, unit u, integer i returns boolean",
			"native UnitDropItemTarget takes unit u, item i, widget w returns boolean",
			"native NewDialog takes nothing returns dialog", "native NewButton takes nothing returns button",
			"native ClickButton takes dialog d, button b, player p returns nothing",
			"native TriggerRegisterDialogEvent takes trigger t, dialog d returns event",
			"native TriggerRegisterDialogButtonEvent takes trigger t, button b returns event", "native SetItemCharges takes item i, integer n returns nothing",
			"native AddHeroXP takes unit u, integer x, boolean show returns nothing",
			"native SelectHeroSkill takes unit u, integer a returns nothing",
			"native SetUnitOwner takes unit u, player p, boolean c returns nothing",
			"native SetUnitRescuable takes unit u, player p, boolean f returns nothing",
			"native SetUnitState takes unit u, unitstate s, real r returns nothing",
			"native IssueImmediateOrder takes unit u, string o returns boolean",
			"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
			"native IssueTargetOrder takes unit u, string o, widget w returns boolean",
			"native UnitDamageTarget takes unit u, widget w, real r, boolean a, boolean x, attacktype t, damagetype d, weapontype k returns boolean",
			"native SetPlayerState takes player p, playerstate s, integer i returns nothing",
			"native SetPlayerAlliance takes player p, player q, alliancetype a, boolean v returns nothing",
			"native RemovePlayer takes player p, playergameresult r returns nothing",
			"native SetFloatGameState takes fgamestate s, real r returns nothing",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
			"native CreateRegion takes nothing returns region", "native Rect takes real a, real b, real c, real d returns rect",
			"native RegionAddRect takes region r, rect x returns nothing",
			"native CreateTrackable takes string m, real x, real y, real f returns trackable", "");

	private static final String BUILDING = String.join("\n", "", "isbldg=1", "defType=fort", "collision=72", "sight=900",
			"nsight=600", "targType=structure", "type=mechanical", "pathTex=own4", "race=human", "death=2",
			"preventPlace=unbuildable", "");

	private static final String TARGETS = "targs1=ground,air,structure,friend,enemy,player,neutral,organic,mechanical,vuln,invu\n";

	/** What happens and when: a line of the script, before the step given. */
	private static final String[][] HAPPENS = {
			{ "10", "call IssueImmediateOrder(who[1], \"holdposition\")" },
			{ "12", "call IssuePointOrder(who[1], \"move\", 1010, 1010)" },
			{ "14", "call IssueTargetOrder(who[1], \"smart\", who[2])" }, { "16", "call IssueTargetOrder(who[1], \"smart\", thing[1])" },
			{ "18", "call IssueTargetOrder(who[3], \"attack\", who[1])" },
			{ "70", "call KillUnit(who[3])" },
			{ "72", "call UnitDamageTarget(who[4], who[5], 1000, false, false, ConvertAttackType(0), ConvertDamageType(0), null)" },
			{ "74", "call SetUnitState(who[1], ConvertUnitState(0), 90)" }, { "76", "call KillDestructable(tree)" },
			{ "78", "call AddHeroXP(who[2], 300, false)" }, { "80", "call SelectHeroSkill(who[2], 'AHwe')" },
			{ "82", "call IssueImmediateOrder(who[2], \"waterelemental\")" },
			{ "90", "call UnitAddItem(who[2], thing[2])" }, { "92", "call UnitUseItem(who[2], thing[2])" },
			{ "94", "call UnitRemoveItem(who[2], thing[2])" }, { "96", "call UnitAddItem(who[2], thing[1])" },
			{ "100", "call IssueTargetOrder(who[6], \"thunderbolt\", who[7])" },
			{ "150", "call IssueImmediateOrder(who[6], \"stop\")" },
			{ "152", "call SetUnitOwner(who[7], Player(0), true)" }, { "154", "call SetUnitOwner(who[7], Player(1), true)" },
			{ "156", "call SetUnitPosition(who[2], 2700, 2700)" }, { "160", "call SetUnitPosition(who[2], 2700, 1000)" },
			{ "162", "call SetPlayerState(Player(0), ConvertPlayerState(1), 5000)" },
			{ "164", "call SetPlayerAlliance(Player(0), Player(1), ConvertAllianceType(1), true)" },
			{ "166", "set watched = 5" }, { "168", "call SetFloatGameState(ConvertFGameState(2), 20)" },
			{ "170", "call RemovePlayer(Player(2), ConvertPlayerGameResult(1))" },
			{ "172", "call RemovePlayer(Player(3), ConvertPlayerGameResult(0))" },
			{ "174", "call RemovePlayer(Player(4), ConvertPlayerGameResult(3))" },
			{ "176", "call SetUnitRescuable(who[2], Player(1), true)\ncall SetUnitPosition(who[2], 3500, 3400)" },
			{ "186", "call SetUnitRescuable(who[2], Player(1), false)\ncall SetUnitPosition(who[2], 2700, 1000)" },
			{ "190", "call UnitAddItem(who[2], CreateItem('xi02', 0, 0))\ncall UnitAddItem(who[2], CreateItem('xi02', 0, 0))" },
			{ "192", "call BlzUnitEquipItem(who[2], thing[3])" }, { "194", "call BlzUnitUnequipItem(who[2], thing[3])" },
			{ "391", "call ClickButton(asked, yes, Player(0))" },
			{ "394", "call SetPlayerState(Player(0), ConvertPlayerState(1), 5000)\ncall UnitAddItem(who[2], thing[2])" },
			{ "396", "call SetUnitPosition(who[2], 2560, 2800)" },
			{ "403", "call IssueNeutralImmediateOrderById(Player(0), who[12], 'x007')" },
			{ "402", "call IssueNeutralImmediateOrderById(Player(0), who[12], 'xi01')" },
			{ "404", "call UnitDropItemTarget(who[2], thing[1], who[12])" }, };

	private static final int END = 700;

	static class Happening extends SameScriptBothWays.Told {
		Happening(final String script) {
			super(script);
		}

		@Override
		String units() {
			return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "acquire=0", "cargoSize=1", "bldtm=1", "[x005]", OldSaveWorld.FIGHTER,
					"HP=30", "weapsOn=0", "[x006]", OldSaveWorld.FIGHTER, "weapsOn=0", "acquire=0", "manaN=400", "mana0=400",
					"abilList=AHtb", "[Xh01]", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17", "Primary=STR",
					"manaN=100", "Propernames=First", "nameCount=1", "abilList=AInv", "heroAbilList=AHds,AHwe,AHad", "bldtm=2",
					"goldcost=100", "[x007]", OldSaveWorld.FIGHTER, "weapsOn=0", "stockMax=3", "stockStart=0", "goldcost=100", "[x002]", OldSaveWorld.FIGHTER, "acquire=0", "Builds=x0b2", "abilList=Arep", "[x0b1]", BUILDING,
					"HP=1500", "Trains=x001", "Researches=Rx01", "fmade=50", "goldcost=100", "bldtm=10", "Upgrade=x0b3", "[x0b3]",
					BUILDING, "HP=2000", "fmade=50", "goldcost=200", "bldtm=1", "[x0b2]", BUILDING, "HP=500", "goldcost=100",
					"bldtm=2", "reptm=2", "[x0b4]", BUILDING, "HP=800", "Revive=1", "[x0z1]", OldSaveWorld.FIGHTER, "acquire=0", "weapsOn=0",
					"abilList=Acar,Aloa,Adro", "[x0s1]", BUILDING, "HP=1500", "abilList=Aneu,Apit", "Sellunits=x007", "Sellitems=xi01", "");
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\nclass=Permanent\npawnable=1\nsellable=1\ngoldcost=100\nstockMax=3\nstockStart=0\n[xi02]\nHP=75\nclass=Permanent\nabilList=AIha\nuses=3\nstackMax=5\n"
					+ "usable=1\n[xi03]\nHP=75\nequipment=Primary\n";
		}

		@Override
		String upgrades() {
			return String.join("\n", "[Rx01]", "class=melee", "maxlevel=3", "goldbase=10", "timebase=1", "race=human",
					"effect1=ratx", "base1=2", "mod1=2");
		}

		@Override
		String abilities() {
			return String.join("\n", "[AHwe]", "code=AHwe", "levels=3", "Dur1=60", "HeroDur1=60", "Cost1=20", "Cool1=20",
					"DataA1=1", "UnitID1=x001", "BuffID1=BHwe", "reqLevel=1", "[AHtb]", "code=AHtb", "levels=1", "Rng1=1000", "Dur1=5",
					"HeroDur1=3", "Cost1=75", "Cool1=9", "DataA1=10", "Missilespeed=900", "MissileHoming=1", "targs1=ground,enemy",
					"BuffID1=BPSE", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1",
					"[AIha]", "code=AIha", "levels=1", "DataA1=10", "Area1=300", "Cool1=1", TARGETS, "[Aneu]", "code=Aneu", "levels=1",
					"DataA1=600", "DataB1=4", "DataC1=1", "DataD1=1", "[Apit]", "code=Apit", "levels=1", "Rng1=600", "[Arep]", "code=Arep", "levels=1", "Rng1=100", "DataA1=0.35",
					"DataB1=1.5", "DataC1=0.15", "DataD1=0.6", TARGETS, "[Acar]", "code=Acar", "levels=1", "DataA1=8", "Dur1=0.4", "Rng1=150", TARGETS, "[Aloa]",
					"code=Aloa", "levels=1", "Rng1=250", TARGETS, "[Adro]", "code=Adro", "levels=1", "Rng1=250", TARGETS);
		}

		@Override
		String misc() {
			return String.join("\n", "ReviveBaseFactor=1", "ReviveTimeFactor=1", "ReviveMaxTimeFactor=2", "HeroMaxReviveTime=120",
					"ReviveMaxFactor=4", "FoodCeiling=100");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			switch (step) {
			case 1:
				for (int i = 2; i < 5; i++) {
					game.game.getPlayer(i).setSlotState(CPlayerSlotState.PLAYING);
				}
				break;
			case 200:
				game.game.getPlayer(0).setLumber(1000);
				game.order(game.unit("x002", 0, 0), "CAbilityHumanBuild", War3ID.fromString("x0b2").getValue(), 1408, 2560, false);
				break;
			case 300:
				game.order(game.unit("x002", 0, 0), "CAbilityHumanBuild", War3ID.fromString("x0b2").getValue(), 1808, 2560, false);
				break;
			case 210:
				game.unit("x0b1", 0, 0).queueTrainingUnit(game.game, War3ID.fromString("x001"));
				break;
			case 215:
				game.command(0, player -> player.unitCancelTrainingItem(game.unit("x0b1", 0, 0).getHandleId(), 0));
				break;
			case 220:
				game.unit("x0b1", 0, 0).queueTrainingUnit(game.game, War3ID.fromString("x001"));
				break;
			case 250:
				game.order(game.unit("x0b1", 0, 0), "CAbilityQueue", War3ID.fromString("Rx01").getValue(), false);
				break;
			case 255:
				game.command(0, player -> player.unitCancelTrainingItem(game.unit("x0b1", 0, 0).getHandleId(), 0));
				break;
			case 260:
				game.unit("x0b1", 0, 0).queueResearch(game.game, War3ID.fromString("Rx01"));
				break;
			case 290:
				game.unit("x0b1", 0, 0).beginUpgrade(game.game, War3ID.fromString("x0b3"));
				break;
			case 295:
				game.unit("x0b1", 0, 0).cancelUpgrade(game.game);
				break;
			case 326:
				game.unit("x0b2", 0, 1).cancelConstruction(game.game);
				break;
			case 330:
				game.unit("x0b1", 0, 0).beginUpgrade(game.game, War3ID.fromString("x0b3"));
				break;
			case 360:
				final CUnit transport = game.unit("x0z1", 0, 0);
				game.order(transport, "Aloa", OrderIds.load, game.unit("x001", 0, 0).getHandleId(), false);
				break;
			case 370:
				final int enemy = living(game, "x001", 1).getHandleId();
				game.command(0, player -> player.selectUnits(new int[0], new int[] { enemy }));
				break;
			case 372:
				final int selected = living(game, "x001", 1).getHandleId();
				game.command(0, player -> player.selectUnits(new int[] { selected }, new int[0]));
				break;
			case 374:
				game.command(0, player -> player.chatMessage(0, 0, "-go home"));
				break;
			case 376:
				game.command(0, player -> player.keyEvent(65, 0, true));
				break;
			case 378:
				game.command(0, player -> player.keyEvent(65, 0, false));
				break;
			case 380:
				for (final int id : ids("EVENT_PLAYER_MOUSE_")) {
					game.command(0, player -> player.mouseEvent(id, 640, 768, 1));
				}
				break;
			case 382:
				game.command(0, player -> player.issueGuiPlayerEvent(JassGameEventsWar3.EVENT_PLAYER_END_CINEMATIC.getEventId()));
				break;
			case 384:
				for (final int id : ids("EVENT_PLAYER_ARROW_")) {
					game.command(0, player -> player.issueGuiPlayerEvent(id));
				}
				break;
			case 386:
				game.command(0, player -> player.fireGameEvent(JassGameEventsWar3.EVENT_GAME_SHOW_SKILL.getEventId()));
				game.command(0, player -> player.fireGameEvent(JassGameEventsWar3.EVENT_GAME_BUILD_SUBMENU.getEventId()));
				break;
			case 388:
				game.command(0, player -> player.saveGame("own"));
				break;
			case 390:
				game.command(0, player -> player.trackableEvent(game.game.getTrackables().get(0).getHandleId(), true));
				break;
			case 392:
				game.command(0, player -> player.trackableEvent(game.game.getTrackables().get(0).getHandleId(), false));
				break;
			case 440:
				game.unit("Xh01", 0, 0).kill(game.game);
				break;
			case 470:
				game.unit("x0b4", 0, 0).queueRevivingHero(game.game, game.unit("Xh01", 0, 0));
				break;
			case 480:
				game.command(0, player -> player.unitCancelTrainingItem(game.unit("x0b4", 0, 0).getHandleId(), 0));
				break;
			case 490:
				game.unit("x0b4", 0, 0).queueRevivingHero(game.game, game.unit("Xh01", 0, 0));
				break;
			default:
				break;
			}
		}

	}

	private static CUnit living(final ContinuedGame game, final String type, final int player) {
		int index = 0;
		while (game.unit(type, player, index).isDead()) {
			index++;
		}
		return game.unit(type, player, index);
	}

	private static List<Integer> ids(final String prefix) {
		final List<Integer> ids = new ArrayList<>();
		for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
			if (event.name().startsWith(prefix)) {
				ids.add(event.getEventId());
			}
		}
		return ids;
	}

	static String script() {
		final List<String> code = new ArrayList<>();
		code.add("globals");
		for (final String line : new String[] { "unit array who", "item array thing", "destructable tree = null", "trigger array trg",
				"string expected = \"\"", "string where = \"\"", "trigger nested = null", "real watched = 0", "region area = null",
				"trackable mark = null", "timer clock = null", "dialog asked = null", "button yes = null", "integer built = 0", "integer step = 0", "integer inner = 0" }) {
			code.add(line);
		}
		code.add("endglobals");
		code.add("function U takes unit u returns string\nif GetUnitTypeId(u) == 0 then\nreturn \"gone\"\nendif\nreturn \"u\" + I2S(GetUnitUserData(u))\nendfunction");
		code.add("function Thing takes item i returns string\nif GetItemTypeId(i) == 0 then\nreturn \"gone\"\nendif\n"
				+ "return \"i\" + I2S(GetItemUserData(i))\nendfunction");
		final StringBuilder natives = new StringBuilder();
		int part = 0;
		for (final String[] kind : RESPONSES) {
			code.add("function Row" + part++ + " takes nothing returns string\nlocal string s = \"\"\nlocal " + kind[0] + " v");
			for (int i = 1; i < kind.length; i++) {
				if (!ContinuedGame.SCRIPT.contains("native " + kind[i] + " ")) {
					natives.append("native ").append(kind[i]).append(" takes nothing returns ").append(kind[0]).append('\n');
				}
				code.add("set v = " + kind[i] + "()");
				final String say = "set s = s + \" " + kind[i] + "=\" + ";
				switch (kind[0]) {
				case "unit":
					code.add("if v != null then\n" + say + "U(v)\nendif");
					break;
				case "item":
					code.add("if v != null then\n" + say + "Thing(v)\nendif");
					break;
				case "player":
					code.add("if v != null then\n" + say + "\"p\" + I2S(GetPlayerId(v))\nendif");
					break;
				case "integer":
					code.add("if v != 0 then\n" + say + "I2S(v)\nendif");
					break;
				case "real":
					code.add("if v != 0 then\n" + say + "R2S(v)\nendif");
					break;
				case "string":
					code.add("if v != null and v != \"\" then\n" + say + "v\nendif");
					break;
				case "boolean":
					code.add("if v then\n" + say + "\"true\"\nendif");
					break;
				default:
					code.add("if v != null and GetHandleId(v) != 0 then\n" + say + "\"yes\"\nendif");
					break;
				}
			}
			code.add("return s\nendfunction");
		}
		code.add("function Row takes nothing returns string\nlocal string s = I2S(GetHandleId(GetTriggerEventId()))");
		for (int i = 0; i < part; i++) {
			code.add("set s = s + Row" + i + "()");
		}
		code.add("return s\nendfunction");
		code.add("function Check takes string mine, string at returns nothing\nlocal string now = Row()\nif now != mine then\n"
				+ "call Say(\"  \" + at + \" \" + mine + \" -> \" + now)\nendif\nendfunction");
		code.add("function CheckNamed takes nothing returns nothing\ncall Check(expected, \"in ExecuteFunc\")\nendfunction");
		code.add("function CheckNested takes nothing returns nothing\ncall Check(expected, \"in TriggerExecute\")\nendfunction");
		code.add("function CheckNestedCondition takes nothing returns boolean\ncall Check(expected, \"in TriggerEvaluate\")\nreturn true\nendfunction");
		code.add("function Asked takes nothing returns boolean\nset expected = Row()\nreturn true\nendfunction");
		code.add("function UnitEvents takes unit u, integer i returns nothing\nset who[i] = u\ncall SetUnitUserData(u, i)");
		for (final int id : ids("EVENT_UNIT_")) {
			if (id != JassGameEventsWar3.EVENT_UNIT_STATE_LIMIT.getEventId()) {
				code.add("call TriggerRegisterUnitEvent(trg[9], u, ConvertUnitEvent(" + id + "))");
			}
		}
		code.add("endfunction");
		code.add("function Label takes nothing returns string\nlocal integer i = 0\nloop\nexitwhen i > 9\nif trg[i] == GetTriggeringTrigger() then\n"
				+ "return \"T\" + I2S(i)\nendif\nset i = i + 1\nendloop\nreturn \"?\"\nendfunction");
		code.add("function Ran takes nothing returns nothing\nlocal string mine = expected\ncall Say(Label() + \" \" + mine)\n"
				+ "if GetConstructingStructure() != null and GetUnitUserData(GetConstructingStructure()) == 0 and Label() == \"T0\" then\n"
				+ "set built = built + 1\ncall UnitEvents(GetConstructingStructure(), 12 + built)\nset mine = Row()\nset expected = mine\nendif\n"
				+ "call Check(mine, \"in the action\")\ncall ExecuteFunc(\"CheckNamed\")\ncall TriggerExecute(nested)\n"
				+ "call TriggerEvaluate(nested)\nif GetHandleId(GetTriggerEventId()) != 2 then\nset watched = 7\nset watched = 0\n"
				+ "call Check(mine, \"after a nested event\")\nendif\ncall TriggerSleepAction(0.1)\ncall Check(mine, \"after a wait\")\n"
				+ "call TriggerSleepAction(20)\ncall Check(mine, \"long after\")\nendfunction");
		code.add("function Tell takes nothing returns nothing\nset step = step + 1");
		for (final String[] happens : HAPPENS) {
			code.add("if step == " + happens[0] + " then\n" + happens[1] + "\nendif");
		}
		code.add("endfunction");
		code.add("function None takes nothing returns nothing\nendfunction");
		code.add("function PlayerEvents takes integer i, player p returns nothing");
		for (final int id : ids("EVENT_PLAYER_UNIT_")) {
			code.add("call TriggerRegisterPlayerUnitEvent(trg[i], p, ConvertPlayerUnitEvent(" + id + "), null)");
		}
		for (final int id : ids("EVENT_PLAYER_HERO_")) {
			code.add("call TriggerRegisterPlayerUnitEvent(trg[i], p, ConvertPlayerUnitEvent(" + id + "), null)");
		}
		for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
			if (event.name().startsWith("EVENT_PLAYER_") && !event.name().startsWith("EVENT_PLAYER_UNIT_")
					&& !event.name().startsWith("EVENT_PLAYER_HERO_") && (event != JassGameEventsWar3.EVENT_PLAYER_STATE_LIMIT)
					&& (event != JassGameEventsWar3.EVENT_PLAYER_ALLIANCE_CHANGED)) {
				code.add("call TriggerRegisterPlayerEvent(trg[i], p, ConvertPlayerEvent(" + event.getEventId() + "))");
			}
		}
		code.add("call TriggerRegisterPlayerStateEvent(trg[i], p, ConvertPlayerState(1), ConvertLimitOp(4), 4000)");
		code.add("call TriggerRegisterPlayerAllianceChange(trg[i], p, ConvertAllianceType(1))");
		code.add("call TriggerRegisterPlayerChatEvent(trg[i], p, \"-go\", false)");
		code.add("call BlzTriggerRegisterPlayerKeyEvent(trg[i], p, ConvertOsKeyType(65), 0, true)");
		code.add("call BlzTriggerRegisterPlayerKeyEvent(trg[i], p, ConvertOsKeyType(65), 0, false)");
		code.add("endfunction");
		code.add("function main takes nothing returns nothing\nlocal integer i = 0\nset nested = CreateTrigger()\n"
				+ "call TriggerAddAction(nested, function CheckNested)\ncall TriggerAddCondition(nested, Condition(function CheckNestedCondition))\n"
				+ "loop\nexitwhen i > 9\nset trg[i] = CreateTrigger()\ncall TriggerAddCondition(trg[i], Condition(function Asked))\n"
				+ "call TriggerAddAction(trg[i], function Ran)\nset i = i + 1\nendloop");
		code.add("call PlayerEvents(0, Player(0))\ncall PlayerEvents(1, Player(1))\ncall PlayerEvents(2, Player(2))\n"
				+ "call PlayerEvents(3, Player(3))\ncall PlayerEvents(4, Player(4))\ncall PlayerEvents(5, Player(15))");
		int number = 1;
		for (final String unit : new String[] { "0), 'x001', 1000, 1000", "0), 'Xh01', 1000, 1400", "1), 'x001', 1100, 1000",
				"1), 'x001', 3500, 3500", "0), 'x005', 3400, 3300", "0), 'x006', 600, 600", "1), 'x007', 900, 400",
				"0), 'x002', 1400, 2300", "0), 'x0b1', 512, 2560", "0), 'x0b4', 512, 3072", "0), 'x0z1', 1000, 800", "15), 'x0s1', 2560, 3072" }) {
			code.add("call UnitEvents(CreateUnit(Player(" + unit + ", 270), " + number++ + ")");
		}
		code.add("set thing[1] = CreateItem('xi01', 1050, 1500)\ncall SetItemUserData(thing[1], 1)\nset thing[2] = CreateItem('xi02', 1050, 1550)\n"
				+ "call SetItemUserData(thing[2], 2)\ncall SetItemCharges(thing[2], 3)\nset tree = CreateDestructable('xt01', 3000, 3000, 0, 1, 0)");
		code.add("call TriggerRegisterDeathEvent(trg[8], who[5])\ncall TriggerRegisterDeathEvent(trg[8], tree)\n"
				+ "call TriggerRegisterUnitStateEvent(trg[8], who[1], ConvertUnitState(0), ConvertLimitOp(0), 100)\n"
				+ "call TriggerRegisterUnitInRange(trg[8], who[2], 200, null)");
		for (final String name : new String[] { "EVENT_GAME_" }) {
			for (final int id : ids(name)) {
				if (id > 8) {
					code.add("call TriggerRegisterGameEvent(trg[7], ConvertGameEvent(" + id + "))");
				}
			}
		}
		code.add("call TriggerRegisterGameEvent(trg[7], ConvertGameEvent(0))\ncall TriggerRegisterGameEvent(trg[7], ConvertGameEvent(1))");
		code.add("set asked = NewDialog()\nset yes = NewButton()\ncall TriggerRegisterDialogEvent(trg[8], asked)\n"
				+ "call TriggerRegisterDialogButtonEvent(trg[8], yes)\nset thing[3] = CreateItem('xi03', 1050, 1600)\ncall SetItemUserData(thing[3], 3)\nset area = CreateRegion()\ncall RegionAddRect(area, Rect(2600, 2600, 2800, 2800))\ncall TriggerRegisterEnterRegion(trg[8], area, null)\n"
				+ "call TriggerRegisterLeaveRegion(trg[8], area, null)\nset mark = CreateTrackable(\"\", 100, 100, 0)\n"
				+ "call TriggerRegisterTrackableHitEvent(trg[8], mark)\ncall TriggerRegisterTrackableTrackEvent(trg[8], mark)\n"
				+ "call TriggerRegisterTimerEvent(trg[8], 2, false)\nset clock = CreateTimer()\ncall TriggerRegisterTimerExpireEvent(trg[8], clock)\n"
				+ "call TimerStart(clock, 3, false, function None)\ncall TriggerRegisterVariableEvent(trg[8], \"watched\", ConvertLimitOp(2), 5)\n"
				+ "call TriggerRegisterGameStateEvent(trg[8], ConvertFGameState(2), ConvertLimitOp(2), 20)\n"
				+ "call TriggerRegisterCommandEvent(trg[8], 'AHwe', \"\")\ncall TriggerRegisterUpgradeCommandEvent(trg[8], 'Rx01')\n"
				+ "call TimerStart(CreateTimer(), 0.05, true, function Tell)\nendfunction");
		return TYPES + NATIVES + natives + String.join("\n", code) + "\n";
	}

	/** The lines the script said, with the names of the events and codes in place of their numbers. */
	private static String told(final ContinuedGame game) {
		final Map<String, String> names = new HashMap<>();
		for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
			names.putIfAbsent(Integer.toString(event.getHandleId()), event.name().substring("EVENT_".length()));
		}
		final StringBuilder text = new StringBuilder();
		for (final String line : game.said) {
			final StringBuilder told = new StringBuilder();
			for (final String word : line.split(" ")) {
				final int value = word.indexOf('=') + 1;
				final String shown = (value > 0) ? word.substring(0, value) + code(word.substring(value))
						: names.getOrDefault(word, word);
				told.append(told.length() == 0 ? "" : " ").append(shown);
			}
			text.append(told).append('\n');
		}
		return text.toString();
	}

	/** A four letter code as its letters. */
	private static String code(final String value) {
		return value.matches("[0-9]{10}") ? new War3ID(Integer.parseInt(value)).toString() : value;
	}

	@Test
	void eachTellsWhatIsWrittenDownHere() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Happening(script()));
		game.playTo(END);
		final String told = told(game);
		game.close();
		Path expected = Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/save/every-event.txt");
		if (!Files.exists(expected)) {
			expected = Paths.get("core").resolve(expected);
		}
		assertEquals(new String(Files.readAllBytes(expected), StandardCharsets.UTF_8).replace("\r", ""), told);
	}

	@Test
	void theSameIsToldInLuaAndAfterASave() throws IOException {
		final String script = script();
		SameScriptBothWays.assertAlike(() -> new Happening(script), END, 11, 87, 163, 214, 325, 415, 478);
	}
}
