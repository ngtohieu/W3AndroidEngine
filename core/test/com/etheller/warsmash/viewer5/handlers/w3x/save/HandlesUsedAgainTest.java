package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;

/**
 * A script goes on holding, in a variable and in a hashtable, a handle whose object it has destroyed, while it makes
 * more of the kind: what it does to the old one reaches none of the new ones, for every kind of handle that can be
 * destroyed and through a save at any step.
 */
class HandlesUsedAgainTest {
	/** Type, how one is made, what destroys it, the name in the natives of hashtables, a change, and what shows it. */
	static final String[][] KINDS = {
			{ "unit", "CreateUnit(Player(0), 'x001', 1100, 1100, 0)", "RemoveUnit(?)", "Unit", "SetUnitUserData(?, 7)",
					"I2S(GetUnitUserData(?))" },
			{ "item", "CreateItem('xi01', 1200, 1200)", "RemoveItem(?)", "Item", "SetItemUserData(?, 7)",
					"I2S(GetItemUserData(?))" },
			{ "destructable", "CreateDestructable('xt01', 1400, 1400, 0, 1, 0)", "RemoveDestructable(?)", "Destructable",
					"SetDestructableLife(?, 7)", "R2S(GetDestructableLife(?))" },
			{ "group", "CreateGroup()", "DestroyGroup(?)", "Group", "GroupAddUnit(?, walker)",
					"I2S(BlzGroupGetSize(?))" },
			{ "force", "CreateForce()", "DestroyForce(?)", "Force", "ForceAddPlayer(?, Player(0))",
					"Truth(BlzForceHasPlayer(?, Player(0)))" },
			{ "timer", "CreateTimer()", "DestroyTimer(?)", "Timer", "TimerStart(?, 70, false, null)",
					"R2S(TimerGetTimeout(?))" },
			{ "trigger", "CreateTrigger()", "DestroyTrigger(?)", "Trigger", "DisableTrigger(?)",
					"Truth(IsTriggerEnabled(?))" },
			{ "rect", "Rect(100, 100, 200, 200)", "RemoveRect(?)", "Rect", "SetRect(?, 7, 7, 300, 300)",
					"R2S(GetRectMinX(?))" },
			{ "region", "CreateRegion()", "RemoveRegion(?)", "Region", "RegionAddCell(?, 1100, 1100)",
					"Truth(IsPointInRegion(?, 1100, 1100))" },
			{ "location", "Location(100, 100)", "RemoveLocation(?)", "Location", "MoveLocation(?, 7, 7)",
					"R2S(GetLocationX(?))" },
			{ "quest", "CreateQuest()", "DestroyQuest(?)", "Quest", "QuestSetCompleted(?, true)",
					"Truth(IsQuestCompleted(?))" },
			{ "defeatcondition", "CreateDefeatCondition()", "DestroyDefeatCondition(?)", "DefeatCondition",
					"DefeatConditionSetDescription(?, \"7\")", "\"\"" },
			{ "unitpool", "CreateUnitPool()", "DestroyUnitPool(?)", "UnitPool", "UnitPoolAddUnitType(?, 'x001', 1)",
					"\"\"" },
			{ "itempool", "CreateItemPool()", "DestroyItemPool(?)", "ItemPool", "ItemPoolAddItemType(?, 'xi01', 1)",
					"\"\"" },
			{ "fogmodifier", "CreateFogModifierRadius(Player(0), ConvertFogState(4), 1200, 1200, 500, true, false)",
					"DestroyFogModifier(?)", "FogModifier", "FogModifierStart(?)", "\"\"" },
			{ "effect", "AddSpecialEffect(\"x.mdx\", 1100, 1100)", "DestroyEffect(?)", "Effect",
					"BlzSetSpecialEffectX(?, 7)", "\"\"" },
			{ "lightning", "AddLightningEx(\"CLPB\", false, 1, 1, 1, 9, 9, 9)", "DestroyLightning(?)", "Lightning",
					"SetLightningColor(?, 0, 1, 1, 1)", "R2S(GetLightningColorR(?))" },
			{ "texttag", "CreateTextTag()", "DestroyTextTag(?)", "TextTag", "SetTextTagText(?, \"7\", 0.02)", "\"\"" },
			{ "image", "CreateImage(\"x.blp\", 64, 64, 0, 100, 100, 0, 0, 0, 0, 1)", "DestroyImage(?)", "Image",
					"SetImagePosition(?, 7, 7, 0)", "\"\"" },
			{ "multiboard", "CreateMultiboard()", "DestroyMultiboard(?)", "Multiboard", "MultiboardSetRowCount(?, 7)",
					"I2S(MultiboardGetRowCount(?))" },
			{ "multiboarditem", "MultiboardGetItem(board, 0, 0)", "MultiboardReleaseItem(?)", "MultiboardItem",
					"MultiboardSetItemWidth(?, 0.07)", "\"\"" },
			{ "leaderboard", "CreateLeaderboard()", "DestroyLeaderboard(?)", "Leaderboard",
					"LeaderboardAddItem(?, \"7\", 7, Player(0))", "I2S(LeaderboardGetItemCount(?))" },
			{ "timerdialog", "CreateTimerDialog(clock)", "DestroyTimerDialog(?)", "TimerDialog",
					"TimerDialogDisplay(?, true)", "Truth(IsTimerDialogDisplayed(?))" },
			{ "triggeraction", "TriggerAddAction(host, function Count)", "TriggerRemoveAction(host, ?)", "TriggerAction",
					"TriggerRemoveAction(host, ?)", "Counted()" },
			{ "triggercondition", "TriggerAddCondition(host, counting)", "TriggerRemoveCondition(host, ?)",
					"TriggerCondition", "TriggerRemoveCondition(host, ?)", "Counted()" },
			{ "dialog", "DialogCreate()", "DialogDestroy(?)", "Dialog", "DialogClear(?)", "\"\"" },
			{ "button", "OwnButton()", "DialogClear(LoadDialogHandle(table, -1, GetHandleId(?)))", "Button",
					"DialogClear(LoadDialogHandle(table, -1, GetHandleId(?)))", "\"\"" },
			{ "questitem", "OwnQuestItem()", "DestroyQuest(LoadQuestHandle(table, -1, GetHandleId(?)))", "QuestItem",
					"QuestItemSetCompleted(?, true)", "Truth(IsQuestItemCompleted(?))" },
			{ "event", "OwnEvent()", "DestroyTrigger(LoadTriggerHandle(table, -1, GetHandleId(?)))", "TriggerEvent",
					"DestroyTrigger(LoadTriggerHandle(table, -1, GetHandleId(?)))", "\"\"" },
			{ "sound", "NewSound()", "KillSoundWhenDone(?)", "Sound", "SetSoundDuration(?, 7)",
					"I2S(GetSoundDuration(?))" },
			{ "boolexpr", "And(counting, counting)", "DestroyBoolExpr(?)", "BooleanExpr", "DestroyBoolExpr(?)",
					"\"\"" },
			{ "trackable", "CreateTrackable(\"x.mdx\", 1100, 1100, 0)", "Nothing()", "Trackable", "Nothing()", "\"\"" },
			{ "ubersplat", "CreateUbersplat(1100, 1100, \"TEST\", 255, 255, 255, 255, false, false)",
					"DestroyUbersplat(?)", "Ubersplat", "ShowUbersplat(?, false)", "\"\"" },
			// No hashtable takes these two; an array stands in its place.
			{ "weathereffect", "AddWeatherEffect(place, 'RAhr')", "RemoveWeatherEffect(?)", "Weather",
					"EnableWeatherEffect(?, true)", "\"\"" },
			{ "terraindeformation", "TerrainDeformCrater(1100, 1100, 300, 50, 100000, false)",
					"TerrainDeformStop(?, 0)", "Deformation", "TerrainDeformStop(?, 1000)", "\"\"" },
			{ "framehandle", "BlzCreateFrameByType(\"FRAME\", \"Own\", null, \"\", 0)", "BlzDestroyFrame(?)", "Frame",
					"BlzFrameSetAlpha(?, 7)", "I2S(BlzFrameGetAlpha(?))" },
	};

	private static final String[] NATIVES = {
			"BlzCreateFrameByType(string,string,framehandle,string,integer) framehandle",
			"BlzDestroyFrame(framehandle) nothing", "BlzFrameSetAlpha(framehandle,integer) nothing",
			"BlzFrameGetAlpha(framehandle) integer",
			"SaveFrameHandle(hashtable,integer,integer,framehandle) boolean",
			"LoadFrameHandle(hashtable,integer,integer) framehandle",
			"DialogCreate() dialog", "DialogAddButton(dialog,string,integer) button",
			"SaveButtonHandle(hashtable,integer,integer,button) boolean",
			"LoadButtonHandle(hashtable,integer,integer) button", "QuestCreateItem(quest) questitem",
			"QuestItemSetCompleted(questitem,boolean) nothing", "IsQuestItemCompleted(questitem) boolean",
			"SaveQuestItemHandle(hashtable,integer,integer,questitem) boolean",
			"LoadQuestItemHandle(hashtable,integer,integer) questitem",
			"SaveTriggerEventHandle(hashtable,integer,integer,event) boolean",
			"LoadTriggerEventHandle(hashtable,integer,integer) event", "NewSound() sound",
			"KillSoundWhenDone(sound) nothing", "SetSoundDuration(sound,integer) nothing",
			"GetSoundDuration(sound) integer", "SaveSoundHandle(hashtable,integer,integer,sound) boolean",
			"LoadSoundHandle(hashtable,integer,integer) sound", "And(boolexpr,boolexpr) boolexpr",
			"DestroyBoolExpr(boolexpr) nothing",
			"SaveBooleanExprHandle(hashtable,integer,integer,boolexpr) boolean",
			"LoadBooleanExprHandle(hashtable,integer,integer) boolexpr",
			"CreateTrackable(string,real,real,real) trackable",
			"SaveTrackableHandle(hashtable,integer,integer,trackable) boolean",
			"LoadTrackableHandle(hashtable,integer,integer) trackable",
			"CreateUbersplat(real,real,string,integer,integer,integer,integer,boolean,boolean) ubersplat",
			"DestroyUbersplat(ubersplat) nothing", "ShowUbersplat(ubersplat,boolean) nothing",
			"SaveUbersplatHandle(hashtable,integer,integer,ubersplat) boolean",
			"LoadUbersplatHandle(hashtable,integer,integer) ubersplat",
			"AddWeatherEffect(rect,integer) weathereffect", "RemoveWeatherEffect(weathereffect) nothing",
			"EnableWeatherEffect(weathereffect,boolean) nothing",
			"TerrainDeformCrater(real,real,real,real,integer,boolean) terraindeformation",
			"TerrainDeformStop(terraindeformation,integer) nothing",
			"TriggerRemoveAction(trigger,triggeraction) nothing",
			"TriggerAddCondition(trigger,boolexpr) triggercondition",
			"TriggerRemoveCondition(trigger,triggercondition) nothing",
			"SaveTriggerActionHandle(hashtable,integer,integer,triggeraction) boolean",
			"LoadTriggerActionHandle(hashtable,integer,integer) triggeraction",
			"SaveTriggerConditionHandle(hashtable,integer,integer,triggercondition) boolean",
			"LoadTriggerConditionHandle(hashtable,integer,integer) triggercondition",
			"TriggerEvaluate(trigger) boolean",
			"TriggerExecute(trigger) nothing",
			"Condition(code) conditionfunc",
			"AddLightningEx(string,boolean,real,real,real,real,real,real) lightning",
			"AddSpecialEffect(string,real,real) effect", "BlzForceHasPlayer(force,player) boolean",
			"BlzGroupGetSize(group) integer", "BlzSetSpecialEffectX(effect,real) nothing",
			"ConvertFogState(integer) fogstate", "CreateDefeatCondition() defeatcondition",
			"CreateDestructable(integer,real,real,real,real,integer) destructable",
			"CreateFogModifierRadius(player,fogstate,real,real,real,boolean,boolean) fogmodifier", "CreateForce() force",
			"CreateGroup() group", "CreateImage(string,real,real,real,real,real,real,real,real,real,integer) image",
			"CreateItem(integer,real,real) item", "CreateItemPool() itempool", "CreateLeaderboard() leaderboard",
			"CreateMultiboard() multiboard", "CreateQuest() quest", "CreateRegion() region", "CreateTextTag() texttag",
			"CreateTimer() timer", "CreateTimerDialog(timer) timerdialog",
			"CreateUnit(player,integer,real,real,real) unit", "CreateUnitPool() unitpool",
			"DefeatConditionSetDescription(defeatcondition,string) nothing",
			"DestroyDefeatCondition(defeatcondition) nothing", "DestroyEffect(effect) nothing",
			"DestroyFogModifier(fogmodifier) nothing", "DestroyForce(force) nothing", "DestroyGroup(group) nothing",
			"DestroyImage(image) nothing", "DestroyItemPool(itempool) nothing", "DestroyLeaderboard(leaderboard) nothing",
			"DestroyLightning(lightning) boolean", "DestroyMultiboard(multiboard) nothing", "DestroyQuest(quest) nothing",
			"DestroyTextTag(texttag) nothing", "DestroyTimer(timer) nothing", "DestroyTimerDialog(timerdialog) nothing",
			"DestroyTrigger(trigger) nothing", "DestroyUnitPool(unitpool) nothing", "DialogClear(dialog) nothing",
			"DialogDestroy(dialog) nothing", "DisableTrigger(trigger) nothing",
			"ExecuteFunc(string) nothing", "FlushChildHashtable(hashtable,integer) nothing",
			"FogModifierStart(fogmodifier) nothing", "ForceAddPlayer(force,player) nothing",
			"GetDestructableLife(destructable) real", "GetItemUserData(item) integer",
			"GetLightningColorR(lightning) real", "GetLocationX(location) real", "GetRectMinX(rect) real",
			"GetUnitUserData(unit) integer", "GroupAddUnit(group,unit) boolean",
			"HaveSavedHandle(hashtable,integer,integer) boolean", "InitHashtable() hashtable",
			"IsPointInRegion(region,real,real) boolean", "IsQuestCompleted(quest) boolean",
			"IsTimerDialogDisplayed(timerdialog) boolean", "IsTriggerEnabled(trigger) boolean",
			"ItemPoolAddItemType(itempool,integer,real) nothing",
			"LeaderboardAddItem(leaderboard,string,integer,player) nothing",
			"LeaderboardGetItemCount(leaderboard) integer",
			"LoadDefeatConditionHandle(hashtable,integer,integer) defeatcondition",
			"LoadDestructableHandle(hashtable,integer,integer) destructable",
			"LoadDialogHandle(hashtable,integer,integer) dialog", "LoadEffectHandle(hashtable,integer,integer) effect",
			"LoadFogModifierHandle(hashtable,integer,integer) fogmodifier",
			"LoadForceHandle(hashtable,integer,integer) force", "LoadGroupHandle(hashtable,integer,integer) group",
			"LoadImageHandle(hashtable,integer,integer) image", "LoadItemHandle(hashtable,integer,integer) item",
			"LoadItemPoolHandle(hashtable,integer,integer) itempool",
			"LoadLeaderboardHandle(hashtable,integer,integer) leaderboard",
			"LoadLightningHandle(hashtable,integer,integer) lightning",
			"LoadLocationHandle(hashtable,integer,integer) location",
			"LoadMultiboardHandle(hashtable,integer,integer) multiboard",
			"LoadMultiboardItemHandle(hashtable,integer,integer) multiboarditem",
			"LoadQuestHandle(hashtable,integer,integer) quest", "LoadRectHandle(hashtable,integer,integer) rect",
			"LoadRegionHandle(hashtable,integer,integer) region", "LoadTextTagHandle(hashtable,integer,integer) texttag",
			"LoadTimerDialogHandle(hashtable,integer,integer) timerdialog",
			"LoadTimerHandle(hashtable,integer,integer) timer", "LoadTriggerHandle(hashtable,integer,integer) trigger",
			"LoadUnitHandle(hashtable,integer,integer) unit", "LoadUnitPoolHandle(hashtable,integer,integer) unitpool",
			"Location(real,real) location", "MoveLocation(location,real,real) nothing",
			"MultiboardGetItem(multiboard,integer,integer) multiboarditem", "MultiboardGetRowCount(multiboard) integer",
			"MultiboardReleaseItem(multiboarditem) nothing", "MultiboardSetItemWidth(multiboarditem,real) nothing",
			"MultiboardSetRowCount(multiboard,integer) nothing", "QuestSetCompleted(quest,boolean) nothing",
			"Rect(real,real,real,real) rect", "RegionAddCell(region,real,real) nothing",
			"RemoveDestructable(destructable) nothing", "RemoveItem(item) nothing", "RemoveLocation(location) nothing",
			"RemoveRect(rect) nothing", "RemoveRegion(region) nothing",
			"RemoveSavedHandle(hashtable,integer,integer) nothing", "RemoveUnit(unit) nothing",
			"SaveDefeatConditionHandle(hashtable,integer,integer,defeatcondition) boolean",
			"SaveDestructableHandle(hashtable,integer,integer,destructable) boolean",
			"SaveDialogHandle(hashtable,integer,integer,dialog) boolean",
			"SaveEffectHandle(hashtable,integer,integer,effect) boolean",
			"SaveFogModifierHandle(hashtable,integer,integer,fogmodifier) boolean",
			"SaveForceHandle(hashtable,integer,integer,force) boolean",
			"SaveGroupHandle(hashtable,integer,integer,group) boolean",
			"SaveImageHandle(hashtable,integer,integer,image) boolean",
			"SaveItemHandle(hashtable,integer,integer,item) boolean",
			"SaveItemPoolHandle(hashtable,integer,integer,itempool) boolean",
			"SaveLeaderboardHandle(hashtable,integer,integer,leaderboard) boolean",
			"SaveLightningHandle(hashtable,integer,integer,lightning) boolean",
			"SaveLocationHandle(hashtable,integer,integer,location) boolean",
			"SaveMultiboardHandle(hashtable,integer,integer,multiboard) boolean",
			"SaveMultiboardItemHandle(hashtable,integer,integer,multiboarditem) boolean",
			"SaveQuestHandle(hashtable,integer,integer,quest) boolean",
			"SaveRectHandle(hashtable,integer,integer,rect) boolean",
			"SaveRegionHandle(hashtable,integer,integer,region) boolean",
			"SaveTextTagHandle(hashtable,integer,integer,texttag) boolean",
			"SaveTimerDialogHandle(hashtable,integer,integer,timerdialog) boolean",
			"SaveTimerHandle(hashtable,integer,integer,timer) boolean",
			"SaveTriggerHandle(hashtable,integer,integer,trigger) boolean",
			"SaveUnitHandle(hashtable,integer,integer,unit) boolean",
			"SaveUnitPoolHandle(hashtable,integer,integer,unitpool) boolean",
			"SetDestructableLife(destructable,real) nothing", "SetImagePosition(image,real,real,real) nothing",
			"SetItemUserData(item,integer) nothing", "SetLightningColor(lightning,real,real,real,real) boolean",
			"SetRect(rect,real,real,real,real) nothing", "SetTextTagText(texttag,string,real) nothing",
			"SetUnitUserData(unit,integer) nothing", "TimerDialogDisplay(timerdialog,boolean) nothing",
			"TimerGetTimeout(timer) real", "TimerStart(timer,real,boolean,code) nothing",
			"TriggerRegisterTimerEvent(trigger,real,boolean) event", "TriggerSleepAction(real) nothing",
			"UnitPoolAddUnitType(unitpool,integer,real) nothing" };

	static String declarations() {
		final StringBuilder text = new StringBuilder();
		for (final String type : new String[] { "destructable extends widget", "event", "triggeraction", "hashtable",
				"fogstate", "group", "force", "rect", "region", "location", "quest", "defeatcondition", "unitpool", "itempool", "fogmodifier", "effect",
				"lightning", "texttag", "image", "multiboard", "multiboarditem", "leaderboard", "timerdialog", "dialog",
				"triggercondition", "boolexpr", "conditionfunc extends boolexpr", "button", "questitem", "sound",
				"trackable", "ubersplat", "weathereffect", "terraindeformation", "framehandle" }) {
			text.append("type ").append(type).append(type.contains(" ") ? "\n" : " extends agent\n");
		}
		for (final String entry : NATIVES) {
			final String inside = entry.substring(entry.indexOf('(') + 1, entry.indexOf(')'));
			text.append("native ").append(entry, 0, entry.indexOf('(')).append(" takes ");
			int number = 0;
			for (final String type : inside.isEmpty() ? new String[0] : inside.split(",")) {
				text.append(number == 0 ? "" : ", ").append(type).append(" p").append(number++);
			}
			text.append(number == 0 ? "nothing" : "").append(" returns ").append(entry.substring(entry.indexOf(')') + 2))
					.append('\n');
		}
		return text.toString();
	}

	/** What a script does with a handle of the kind, over several steps. */
	private static String uses(final String[] kind, final int number) {
		final String say = "call Say(\"" + kind[0] + " ";
		final String load = "Load" + kind[3] + "Handle(table, " + number + ", ";
		return String.join("\n", "function Use" + number + " takes nothing returns nothing",
				"local " + kind[0] + " old = " + kind[1], "local " + kind[0] + " next", "local " + kind[0] + " third",
				"local integer id = GetHandleId(old)", "local string shown",
				"call Save" + kind[3] + "Handle(table, " + number + ", 0, old)", "call " + kind[2].replace("?", "old"),
				"set next = " + kind[1], "call TriggerSleepAction(0)",
				"set shown = " + kind[5].replace("?", "next"), "call " + kind[4].replace("?", "old"),
				"call " + kind[2].replace("?", "old"),
				say + "untouched \" + Truth(shown == " + kind[5].replace("?", "next") + "))", "set third = " + kind[1],
				say + "ids apart \" + Truth(GetHandleId(next) != GetHandleId(third)))",
				say + "id kept \" + Truth(GetHandleId(old) == id))",
				say + "loads another \" + Truth(" + load + "0) == next or " + load + "0) == third))",
				say + "loads \" + I2S(GetHandleId(" + load + "0))) + Truth(HaveSavedHandle(table, " + number + ", 0)))",
				"call TriggerSleepAction(0)", "call Save" + kind[3] + "Handle(table, " + number + ", 1, next)",
				"call RemoveSavedHandle(table, " + number + ", 0)",
				say + "still saved \" + Truth(HaveSavedHandle(table, " + number + ", 0)))",
				say + "loads the next \" + Truth(" + load + "1) == next))", "call TriggerSleepAction(0)",
				"call " + kind[4].replace("?", "next"),
				say + "shows \" + " + kind[5].replace("?", "next") + " + \" \" + " + kind[5].replace("?", "third") + " + \" \" + "
						+ kind[5].replace("?", "old") + ")",
				say + "ids \" + I2S(GetHandleId(next)) + \" \" + I2S(GetHandleId(third)))",
				"call " + kind[2].replace("?", "next"), "call " + kind[2].replace("?", "third"),
				"call FlushChildHashtable(table, " + number + ")", "set old = null", "set next = null", "set third = null",
				"endfunction", "");
	}

	/** What goes with its dialog, quest or trigger, and what no hashtable takes. */
	private static final String OWN = String.join("\n", "function Nothing takes nothing returns nothing", "endfunction",
			"function OwnButton takes nothing returns button", "local dialog owner = DialogCreate()",
			"local button made = DialogAddButton(owner, \"7\", 0)",
			"call SaveDialogHandle(table, -1, GetHandleId(made), owner)", "set owner = null", "return made",
			"endfunction", "function OwnQuestItem takes nothing returns questitem", "local quest owner = CreateQuest()",
			"local questitem made = QuestCreateItem(owner)",
			"call SaveQuestHandle(table, -1, GetHandleId(made), owner)", "set owner = null", "return made",
			"endfunction", "function OwnEvent takes nothing returns event", "local trigger owner = CreateTrigger()",
			"local event made = TriggerRegisterTimerEvent(owner, 70, false)",
			"call SaveTriggerHandle(table, -1, GetHandleId(made), owner)", "set owner = null", "return made",
			"endfunction",
			"function SaveWeatherHandle takes hashtable t, integer a, integer b, weathereffect w returns boolean",
			"set weathers[b] = w", "return true", "endfunction",
			"function LoadWeatherHandle takes hashtable t, integer a, integer b returns weathereffect",
			"return weathers[b]", "endfunction",
			"function SaveDeformationHandle takes hashtable t, integer a, integer b, terraindeformation d returns boolean",
			"set deformations[b] = d", "return true", "endfunction",
			"function LoadDeformationHandle takes hashtable t, integer a, integer b returns terraindeformation",
			"return deformations[b]", "endfunction", "");

	/** Every kind but frames, or frames alone: they need the interface of the game, and a save has none of them. */
	private static final class Uses extends ContinuedGame.Story {
		private final boolean lua;
		private final InterfaceStage frames;

		Uses(final boolean lua) {
			this(lua, null);
		}

		Uses(final boolean lua, final InterfaceStage frames) {
			this.lua = lua;
			this.frames = frames;
		}

		boolean has(final String[] kind) {
			return kind[0].equals("framehandle") == (this.frames != null);
		}

		@Override
		void placed(final ContinuedGame game) {
			if (this.frames != null) {
				TestObjects.set(game.viewer(), "gameUI", this.frames.root);
			}
		}

		@Override
		boolean inLua() {
			return this.lua;
		}

		@Override
		boolean hasScreen() {
			return this.frames == null;
		}

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER;
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\nclass=Permanent\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String script() {
			final StringBuilder text = new StringBuilder(declarations());
			text.append("globals\nhashtable table\nunit walker\nmultiboard board\ntimer clock\ntrigger host\nboolexpr counting\ninteger counter = 0\nrect place\n"
					+ "weathereffect array weathers\nterraindeformation array deformations\nendglobals\n" + OWN
					+ "function Count takes nothing returns boolean\nset counter = counter + 1\nreturn true\nendfunction\n"
					+ "function Counted takes nothing returns string\nset counter = 0\ncall TriggerEvaluate(host)\n"
					+ "call TriggerExecute(host)\nreturn I2S(counter)\nendfunction\n"
					+ "function Truth takes boolean b returns string\nif b then\nreturn \"true\"\nendif\nreturn \"false\"\nendfunction\n");
			for (int i = 0; i < KINDS.length; i++) {
				text.append(has(KINDS[i]) ? uses(KINDS[i], i)
						: "function Use" + i + " takes nothing returns nothing\nendfunction\n");
			}
			return text.append(String.join("\n", "function All takes nothing returns nothing", "local integer i = 0", "loop",
					"exitwhen i >= " + KINDS.length, "call ExecuteFunc(\"Use\" + I2S(i))", "set i = i + 1", "endloop",
					"endfunction", "function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"set table = InitHashtable()", "set walker = CreateUnit(Player(0), 'x001', 900, 900, 0)",
					"set board = CreateMultiboard()", "set place = Rect(1000, 1000, 1200, 1200)",
					// The first deformation is null to a script.
					"set deformations[9] = TerrainDeformCrater(900, 900, 300, 50, 100000, false)", "set host = CreateTrigger()",
					"set counting = Condition(function Count)", "set clock = CreateTimer()",
					"call TriggerRegisterTimerEvent(t, 0.1, false)", "call TriggerAddAction(t, function All)", "set t = null",
					"endfunction", "")).toString();
		}
	}

	private static final int END = 40;

	/** What the script says of each kind when the destroyed handle reaches nothing else. */
	private static final String[] EXPECTED = { "untouched true", "ids apart true", "id kept true",
			"loads another false", "still saved false", "loads the next true" };

	private static String wrong(final Uses story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(END);
		game.close();
		final Set<String> said = new HashSet<>();
		for (final String line : game.said) {
			said.add(line.substring(line.indexOf(' ') + 1));
		}
		final StringBuilder wrong = new StringBuilder();
		for (final String[] kind : KINDS) {
			for (final String expected : EXPECTED) {
				if (story.has(kind) && !said.contains(kind[0] + " " + expected)) {
					wrong.append("not ").append(kind[0]).append(' ').append(expected).append('\n');
				}
			}
		}
		return wrong.toString();
	}

	@Test
	void noOtherObjectIsReachedByADestroyedOne() throws IOException {
		assertEquals("", wrong(new Uses(false)));
	}

	@Test
	void noOtherObjectIsReachedByADestroyedOneInLua() throws IOException {
		assertEquals("", wrong(new Uses(true)));
	}

	@Test
	void noOtherFrameIsReachedByADestroyedOne() throws IOException {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1)) {
			assertEquals("", wrong(new Uses(false, stage)));
			assertEquals("", wrong(new Uses(true, stage)));
		}
	}

	@Test
	void aSaveBetweenChangesNothing() throws IOException {
		assertEquals("", ContinuedGame.differences(new Uses(false), 1, 20, 1, END));
		assertEquals("", ContinuedGame.differencesSavedAgain(new Uses(false), END, 2, 6, 11));
	}

	@Test
	void aSaveBetweenChangesNothingInLua() throws IOException {
		assertEquals("", ContinuedGame.differences(new Uses(true), 1, 20, 1, END));
		assertEquals("", ContinuedGame.differencesSavedAgain(new Uses(true), END, 2, 6, 11));
	}
}
