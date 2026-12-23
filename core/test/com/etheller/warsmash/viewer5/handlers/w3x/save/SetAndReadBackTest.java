package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;

/**
 * What a script set is what it reads back, in the same step and after the game was saved and loaded, whatever state
 * the object is in.
 */
class SetAndReadBackTest {
	/** Kind of the object, setter, type and text of the parameters between, type of the value, getter, its type. */
	static final String[][] PAIRS = {
			{ "unit", "SetUnitUserData", "", "integer", "GetUnitUserData" },
			{ "unit", "SetUnitState", "unitstate ConvertUnitState(0)", "real", "GetUnitState" },
			{ "unit", "SetUnitState", "unitstate ConvertUnitState(1)", "real", "GetUnitState" },
			{ "unit", "SetUnitState", "unitstate ConvertUnitState(2)", "real", "GetUnitState" },
			{ "unit", "SetUnitState", "unitstate ConvertUnitState(3)", "real", "GetUnitState" },
			{ "widget", "SetWidgetLife", "", "real", "GetWidgetLife" },
			{ "unit", "SetUnitX", "", "real", "GetUnitX" }, { "unit", "SetUnitY", "", "real", "GetUnitY" },
			{ "unit", "SetUnitFacing", "", "real", "GetUnitFacing" },
			{ "unit", "SetUnitMoveSpeed", "", "real", "GetUnitMoveSpeed" },
			{ "unit", "SetUnitTurnSpeed", "", "real", "GetUnitTurnSpeed" },
			{ "unit", "SetUnitPropWindow", "", "real", "GetUnitPropWindow" },
			{ "unit", "SetUnitAcquireRange", "", "real", "GetUnitAcquireRange" },
			{ "unit", "BlzSetUnitMaxHP", "", "integer", "BlzGetUnitMaxHP" },
			{ "unit", "BlzSetUnitMaxMana", "", "integer", "BlzGetUnitMaxMana" },
			{ "unit", "BlzSetUnitArmor", "", "real", "BlzGetUnitArmor" },
			{ "unit", "BlzSetUnitName", "", "string", "GetUnitName" },
			{ "unit", "BlzSetUnitMovementType", "", "integer", "BlzGetUnitMovementType" },
			{ "unit", "PauseUnit", "", "boolean", "IsUnitPaused" },
			{ "unit", "UnitSetTemporaryDefenseBonus", "", "real", "UnitGetTemporaryDefenseBonus" },
			{ "unit", "BlzSetUnitBaseDamage", "", "integer integer 1", "BlzGetUnitBaseDamage" },
			{ "unit", "BlzSetUnitDiceNumber", "", "integer integer 1", "BlzGetUnitDiceNumber" },
			{ "unit", "BlzSetUnitDiceSides", "", "integer integer 1", "BlzGetUnitDiceSides" },
			{ "unit", "BlzSetUnitAttackCooldown", "", "real integer 1", "BlzGetUnitAttackCooldown" },
			{ "hero", "SetHeroStr", "", "integer boolean true", "GetHeroStr boolean false" },
			{ "hero", "SetHeroAgi", "", "integer boolean true", "GetHeroAgi boolean false" },
			{ "hero", "SetHeroInt", "", "integer boolean true", "GetHeroInt boolean false" },
			{ "hero", "SetHeroXP", "", "integer boolean false", "GetHeroXP" },
			{ "hero", "SetHeroLevel", "", "integer boolean false", "GetHeroLevel" },
			{ "hero", "SuspendHeroXP", "", "boolean", "IsSuspendedXP" },
			{ "hero", "BlzSetHeroProperName", "", "string", "GetHeroProperName" },
			{ "hero", "UnitModifySkillPoints", "", "integer", "GetHeroSkillPoints" },
			{ "item", "SetItemUserData", "", "integer", "GetItemUserData" },
			{ "item", "SetItemCharges", "", "integer", "GetItemCharges" },
			{ "item", "SetItemInvulnerable", "", "boolean", "IsItemInvulnerable" },
			{ "item", "SetItemVisible", "", "boolean", "IsItemVisible" },
			{ "item", "SetItemPawnable", "", "boolean", "IsItemPawnable" },
			{ "destructable", "SetDestructableLife", "", "real", "GetDestructableLife" },
			{ "destructable", "SetDestructableMaxLife", "", "real", "GetDestructableMaxLife" },
			{ "destructable", "SetDestructableInvulnerable", "", "boolean", "IsDestructableInvulnerable" },
			{ "destructable", "SetDestructableOccluderHeight", "", "real", "GetDestructableOccluderHeight" },
			{ "player", "SetPlayerState", "playerstate ConvertPlayerState(1)", "integer", "GetPlayerState" },
			{ "player", "SetPlayerState", "playerstate ConvertPlayerState(2)", "integer", "GetPlayerState" },
			{ "player", "SetPlayerState", "playerstate ConvertPlayerState(5)", "integer", "GetPlayerState" },
			{ "player", "SetPlayerState", "playerstate ConvertPlayerState(6)", "integer", "GetPlayerState" },
			{ "player", "SetPlayerState", "playerstate ConvertPlayerState(25)", "integer", "GetPlayerState" },
			{ "player", "SetPlayerHandicap", "", "real", "GetPlayerHandicap" },
			{ "player", "SetPlayerHandicapXP", "", "real", "GetPlayerHandicapXP" },
			{ "player", "SetPlayerHandicapDamage", "", "real", "GetPlayerHandicapDamage" },
			{ "player", "SetPlayerHandicapReviveTime", "", "real", "GetPlayerHandicapReviveTime" },
			{ "player", "SetPlayerName", "", "string", "GetPlayerName" },
			{ "player", "SetPlayerTechMaxAllowed", "integer 'x001'", "integer", "GetPlayerTechMaxAllowed" },
			{ "player", "SetPlayerTechResearched", "integer 'Rx01'", "integer",
					"GetPlayerTechCount boolean true" },
			{ "player", "SetPlayerTaxRate", "player Player(0),playerstate ConvertPlayerState(1)", "integer",
					"GetPlayerTaxRate" },
			{ "player", "SetPlayerAlliance", "player Player(2),alliancetype ConvertAllianceType(1)", "boolean",
					"GetPlayerAlliance" },
			{ "rect", "SetRect", "", "real real 9,real 9,real 9", "GetRectMinX" },
			{ "rect", "MoveRectTo", "", "real real 1", "GetRectCenterX" },
			{ "location", "MoveLocation", "", "real real 1", "GetLocationX" },
			{ "timer", "TimerStart", "", "real boolean false,code null", "TimerGetTimeout" },
			{ "trigger", "TriggerWaitOnSleeps", "", "boolean", "IsTriggerWaitOnSleeps" },
			{ "quest", "QuestSetCompleted", "", "boolean", "IsQuestCompleted" },
			{ "quest", "QuestSetFailed", "", "boolean", "IsQuestFailed" },
			{ "quest", "QuestSetRequired", "", "boolean", "IsQuestRequired" },
			{ "quest", "QuestSetDiscovered", "", "boolean", "IsQuestDiscovered" },
			{ "quest", "QuestSetEnabled", "", "boolean", "IsQuestEnabled" },
			{ "hashtable", "SaveInteger", "integer 1,integer 2", "integer", "LoadInteger" },
			{ "hashtable", "SaveReal", "integer 1,integer 2", "real", "LoadReal" },
			{ "hashtable", "SaveBoolean", "integer 1,integer 2", "boolean", "LoadBoolean" },
			{ "hashtable", "SaveStr", "integer 1,integer 2", "string", "LoadStr" },
			{ "gamecache", "StoreInteger", "string \"m\",string \"Integer\"", "integer", "GetStoredInteger" },
			{ "gamecache", "StoreReal", "string \"m\",string \"Real\"", "real", "GetStoredReal" },
			{ "gamecache", "StoreBoolean", "string \"m\",string \"Boolean\"", "boolean", "GetStoredBoolean" },
			{ "gamecache", "StoreString", "string \"m\",string \"String\"", "string", "GetStoredString" },
			{ "", "SetFloatGameState", "fgamestate ConvertFGameState(2)", "real", "GetFloatGameState" },
			{ "", "SetTimeOfDayScale", "", "real", "GetTimeOfDayScale" },
			{ "camerasetup", "CameraSetupSetField", "camerafield ConvertCameraField(0)", "real real 0",
					"CameraSetupGetField" },
			{ "camerasetup", "CameraSetupSetDestPosition", "", "real real 1,real 0", "CameraSetupGetDestPositionX" },
			{ "camerasetup", "BlzCameraSetupSetLabel", "", "string", "BlzCameraSetupGetLabel" },
			{ "leaderboard", "LeaderboardSetLabel", "", "string", "LeaderboardGetLabelText" },
			{ "ability", "BlzSetAbilityIntegerField", "abilityintegerfield ConvertAbilityIntegerField('alev')",
					"integer", "BlzGetAbilityIntegerField" },
			{ "ability", "BlzSetAbilityRealLevelField",
					"abilityreallevelfield ConvertAbilityRealLevelField('acdn'),integer 0", "real",
					"BlzGetAbilityRealLevelField" },
			{ "ability", "BlzSetAbilityIntegerLevelField",
					"abilityintegerlevelfield ConvertAbilityIntegerLevelField('amcs'),integer 0", "integer",
					"BlzGetAbilityIntegerLevelField" },
			{ "ability", "BlzSetAbilityStringField", "abilitystringfield ConvertAbilityStringField('anam')",
					"string", "BlzGetAbilityStringField" },
			{ "ability", "BlzSetAbilityBooleanField", "abilitybooleanfield ConvertAbilityBooleanField('aher')",
					"boolean", "BlzGetAbilityBooleanField" },
			{ "unit", "BlzSetUnitWeaponIntegerField",
					"unitweaponintegerfield ConvertUnitWeaponIntegerField('ua1b'),integer 0", "integer",
					"BlzGetUnitWeaponIntegerField" },
			{ "unit", "BlzSetUnitWeaponRealField",
					"unitweaponrealfield ConvertUnitWeaponRealField('ua1c'),integer 0", "real",
					"BlzGetUnitWeaponRealField" },
			{ "unit", "BlzSetUnitRealField", "unitrealfield ConvertUnitRealField('uhpr')", "real",
					"BlzGetUnitRealField" },
			{ "unit", "BlzSetUnitStringField", "unitstringfield ConvertUnitStringField('unam')", "string",
					"BlzGetUnitStringField" },
			{ "item", "BlzSetItemBooleanField", "itembooleanfield ConvertItemBooleanField('iper')", "boolean",
					"BlzGetItemBooleanField" },
			{ "item", "BlzSetItemStringField", "itemstringfield ConvertItemStringField('unam')", "string",
					"BlzGetItemStringField" },
	};

	/** State, setter and value where a script reads something else than it set: what is cut, refused or kept back. */
	private static final String[][] OTHERWISE = {
			{ "", "SetUnitState unitstate ConvertUnitState(0)", "-1.5=0.000|huge=600.000|-huge=0.000|endless=0.000" },
			{ "", "SetUnitState unitstate ConvertUnitState(1)",
					"1.5=600.000|0=600.000|-1.5=600.000|huge=600.000|-huge=600.000|nan=600.000|endless=600.000|"
					+ "-endless=600.000" },
			{ "", "SetUnitState unitstate ConvertUnitState(2)", "-1.5=0.000|huge=100.000|-huge=0.000|endless=0.000" },
			{ "", "SetUnitState unitstate ConvertUnitState(3)",
					"1.5=100.000|0=100.000|-1.5=100.000|huge=100.000|-huge=100.000|nan=100.000|endless=100.000|"
					+ "-endless=100.000" },
			{ "", "SetWidgetLife", "-1.5=0.000|huge=600.000|-huge=0.000|endless=0.000" },
			{ "", "SetUnitFacing", "1.5=0.000|-1.5=0.000|huge=0.000|-huge=0.000|endless=0.000" },
			{ "", "SetUnitMoveSpeed",
					"0=1.000|-1.5=1.000|huge=522.000|-huge=1.000|nan=1.000|endless=1.000|-endless=1.000" },
			{ "", "SetUnitAcquireRange",
					"1.5=600.000|0=600.000|-1.5=600.000|-huge=600.000|nan=600.000|endless=600.000|"
					+ "-endless=600.000" },
			{ "", "BlzSetUnitArmor", "endless=0.000" },
			{ "", "BlzSetUnitName", "''='Fighter'|null='Fighter'" },
			{ "", "SetHeroXP", "-3=0|2000000000=5400|-2000000000=0" },
			{ "", "SetHeroLevel", "0=2|-3=2|2000000000=10|-2000000000=2" },
			{ "", "BlzSetHeroProperName", "null='Aaa'" },
			{ "", "UnitModifySkillPoints", "0=1|-3=0|2000000000=3|-2000000000=0" },
			{ "", "SetItemCharges", "-3=0|-2000000000=0" },
			{ "", "SetDestructableMaxLife", "-1.5=50.000|-huge=50.000|endless=50.000" },
			{ "", "SetDestructableOccluderHeight", "-1.5=0.000|-huge=0.000|endless=0.000" },
			{ "", "SetPlayerState playerstate ConvertPlayerState(1)", "-3=0|2000000000=9999999|-2000000000=0" },
			{ "", "SetPlayerState playerstate ConvertPlayerState(2)", "-3=0|2000000000=9999999|-2000000000=0" },
			{ "", "SetPlayerState playerstate ConvertPlayerState(25)", "3=1|-3=1|2000000000=1|-2000000000=1" },
			{ "", "SetPlayerHandicap",
					"0=0.010|-1.5=0.010|huge=100.000|-huge=0.010|nan=0.010|endless=0.010|-endless=0.010" },
			{ "", "SetPlayerHandicapXP",
					"0=0.010|-1.5=0.010|huge=100.000|-huge=0.010|nan=0.010|endless=0.010|-endless=0.010" },
			{ "", "SetPlayerTechMaxAllowed integer 'x001'", "-3=2147483647|-2000000000=2147483647" },
			{ "", "SetPlayerTechResearched integer 'Rx01'", "-3=0|2000000000=3|-2000000000=0" },
			{ "", "SetRect", "-1.5=0.000|huge=9.000|-huge=0.000|endless=0.000" },
			{ "", "MoveRectTo", "endless=0.000" },
			{ "", "SaveStr integer 1,integer 2", "null=null" },
			{ "", "StoreString string 'm',string 'String'", "null=null" },
			{ "", "SetFloatGameState fgamestate ConvertFGameState(2)", "-1.5=22.500|endless=24.000" },
			{ "", "CameraSetupSetField camerafield ConvertCameraField(0)", "-1.5=0.000|-huge=0.000|endless=0.000" },
			{ "", "BlzSetUnitRealField unitrealfield ConvertUnitRealField('uhpr')", "endless=0.000" },
			{ "dead", "SetUnitState unitstate ConvertUnitState(0)",
					"-1.5=-1.500|-huge=-1000000448000000000.000|endless=-0.000" },
			{ "dead", "SetWidgetLife", "-1.5=-1.500|-huge=-1000000448000000000.000|endless=-0.000" },
			{ "illusion", "SetHeroStr", "3=0|-3=0|2000000000=0|-2000000000=0" },
			{ "illusion", "SetHeroAgi", "3=0|-3=0|2000000000=0|-2000000000=0" },
			{ "illusion", "SetHeroInt", "3=0|-3=0|2000000000=0|-2000000000=0" },
			{ "illusion", "SetHeroXP", "3=0|2000000000=0" },
			{ "illusion", "SetHeroLevel", "3=0|0=0|-3=0|2000000000=0|-2000000000=0" },
			{ "illusion", "SuspendHeroXP", "false=true" },
			{ "illusion", "BlzSetHeroProperName", "'abc'=''|null=''" },
			{ "illusion", "UnitModifySkillPoints", "3=0|0=0|2000000000=0" },
	};

	private static final int TREES = 28;
	/** How an object of a kind is made. */
	private static final Map<String, String[]> KINDS = new LinkedHashMap<>();
	private static final Map<String, String[]> VALUES = new LinkedHashMap<>();
	/** What is done to a unit or an item before the value is set. */
	private static final Map<String, String> STATES = new LinkedHashMap<>();

	static {
		KINDS.put("unit", new String[] { "unit", "NewUnit('x001')" });
		KINDS.put("hero", new String[] { "unit", "NewUnit('Xh01')" });
		KINDS.put("widget", new String[] { "unit", "NewUnit('x001')" });
		KINDS.put("item", new String[] { "item", "CreateItem('xi01', 1100, 1100)" });
		KINDS.put("destructable", new String[] { "destructable", "NewTree()" });
		KINDS.put("player", new String[] { "player", "Player(1)" });
		KINDS.put("rect", new String[] { "rect", "Rect(0, 0, 100, 100)" });
		KINDS.put("location", new String[] { "location", "Location(5, 5)" });
		KINDS.put("timer", new String[] { "timer", "CreateTimer()" });
		KINDS.put("trigger", new String[] { "trigger", "CreateTrigger()" });
		KINDS.put("quest", new String[] { "quest", "CreateQuest()" });
		KINDS.put("hashtable", new String[] { "hashtable", "InitHashtable()" });
		KINDS.put("gamecache", new String[] { "gamecache", "InitGameCache(\"own.w3v\")" });
		KINDS.put("camerasetup", new String[] { "camerasetup", "CreateCameraSetup()" });
		KINDS.put("leaderboard", new String[] { "leaderboard", "CreateLeaderboard()" });
		KINDS.put("ability", new String[] { "ability", "BlzGetUnitAbility(NewUnit('x001'), 'Atst')" });
		VALUES.put("integer", new String[] { "3", "0", "-3", "2000000000", "-2000000000" });
		VALUES.put("real", new String[] { "1.5", "0", "-1.5", "huge", "-huge", "nan", "endless", "-endless" });
		VALUES.put("boolean", new String[] { "true", "false" });
		VALUES.put("string", new String[] { "\"abc\"", "\"\"", "null" });
		STATES.put("dead", "call KillUnit(o)");
		STATES.put("hidden", "call ShowUnit(o, false)");
		STATES.put("paused", "call PauseUnit(o, true)");
		STATES.put("loaded", "call Board(NewUnit('x0z1'), o)");
		STATES.put("illusion", "call MakeIllusion(o)");
		STATES.put("removed", "call RemoveUnit(o)");
	}

	private static final String[] OTHERS = { "CreateItem(integer,real,real) item", "Rect(real,real,real,real) rect",
			"Location(real,real) location", "CreateTimer() timer", "CreateQuest() quest", "InitHashtable() hashtable",
			"InitGameCache(string) gamecache", "CreateCameraSetup() camerasetup",
			"CreateLeaderboard() leaderboard",
			"BlzGetUnitAbility(unit,integer) ability", "ExecuteFunc(string) nothing",
			"CreateUnit(player,integer,real,real,real) unit", "ShowUnit(unit,boolean) nothing",
			"KillUnit(unit) nothing", "Board(unit,unit) nothing", "MakeIllusion(unit) nothing",
			"RemoveUnit(unit) nothing", "RemoveItem(item) nothing",
			"EnumDestructablesInRect(rect,boolexpr,code) nothing", "GetEnumDestructable() destructable",
			"TriggerRegisterTimerEvent(trigger,real,boolean) event" };

	private static List<String[]> typed(final String list) {
		final List<String[]> typed = new ArrayList<>();
		if (!list.isEmpty()) {
			for (final String one : list.split(",")) {
				typed.add(one.split(" ", 2));
			}
		}
		return typed;
	}

	private static final class Pairs extends ContinuedGame.Story {
		private final String script;

		Pairs(final String state) {
			final Set<String> types = new LinkedHashSet<>();
			final Set<String> natives = new LinkedHashSet<>();
			final StringBuilder functions = new StringBuilder();
			final StringBuilder globals = new StringBuilder();
			final StringBuilder last = new StringBuilder();
			int count = 0;
			for (final String other : OTHERS) {
				natives.add(declared(other, types));
			}
			for (final String[] pair : PAIRS) {
				final String[] kind = pair[0].isEmpty() ? new String[] { "", "" } : KINDS.get(pair[0]);
				if (!state.isEmpty() && !"unit".equals(kind[0])) {
					continue;
				}
				final List<String[]> between = typed(pair[2]);
				final String type = pair[3].split(" ")[0];
				final List<String[]> after = typed(pair[3].substring(type.length()).trim());
				final String getter = pair[4].split(" ")[0];
				final List<String[]> read = typed(pair[4].substring(getter.length()).trim());
				if (!after.isEmpty() && pair[1].contains("BlzSetUnit")) {
					read.addAll(after);
				}
				final StringBuilder setTypes = new StringBuilder(kind[0]);
				final StringBuilder getTypes = new StringBuilder(kind[0]);
				final StringBuilder set = new StringBuilder();
				final StringBuilder get = new StringBuilder();
				for (final String[] one : between) {
					if (one[1].startsWith("Convert")) {
						natives.add(declared(one[1].substring(0, one[1].indexOf('(')) + "(integer) " + one[0], types));
					}
					append(setTypes, one[0]);
					append(getTypes, one[0]);
					set.append(", ").append(one[1]);
					get.append(", ").append(one[1]);
				}
				append(setTypes, type);
				final StringBuilder rest = new StringBuilder();
				for (final String[] one : after) {
					append(setTypes, one[0]);
					rest.append(", ").append(one[1]);
				}
				for (final String[] one : read) {
					append(getTypes, one[0]);
					get.append(", ").append(one[1]);
				}
				final boolean answers = pair[1].startsWith("Save") || pair[1].contains("Field")
						|| pair[1].equals("UnitModifySkillPoints")
						|| pair[1].equals("StoreString");
				natives.add(declared(pair[1] + "(" + setTypes + ") " + (answers ? "boolean" : "nothing"), types));
				natives.add(declared(getter + "(" + getTypes + ") " + type, types));
				// What all games have once ends with its ordinary value, for a loaded game to have kept it.
				if (kind[0].isEmpty() || kind[0].equals("player") || kind[0].equals("gamecache")) {
					last.append("call Set").append(count).append("()\n");
				}
				for (final String value : VALUES.get(type)) {
					final String object = kind[0].isEmpty() ? "" : "o" + count;
					if (!object.isEmpty()) {
						globals.append(kind[0]).append(' ').append(object).append(" = null\n");
					}
					final String getCall = getter + "(" + (object + get).replaceFirst("^, ", "") + ")";
					final String text = type.equals("integer") ? "I2S(" + getCall + ")"
							: type.equals("real") ? "R2S(" + getCall + ")" : getCall;
					final String what = pair[1] + (pair[2].isEmpty() ? "" : " " + pair[2].replace("\"", "'")) + " "
							+ value.replace('"', '\'') + ": ";
					final String say = type.equals("boolean")
							? "if " + getCall + " then\ncall Say(\"" + what + "true\")\nelse\ncall Say(\"" + what
									+ "false\")\nendif\n"
							: type.equals("string")
									? "if " + getCall + " == null then\ncall Say(\"" + what + "null\")\nelse\ncall Say(\""
											+ what + "'\" + " + getCall + " + \"'\")\nendif\n"
									: "call Say(\"" + what + "\" + " + text + ")\n";
					functions.append("function Read").append(count).append(" takes nothing returns nothing\n")
							.append(say).append("endfunction\nfunction Set").append(count)
							.append(" takes nothing returns nothing\n");
					if (!object.isEmpty()) {
						functions.append("set ").append(object).append(" = ").append(kind[1]).append('\n')
								.append(STATES.getOrDefault(state, "").replace("(o", "(" + object)
										.replace(", o)", ", " + object + ")"))
								.append('\n');
					}
					functions.append("call ").append(pair[1]).append('(').append((object + set).replaceFirst("^, ", ""))
							.append(object.isEmpty() && (set.length() == 0) ? "" : ", ").append(value).append(rest)
							.append(")\nendfunction\n");
					count++;
				}
			}
			final StringBuilder text = new StringBuilder();
			for (final String type : types) {
				text.append("type ").append(type).append(" extends ").append(type.equals("fgamestate") ? "gamestate"
						: "handle").append('\n');
			}
			text.append(String.join("\n", natives)).append("\nglobals\ndestructable tree = null\ninteger trees = 0\n"
					+ "integer walked = 0\nreal huge = 0\nreal endless = 0\nreal nan = 0\n").append(globals)
					.append("endglobals\n")
					.append("function NewUnit takes integer id returns unit\n")
					.append("return CreateUnit(Player(0), id, 1100, 1100, 0)\nendfunction\n")
					.append("function TakeTree takes nothing returns nothing\n"
							+ "if walked == trees then\nset tree = GetEnumDestructable()\nendif\n"
							+ "set walked = walked + 1\nendfunction\n")
					.append("function NewTree takes nothing returns destructable\n")
					.append("set tree = null\ncall EnumDestructablesInRect(Rect(0, 2300, 4000, 3300), null, "
							+ "function TakeTree)\n"
					+ "set trees = trees + 1\nset walked = 0\n" + "return tree\nendfunction\n").append(functions)
					.append("function Before takes nothing returns nothing\nlocal integer i = 0\nloop\nexitwhen i >= ")
					.append(count)
					.append("\ncall ExecuteFunc(\"Set\" + I2S(i))\ncall ExecuteFunc(\"Read\" + I2S(i))\nset i = i + 1\n")
					.append("endloop\n").append(last).append("call ReadAll()\nendfunction\n")
					.append("function main takes nothing returns nothing\nlocal trigger t = CreateTrigger()\n")
					.append("local trigger u = CreateTrigger()\n"
							+ "set huge = 1000000000.0\nset huge = huge * huge\nset endless = huge * huge * huge\n")
					.append("set nan = endless - endless\n")
					.append("call TriggerRegisterTimerEvent(t, 0.1, false)\ncall TriggerAddAction(t, function Before)\n")
					.append("call TriggerRegisterTimerEvent(u, 0.5, false)\ncall TriggerAddAction(u, function ReadAll)\n")
					.append("endfunction\n");
			final String readAll = "function ReadAll takes nothing returns nothing\nlocal integer i = 0\n"
					+ "call Say(\"again\")\nloop\nexitwhen i >= " + count
					+ "\ncall ExecuteFunc(\"Read\" + I2S(i))\nset i = i + 1\nendloop\nendfunction\n";
			this.script = text.toString().replace("function Before takes", readAll + "function Before takes");
		}

		private static void append(final StringBuilder list, final String type) {
			list.append(list.length() == 0 ? "" : ",").append(type);
		}

		private static String declared(final String entry, final Set<String> types) {
			final String name = entry.substring(0, entry.indexOf('('));
			final String inside = entry.substring(entry.indexOf('(') + 1, entry.indexOf(')'));
			final String result = entry.substring(entry.indexOf(')') + 2);
			final StringBuilder text = new StringBuilder("native ").append(name).append(" takes ");
			final List<String> all = new ArrayList<>();
			if (inside.isEmpty()) {
				text.append("nothing");
			}
			else {
				int i = 0;
				for (final String type : inside.split(",")) {
					text.append(i == 0 ? "" : ", ").append(type).append(" p").append(i++);
					all.add(type);
				}
			}
			all.add(result);
			for (final String type : all) {
				if (!ContinuedGame.SCRIPT.contains("type " + type + " ") && !Arrays
						.asList("integer", "real", "boolean", "string", "code", "nothing").contains(type)) {
					if (type.equals("fgamestate")) {
						types.add("gamestate");
					}
					types.add(type);
				}
			}
			return text.append(" returns ").append(result).toString();
		}

		@Override
		String units() {
			return "[x001]\ncargoSize=1\n" + OldSaveWorld.FIGHTER + String.join("\n", "", "Name=Fighter",
					"mana0=50", "manaN=100", "abilList=Atst", "[x0z1]", OldSaveWorld.FIGHTER, "abilList=Acar",
					"[Xh01]", OldSaveWorld.FIGHTER, "cargoSize=1", "STR=22",
					"AGI=13", "INT=17", "STRplus=2.7", "AGIplus=1.5", "INTplus=1.8", "Primary=STR", "Propernames=Aaa,Bbb",
					"mana0=50", "manaN=100", "abilList=Atst", "heroAbilList=Atst", "");
		}

		@Override
		String items() {
			return String.join("\n", "[xi01]", "HP=75", "class=Permanent", "Level=1", "uses=2", "");
		}

		@Override
		String abilities() {
			return String.join("\n", "[Atst]", "code=Arep", "levels=3", "Cool1=5", "Cool2=5", "Cool3=5", "Cost1=10",
					"Cost2=10",
					"Cost3=10", "hero=0", "Name=Bolt", "[Acar]", "code=Acar", "levels=1", "DataA1=8", "Rng1=150", "");
		}

		@Override
		String upgrades() {
			return String.join("\n", "[Rx01]", "maxlevel=3", "class=melee", "");
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 0; i < TREES; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 256 + ((i % 14) * 256),
						2600 + ((i / 14) * 256), 0, 1, 0);
			}
		}

		@Override
		String script() {
			return this.script;
		}
	}

	/** The fields of abilities are found through a table of the game's data; these are rows of its form. */
	private static ContinuedGame withFields(final ContinuedGame game) {
		final String[] columns = { "ID", "field", "slk", "index", "repeat", "data", "type" };
		final String[][] rows = { columns, { "alev", "levels", "AbilityData", "-1", "0", "0", "int" },
				{ "acdn", "Cool", "AbilityData", "-1", "4", "0", "unreal" },
				{ "amcs", "Cost", "AbilityData", "-1", "4", "0", "int" },
				{ "anam", "Name", "Profile", "0", "0", "0", "string" },
				{ "aher", "hero", "AbilityData", "-1", "0", "0", "bool" } };
		final StringBuilder table = new StringBuilder("ID;PWXL;N;E\nB;X" + columns.length + ";Y" + rows.length + ";D0\n");
		for (int y = 0; y < rows.length; y++) {
			for (int x = 0; x < columns.length; x++) {
				table.append("C;X").append(x + 1).append(x == 0 ? ";Y" + (y + 1) : "").append(";K\"").append(rows[y][x])
						.append("\"\n");
			}
		}
		final byte[] text = table.append("E\n").toString().getBytes(StandardCharsets.UTF_8);
		final Object viewer = TestObjects.get(game, "viewer");
		TestObjects.set(viewer, "dataSource", Proxy.newProxyInstance(SetAndReadBackTest.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> method.getName().equals("getResourceAsStream")
						? new ByteArrayInputStream(((String) args[0]).endsWith(".slk") ? text : new byte[0])
						: method.getReturnType() == boolean.class ? (Object) true
								: method.getReturnType() == DataSource.class ? proxy : null));
		TestObjects.set(viewer, "allObjectData", new Warcraft3MapRuntimeObjectData(null, null, null, null,
				(ObjectData) TestObjects.get(game.game.getAbilityData(), "abilityData"), null, null, null, null));
		return game;
	}

	/** What R2S makes of the reals; a script's reals have no infinity and nothing that is not a number. */
	private static String plain(final String value, final boolean real) {
		switch (value) {
		case "null":
			return "''";
		case "huge":
			return "1000000448000000000.000";
		case "-huge":
			return "-1000000448000000000.000";
		case "endless":
			return "-0.000";
		case "nan":
		case "-endless":
			return "0.000";
		default:
			return !real ? value : value.contains(".") ? value + "00" : value + ".000";
		}
	}

	private static String expected(final String state, final String what, final boolean real) {
		final int end = what.lastIndexOf(' ');
		final String value = what.substring(end + 1);
		String expected = plain(value, real);
		for (final String[] row : OTHERWISE) {
			if ((row[0].isEmpty() || row[0].equals(state)) && row[1].equals(what.substring(0, end))) {
				for (final String one : row[2].split("\\|")) {
					if (one.startsWith(value + "=")) {
						expected = one.substring(value.length() + 1);
					}
				}
			}
		}
		return expected;
	}

	/** The lines after a word was said for the given time, without the step they were said in. */
	private static List<String> part(final ContinuedGame game, final int number) {
		final List<String> part = new ArrayList<>();
		int at = 0;
		for (final String line : game.said) {
			final String text = line.substring(line.indexOf(": ") + 2);
			if (text.equals("again")) {
				at++;
			}
			else if (at == number) {
				part.add(text);
			}
		}
		return part;
	}

	private static void check(final String state) throws IOException {
		final ContinuedGame game = withFields(new ContinuedGame(new Pairs(state)));
		game.playTo(5);
		final List<String> different = new ArrayList<>();
		for (final String line : part(game, 0)) {
			final int end = line.lastIndexOf(": ");
			final String what = line.substring(0, end);
			final String read = line.substring(end + 2);
			final String expected = expected(state, what, read.matches("-?[0-9]+\\.[0-9]{3}"));
			if (!read.equals(expected)) {
				different.add(what + ": " + read + " instead of " + expected);
			}
		}
		assertEquals("", String.join("\n", different));
		assertTrue(part(game, 0).size() > 100);
		final ContinuedGame loaded = withFields(game.savedAndLoaded());
		game.playTo(12);
		loaded.playTo(12);
		assertEquals(part(game, 0).size(), part(game, 2).size());
		assertEquals(String.join("\n", part(game, 2)), String.join("\n", part(loaded, loadedPart(loaded))));
		loaded.close();
		game.close();
	}

	/** A loaded game says only what its script says after the load. */
	private static int loadedPart(final ContinuedGame loaded) {
		return part(loaded, 0).isEmpty() ? 1 : 2;
	}

	/** Without the profile's own file. */
	@BeforeEach
	void useNoDisk() {
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return null;
			}

			@Override
			public boolean write(final byte[] bytes) {
				return true;
			}
		});
	}

	@AfterEach
	void putDiskBack() throws IOException {
		CGameCache.restoreSnapshot(null);
		CGameCache.setDisk(null);
	}

	@Test
	void whatAScriptSetsItReadsBack() throws IOException {
		check("");
	}

	@Test
	void alsoOnADeadUnit() throws IOException {
		check("dead");
	}

	@Test
	void alsoOnAHiddenUnit() throws IOException {
		check("hidden");
	}

	@Test
	void alsoOnAPausedUnit() throws IOException {
		check("paused");
	}

	@Test
	void alsoOnAUnitInATransport() throws IOException {
		check("loaded");
	}

	@Test
	void alsoOnAnIllusion() throws IOException {
		check("illusion");
	}

	@Test
	void alsoOnAUnitRemovedInTheSameStep() throws IOException {
		check("removed");
	}

	@Test
	void theScaleOfTheInterfaceIsWhatAScriptSet() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String script() {
				return String.join("\n", "native BlzSetHUDScale takes integer percent returns nothing",
						"native BlzGetHUDScale takes nothing returns real", "function main takes nothing returns nothing",
						"call Say(R2S(BlzGetHUDScale()))", "call BlzSetHUDScale(80)", "call Say(R2S(BlzGetHUDScale()))",
						"endfunction", "");
			}
		});
		game.playTo(2);
		assertTrue(game.said.get(0).endsWith("100.000"), game.said.toString());
		assertTrue(game.said.get(1).endsWith("80.000"), game.said.toString());
		game.close();
	}
}
