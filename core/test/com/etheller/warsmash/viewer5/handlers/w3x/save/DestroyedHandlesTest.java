package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/**
 * A handle a script destroyed and goes on using is as good as none: every native that takes one is called with a
 * destroyed handle and with null, and both games must go on the same.
 */
class DestroyedHandlesTest {
	/** How a handle of each kind that can be destroyed is made, and what destroys it. */
	private static final Map<String, String[]> KINDS = new LinkedHashMap<>();
	/** What stands for the other parameters of a native, by type. */
	private static final Map<String, String> OTHERS = new LinkedHashMap<>();

	static {
		KINDS.put("group", new String[] { "NewGroup()", "DestroyGroup" });
		KINDS.put("force", new String[] { "NewForce()", "DestroyForce" });
		KINDS.put("timer", new String[] { "NewTimer()", "DestroyTimer" });
		KINDS.put("trigger", new String[] { "NewTrigger()", "DestroyTrigger" });
		KINDS.put("rect", new String[] { "Rect(900, 900, 1500, 1500)", "RemoveRect" });
		KINDS.put("region", new String[] { "NewRegion()", "RemoveRegion" });
		KINDS.put("location", new String[] { "Location(1200, 1200)", "RemoveLocation" });
		KINDS.put("unitpool", new String[] { "NewUnitPool()", "DestroyUnitPool" });
		KINDS.put("itempool", new String[] { "NewItemPool()", "DestroyItemPool" });
		KINDS.put("fogmodifier", new String[] {
				"CreateFogModifierRadius(Player(0), ConvertFogState(4), 1200, 1200, 500, true, false)",
				"DestroyFogModifier" });
		KINDS.put("defeatcondition", new String[] { "CreateDefeatCondition()", "DestroyDefeatCondition" });
		KINDS.put("item", new String[] { "CreateItem('xi01', 1200, 1200)", "RemoveItem" });
		KINDS.put("destructable", new String[] { "CreateDestructable('xt01', 1400, 1400, 0, 1, 0)", "RemoveDestructable" });
		OTHERS.put("integer", "1");
		OTHERS.put("real", "1100");
		OTHERS.put("boolean", "true");
		OTHERS.put("string", "\"move\"");
		OTHERS.put("code", "function Nothing");
		OTHERS.put("unit", "walker");
		OTHERS.put("widget", "walker");
		OTHERS.put("item", "ring");
		OTHERS.put("player", "Player(0)");
		OTHERS.put("boolexpr", "null");
		OTHERS.put("triggercondition", "null");
		OTHERS.put("triggeraction", "null");
		OTHERS.put("hashtable", "table");
		OTHERS.put("limitop", "ConvertLimitOp(2)");
		OTHERS.put("gamestate", "ConvertIGameState(0)");
		OTHERS.put("playerstate", "ConvertPlayerState(1)");
		OTHERS.put("playerevent", "ConvertPlayerEvent(13)");
		OTHERS.put("playerunitevent", "ConvertPlayerUnitEvent(38)");
		OTHERS.put("unitevent", "ConvertUnitEvent(56)");
		OTHERS.put("unitstate", "ConvertUnitState(0)");
		OTHERS.put("gameevent", "ConvertGameEvent(2)");
		OTHERS.put("fogstate", "ConvertFogState(4)");
		OTHERS.put("alliancetype", "ConvertAllianceType(1)");
	}

	private static final String[] NATIVES = {
			"GroupAddUnit(group,unit) boolean", "GroupRemoveUnit(group,unit) boolean", "GroupClear(group) nothing",
			"BlzGroupAddGroupFast(group,group) integer", "BlzGroupRemoveGroupFast(group,group) integer",
			"BlzGroupGetSize(group) integer", "BlzGroupUnitAt(group,integer) unit",
			"GroupEnumUnitsOfType(group,string,boolexpr) nothing",
			"GroupEnumUnitsOfPlayer(group,player,boolexpr) nothing",
			"GroupEnumUnitsOfTypeCounted(group,string,boolexpr,integer) nothing",
			"GroupEnumUnitsInRect(group,rect,boolexpr) nothing",
			"GroupEnumUnitsInRectCounted(group,rect,boolexpr,integer) nothing",
			"GroupEnumUnitsInRange(group,real,real,real,boolexpr) nothing",
			"GroupEnumUnitsInRangeOfLoc(group,location,real,boolexpr) nothing",
			"GroupEnumUnitsInRangeCounted(group,real,real,real,boolexpr,integer) nothing",
			"GroupEnumUnitsInRangeOfLocCounted(group,location,real,boolexpr,integer) nothing",
			"GroupEnumUnitsSelected(group,player,boolexpr) nothing", "GroupImmediateOrder(group,string) boolean",
			"GroupImmediateOrderById(group,integer) boolean", "GroupPointOrder(group,string,real,real) boolean",
			"GroupPointOrderLoc(group,string,location) boolean",
			"GroupPointOrderById(group,integer,real,real) boolean",
			"GroupPointOrderByIdLoc(group,integer,location) boolean",
			"GroupTargetOrder(group,string,widget) boolean", "GroupTargetOrderById(group,integer,widget) boolean",
			"ForGroup(group,code) nothing", "FirstOfGroup(group) unit", "DestroyGroup(group) nothing",
			"IsUnitInGroup(unit,group) boolean",
			"ForceAddPlayer(force,player) nothing", "ForceRemovePlayer(force,player) nothing",
			"BlzForceHasPlayer(force,player) boolean", "ForceClear(force) nothing",
			"ForceEnumPlayers(force,boolexpr) nothing", "ForceEnumPlayersCounted(force,boolexpr,integer) nothing",
			"ForceEnumAllies(force,player,boolexpr) nothing", "ForceEnumEnemies(force,player,boolexpr) nothing",
			"ForForce(force,code) nothing", "DestroyForce(force) nothing", "IsPlayerInForce(player,force) boolean",
			"IsUnitInForce(unit,force) boolean", "CripplePlayer(player,force,boolean) nothing",
			"Rect(real,real,real,real) rect", "RectFromLoc(location,location) rect", "RemoveRect(rect) nothing",
			"SetRect(rect,real,real,real,real) nothing", "SetRectFromLoc(rect,location,location) nothing",
			"MoveRectTo(rect,real,real) nothing", "MoveRectToLoc(rect,location) nothing",
			"GetRectCenterX(rect) real", "GetRectCenterY(rect) real", "GetRectMinX(rect) real",
			"GetRectMinY(rect) real", "GetRectMaxX(rect) real", "GetRectMaxY(rect) real",
			"RemoveRegion(region) nothing", "RegionAddRect(region,rect) nothing",
			"RegionClearRect(region,rect) nothing", "RegionAddCell(region,real,real) nothing",
			"RegionAddCellAtLoc(region,location) nothing", "RegionClearCell(region,real,real) nothing",
			"RegionClearCellAtLoc(region,location) nothing", "MoveLocation(location,real,real) nothing",
			"RemoveLocation(location) nothing", "GetLocationX(location) real", "GetLocationY(location) real",
			"IsUnitInRegion(region,unit) boolean", "IsPointInRegion(region,real,real) boolean",
			"IsLocationInRegion(region,location) boolean", "DestroyTimer(timer) nothing",
			"TimerStart(timer,real,boolean,code) nothing", "TimerGetElapsed(timer) real",
			"TimerGetRemaining(timer) real", "TimerGetTimeout(timer) real", "PauseTimer(timer) nothing",
			"ResumeTimer(timer) nothing", "DestroyTrigger(trigger) nothing", "ResetTrigger(trigger) nothing",
			"EnableTrigger(trigger) nothing", "DisableTrigger(trigger) nothing", "IsTriggerEnabled(trigger) boolean",
			"TriggerWaitOnSleeps(trigger,boolean) nothing", "IsTriggerWaitOnSleeps(trigger) boolean",
			"GetTriggerEvalCount(trigger) integer", "GetTriggerExecCount(trigger) integer",
			"TriggerRegisterVariableEvent(trigger,string,limitop,real) event",
			"TriggerRegisterTimerEvent(trigger,real,boolean) event",
			"TriggerRegisterTimerExpireEvent(trigger,timer) event",
			"TriggerRegisterGameStateEvent(trigger,gamestate,limitop,real) event",
			"TriggerRegisterGameEvent(trigger,gameevent) event",
			"TriggerRegisterEnterRegion(trigger,region,boolexpr) event",
			"TriggerRegisterLeaveRegion(trigger,region,boolexpr) event",
			"TriggerRegisterPlayerEvent(trigger,player,playerevent) event",
			"TriggerRegisterPlayerUnitEvent(trigger,player,playerunitevent,boolexpr) event",
			"TriggerRegisterPlayerAllianceChange(trigger,player,alliancetype) event",
			"TriggerRegisterPlayerStateEvent(trigger,player,playerstate,limitop,real) event",
			"TriggerRegisterPlayerChatEvent(trigger,player,string,boolean) event",
			"TriggerRegisterDeathEvent(trigger,widget) event",
			"TriggerRegisterUnitStateEvent(trigger,unit,unitstate,limitop,real) event",
			"TriggerRegisterUnitEvent(trigger,unit,unitevent) event",
			"TriggerRegisterFilterUnitEvent(trigger,unit,unitevent,boolexpr) event",
			"TriggerRegisterUnitInRange(trigger,unit,real,boolexpr) event",
			"TriggerAddCondition(trigger,boolexpr) triggercondition",
			"TriggerRemoveCondition(trigger,triggercondition) nothing", "TriggerClearConditions(trigger) nothing",
			"TriggerAddAction(trigger,code) triggeraction", "TriggerRemoveAction(trigger,triggeraction) nothing",
			"TriggerClearActions(trigger) nothing", "TriggerEvaluate(trigger) boolean",
			"TriggerExecute(trigger) nothing", "TriggerExecuteWait(trigger) nothing",
			"CreateUnitAtLoc(player,integer,location,real) unit",
			"CreateUnitAtLocByName(player,string,location,real) unit",
			"SetUnitPositionLoc(unit,location) nothing", "SetUnitFacing(unit,real) nothing",
			"IsUnitInRangeLoc(unit,location,real) boolean", "IssuePointOrderLoc(unit,string,location) boolean",
			"IssuePointOrderByIdLoc(unit,integer,location) boolean",
			"UnitUseItemPointLoc(unit,item,location) boolean", "SetBlightLoc(player,location,real,boolean) nothing",
			"SetBlightRect(player,rect,boolean) nothing",
			"IsLocationVisibleToPlayer(location,player) boolean",
			"IsLocationFoggedToPlayer(location,player) boolean",
			"IsLocationMaskedToPlayer(location,player) boolean",
			"SetFogStateRect(player,fogstate,rect,boolean) nothing",
			"SetFogStateRadiusLoc(player,fogstate,location,real,boolean) nothing",
			"CreateFogModifierRect(player,fogstate,rect,boolean,boolean) fogmodifier",
			"CreateFogModifierRadiusLoc(player,fogstate,location,real,boolean,boolean) fogmodifier",
			"DestroyFogModifier(fogmodifier) nothing", "FogModifierStart(fogmodifier) nothing",
			"FogModifierStop(fogmodifier) nothing", "EnumItemsInRect(rect,boolexpr,code) nothing",
			"EnumDestructablesInRect(rect,boolexpr,code) nothing", "GetUnitLoc(unit) location",
			"UnitPoolAddUnitType(unitpool,integer,real) nothing", "UnitPoolRemoveUnitType(unitpool,integer) nothing",
			"PlaceRandomUnit(unitpool,player,real,real,real) unit", "DestroyUnitPool(unitpool) nothing",
			"ItemPoolAddItemType(itempool,integer,real) nothing", "ItemPoolRemoveItemType(itempool,integer) nothing",
			"PlaceRandomItem(itempool,real,real) item", "DestroyItemPool(itempool) nothing",
			"DestroyQuest(quest) nothing", "QuestSetTitle(quest,string) nothing",
			"QuestSetDescription(quest,string) nothing", "QuestSetIconPath(quest,string) nothing",
			"QuestSetRequired(quest,boolean) nothing", "QuestSetCompleted(quest,boolean) nothing",
			"QuestSetDiscovered(quest,boolean) nothing", "QuestSetFailed(quest,boolean) nothing",
			"QuestSetEnabled(quest,boolean) nothing", "IsQuestRequired(quest) boolean",
			"IsQuestCompleted(quest) boolean", "IsQuestDiscovered(quest) boolean", "IsQuestFailed(quest) boolean",
			"IsQuestEnabled(quest) boolean", "QuestCreateItem(quest) questitem",
			"DestroyDefeatCondition(defeatcondition) nothing",
			"DefeatConditionSetDescription(defeatcondition,string) nothing",
			"DestroyEffect(effect) nothing", "SaveEffectHandle(hashtable,integer,integer,effect) boolean",
			"RemoveItem(item) nothing", "GetItemTypeId(item) integer", "GetItemX(item) real", "GetItemY(item) real",
			"SetItemPosition(item,real,real) nothing", "SetItemDropOnDeath(item,boolean) nothing",
			"SetItemDroppable(item,boolean) nothing", "SetItemPawnable(item,boolean) nothing",
			"SetItemPlayer(item,player,boolean) nothing", "SetItemInvulnerable(item,boolean) nothing",
			"IsItemInvulnerable(item) boolean", "SetItemVisible(item,boolean) nothing", "IsItemVisible(item) boolean",
			"IsItemOwned(item) boolean", "IsItemPowerup(item) boolean", "IsItemSellable(item) boolean",
			"IsItemPawnable(item) boolean", "SetItemDropID(item,integer) nothing",
			"GetItemName(item) string", "GetItemCharges(item) integer", "SetItemCharges(item,integer) nothing",
			"GetItemUserData(item) integer", "SetItemUserData(item,integer) nothing", "GetItemLevel(item) integer",
			"GetItemPlayer(item) player", "UnitAddItem(unit,item) boolean", "UnitRemoveItem(unit,item) nothing",
			"UnitHasItem(unit,item) boolean", "UnitDropItemPoint(unit,item,real,real) boolean",
			"UnitDropItemSlot(unit,item,integer) boolean", "UnitDropItemTarget(unit,item,widget) boolean",
			"UnitUseItem(unit,item) boolean", "UnitUseItemPoint(unit,item,real,real) boolean",
			"UnitUseItemTarget(unit,item,widget) boolean", "BlzSetItemName(item,string) nothing", "BlzGetItemDescription(item) string",
			"BlzGetItemTooltip(item) string", "BlzGetItemExtendedTooltip(item) string",
			"BlzGetItemIconPath(item) string", "BlzGetItemAbility(item,integer) ability",
			"BlzGetItemAbilityByIndex(item,integer) ability", "BlzItemAddAbility(item,integer) boolean",
			"BlzItemRemoveAbility(item,integer) boolean", "BlzSetItemSkin(item,integer) nothing",
			"BlzGetItemSkin(item) integer", "SaveItemHandle(hashtable,integer,integer,item) boolean",
			"RemoveDestructable(destructable) nothing", "KillDestructable(destructable) nothing",
			"SetDestructableInvulnerable(destructable,boolean) nothing",
			"IsDestructableInvulnerable(destructable) boolean", "GetDestructableTypeId(destructable) integer",
			"GetDestructableX(destructable) real", "GetDestructableY(destructable) real",
			"SetDestructableLife(destructable,real) nothing", "GetDestructableLife(destructable) real",
			"SetDestructableMaxLife(destructable,real) nothing", "GetDestructableMaxLife(destructable) real",
			"DestructableRestoreLife(destructable,real,boolean) nothing",
			"QueueDestructableAnimation(destructable,string) nothing",
			"SetDestructableAnimation(destructable,string) nothing",
			"SetDestructableAnimationSpeed(destructable,real) nothing",
			"ShowDestructable(destructable,boolean) nothing",
			"GetDestructableOccluderHeight(destructable) real",
			"SetDestructableOccluderHeight(destructable,real) nothing",
			"GetDestructableName(destructable) string",
			"SaveDestructableHandle(hashtable,integer,integer,destructable) boolean",
			"SaveGroupHandle(hashtable,integer,integer,group) boolean",
			"SaveForceHandle(hashtable,integer,integer,force) boolean",
			"SaveTimerHandle(hashtable,integer,integer,timer) boolean",
			"SaveTriggerHandle(hashtable,integer,integer,trigger) boolean",
			"SaveRectHandle(hashtable,integer,integer,rect) boolean",
			"SaveRegionHandle(hashtable,integer,integer,region) boolean",
			"SaveLocationHandle(hashtable,integer,integer,location) boolean",
			"SaveUnitPoolHandle(hashtable,integer,integer,unitpool) boolean",
			"SaveItemPoolHandle(hashtable,integer,integer,itempool) boolean",
			"SaveQuestHandle(hashtable,integer,integer,quest) boolean",
			"SaveFogModifierHandle(hashtable,integer,integer,fogmodifier) boolean",
			"SaveDefeatConditionHandle(hashtable,integer,integer,defeatcondition) boolean",
	};

	/** Natives the scripts need besides. */
	private static final String[] MORE = { "CreateGroup() group", "CreateForce() force", "CreateTimer() timer",
			"CreateRegion() region", "Location(real,real) location", "CreateUnitPool() unitpool",
			"CreateItemPool() itempool", "CreateQuest() quest", "CreateDefeatCondition() defeatcondition",
			"AddSpecialEffect(string,real,real) effect",
			"CreateDestructable(integer,real,real,real,real,integer) destructable",
			"CreateFogModifierRadius(player,fogstate,real,real,real,boolean,boolean) fogmodifier",
			"InitHashtable() hashtable", "ConvertLimitOp(integer) limitop", "ConvertIGameState(integer) igamestate",
			"ConvertPlayerState(integer) playerstate", "ConvertPlayerEvent(integer) playerevent",
			"ConvertUnitEvent(integer) unitevent", "ConvertUnitState(integer) unitstate",
			"ConvertGameEvent(integer) gameevent", "ConvertFogState(integer) fogstate",
			"ConvertAllianceType(integer) alliancetype", "CreateUnit(player,integer,real,real,real) unit",
			"CreateItem(integer,real,real) item", "ExecuteFunc(string) nothing",
			"TriggerSleepAction(real) nothing" };

	/** What the script of every such game declares itself. */
	private static final Set<String> DECLARED = new HashSet<>(Arrays.asList("TriggerRegisterPlayerUnitEvent",
			"TriggerAddAction", "CreateTrigger"));

	private static String declarations() {
		final StringBuilder text = new StringBuilder();
		for (final String type : new String[] { "group", "force", "rect", "region", "location", "unitpool",
				"itempool", "fogmodifier", "quest", "defeatcondition", "effect", "hashtable", "event", "triggeraction",
				"triggercondition" }) {
			text.append("type ").append(type).append(" extends agent\n");
		}
		for (final String type : new String[] { "questitem", "limitop", "gamestate", "playerstate", "playerevent",
				"unitevent", "unitstate", "gameevent", "fogstate", "alliancetype" }) {
			text.append("type ").append(type).append(" extends handle\n");
		}
		text.append("type igamestate extends gamestate\n");
		for (final String[] list : new String[][] { MORE, NATIVES }) {
			for (final String entry : list) {
				if (DECLARED.contains(nameOf(entry))) {
					continue;
				}
				final String[] parameters = parametersOf(entry);
				text.append("native ").append(nameOf(entry)).append(" takes ");
				for (int i = 0; i < parameters.length; i++) {
					text.append(i == 0 ? "" : ", ").append(parameters[i]).append(" p").append(i);
				}
				text.append(parameters.length == 0 ? "nothing" : "").append(" returns ").append(resultOf(entry))
						.append('\n');
			}
		}
		return text.toString();
	}

	private static String nameOf(final String entry) {
		return entry.substring(0, entry.indexOf('('));
	}

	private static String[] parametersOf(final String entry) {
		final String inside = entry.substring(entry.indexOf('(') + 1, entry.indexOf(')'));
		return inside.isEmpty() ? new String[0] : inside.split(",");
	}

	private static String resultOf(final String entry) {
		return entry.substring(entry.indexOf(')') + 2);
	}

	/** One script function for each native and each place a destroyed handle can stand at. */
	private static List<String> calls(final Set<String> only) {
		final List<String> functions = new ArrayList<>();
		for (final String entry : NATIVES) {
			final String[] parameters = parametersOf(entry);
			for (int place = 0; place < parameters.length; place++) {
				final String kind = parameters[place];
				final String[] madeAndDestroyed = KINDS.get(kind);
				final String what = nameOf(entry) + " " + place;
				if ((madeAndDestroyed == null) || ((only != null) && !only.contains(what))) {
					continue;
				}
				final StringBuilder call = new StringBuilder(nameOf(entry)).append('(');
				for (int i = 0; i < parameters.length; i++) {
					final String[] another = KINDS.get(parameters[i]);
					call.append(i == 0 ? "" : ", ").append(i == place ? "given"
							: another != null ? "other_" + parameters[i] : OTHERS.get(parameters[i]));
				}
				call.append(')');
				final String result = resultOf(entry);
				final String said;
				switch (result) {
				case "nothing":
					said = "call " + call;
					break;
				case "integer":
					said = "call Say(\"" + what + " \" + I2S(" + call + "))";
					break;
				case "real":
					said = "call Say(\"" + what + " \" + R2S(" + call + "))";
					break;
				case "boolean":
					said = "if " + call + " then\ncall Say(\"" + what + " true\")\nelse\ncall Say(\"" + what
							+ " false\")\nendif";
					break;
				case "string":
					said = "call Say(\"" + what + " \" + " + call + ")";
					break;
				default:
					said = "set made = " + call + "\nif made == null then\ncall Say(\"" + what
							+ " null\")\nelse\ncall Say(\"" + what + " \" + I2S(GetHandleId(made)))\nendif";
					break;
				}
				functions.add("local " + kind + " old = " + madeAndDestroyed[0] + "\nlocal " + kind + " given = null\n"
						+ "local handle made\ncall " + madeAndDestroyed[1] + "(old)\ncall TriggerSleepAction(0)\n"
						+ "set either_" + kind + "[1] = old\nset given = either_" + kind + "[used]\n" + said
						+ "\nset either_" + kind + "[1] = null\nset made = null\nset given = null\nset old = null");
			}
		}
		return functions;
	}

	private static final class Calls extends ContinuedGame.Story {
		private final String script;

		Calls(final boolean destroyed, final Set<String> only) {
			final StringBuilder text = new StringBuilder(declarations());
			text.append("globals\nunit walker\nitem ring\nhashtable table\nreal watched = 0\ninteger ran = 0\ninteger used = ")
					.append(destroyed ? 1 : 0).append('\n');
			for (final String kind : KINDS.keySet()) {
				text.append(kind).append(" other_").append(kind).append('\n').append(kind).append(" array either_").append(kind)
						.append('\n');
			}
			text.append(String.join("\n", "endglobals", "function Nothing takes nothing returns nothing",
					"set ran = ran + 1", "endfunction", "function NewGroup takes nothing returns group",
					"local group g = CreateGroup()", "call GroupAddUnit(g, walker)", "return g", "endfunction",
					"function NewForce takes nothing returns force", "local force f = CreateForce()",
					"call ForceAddPlayer(f, Player(0))", "return f", "endfunction",
					"function NewTimer takes nothing returns timer", "local timer t = CreateTimer()",
					"call TimerStart(t, 3, true, function Nothing)", "return t", "endfunction",
					"function NewTrigger takes nothing returns trigger", "local trigger t = CreateTrigger()",
					"call TriggerAddAction(t, function Nothing)", "return t", "endfunction",
					"function NewRegion takes nothing returns region", "local region r = CreateRegion()",
					"call RegionAddCell(r, 1100, 1100)", "return r", "endfunction",
					"function NewUnitPool takes nothing returns unitpool", "local unitpool p = CreateUnitPool()",
					"call UnitPoolAddUnitType(p, 'x001', 1)", "return p", "endfunction",
					"function NewItemPool takes nothing returns itempool", "local itempool p = CreateItemPool()",
					"call ItemPoolAddItemType(p, 'xi01', 1)", "return p", "endfunction", ""));
			final List<String> functions = calls(only);
			for (int i = 0; i < functions.size(); i++) {
				text.append("function Call").append(i).append(" takes nothing returns nothing\n")
						.append(functions.get(i)).append("\nendfunction\n");
			}
			text.append("function All takes nothing returns nothing\nlocal integer i = 0\nloop\nexitwhen i >= ")
					.append(functions.size()).append("\ncall ExecuteFunc(\"Call\" + I2S(i))\n")
					.append("call TriggerSleepAction(0.05)\n")
					.append("set i = i + 1\nendloop\nset used = 0\ncall Say(\"all \" + I2S(ran))\nendfunction\n");
			text.append("function main takes nothing returns nothing\nlocal trigger t = CreateTrigger()\n")
					.append("set walker = CreateUnit(Player(0), 'x001', 1100, 1100, 0)\n")
					.append("set ring = CreateItem('xi01', 1300, 1100)\nset table = InitHashtable()\n");
			KINDS.forEach((kind, made) -> text.append("set other_").append(kind).append(" = ").append(made[0]).append('\n'));
			text.append("call TriggerRegisterTimerEvent(t, 0.1, false)\ncall TriggerAddAction(t, function All)\n")
					.append("endfunction\n");
			this.script = text.toString();
		}

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER;
		}

		@Override
		String items() {
			return String.join("\n", "[xi01]", "HP=75", "droppable=1", "class=Permanent", "Level=1", "uses=3", "HP=75", "sellable=1", "pawnable=1", "prio=1", "Name=Ring", "");
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
		}

		@Override
		String script() {
			return this.script;
		}
	}

	/** What the script said, the checksum's lines and the size of a save, after so many steps. */
	private static List<String> played(final boolean destroyed, final Set<String> only, final int steps)
			throws IOException {
		final ContinuedGame game = new ContinuedGame(new Calls(destroyed, only));
		game.playTo(steps);
		final List<String> left = new ArrayList<>(game.said);
		assertTrue(left.get(left.size() - 1).contains("all "), "the script has not come to its end");
		left.addAll(game.rows());
		left.add("bytes in a save: " + game.savedBytes());
		game.close();
		return left;
	}

	private static String difference(final Set<String> only, final int steps) throws IOException {
		final List<String> none = played(false, only, steps);
		final List<String> used = played(true, only, steps);
		return none.equals(used) ? "" : ContinuedGame.rowDifference(none, used);
	}

	@Test
	@NoSurvivedErrors.Expected("Natives that get a handle of another kind")
	void aDestroyedHandleIsAsGoodAsNone() throws IOException {
		if (difference(null, 3000).isEmpty()) {
			return;
		}
		final StringBuilder faults = new StringBuilder();
		for (final String entry : NATIVES) {
			final String[] parameters = parametersOf(entry);
			for (int place = 0; place < parameters.length; place++) {
				if (KINDS.containsKey(parameters[place])) {
					final String what = nameOf(entry) + " " + place;
					final String difference = difference(new HashSet<>(Arrays.asList(what)), 200);
					if (!difference.isEmpty()) {
						faults.append(what).append(": ").append(difference).append('\n');
					}
				}
			}
		}
		assertEquals("", faults.append("together").toString());
	}

	private static final class Script extends ContinuedGame.Story {
		private final String script;

		Script(final String... lines) {
			this.script = declarations() + "type texttag extends handle\nnative CreateTextTag takes nothing returns texttag\n"
					+ "native DestroyTextTag takes texttag t returns nothing\n"
					+ "native GetEnumUnit takes nothing returns unit\n"
					+ "native GetExpiredTimer takes nothing returns timer\n" + String.join("\n", lines) + "\n";
		}

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER;
		}

		@Override
		String script() {
			return this.script;
		}
	}

	/** What a script says in so many steps. */
	private static List<String> said(final Script script, final int steps) throws IOException {
		final ContinuedGame game = new ContinuedGame(script);
		game.playTo(steps);
		final List<String> said = new ArrayList<>();
		for (final String line : game.said) {
			said.add(line.substring(line.indexOf(' ') + 1));
		}
		game.close();
		return said;
	}

	@Test
	void aTextTagDestroyedTwiceDoesNotGiveTheIdOfTheNextOneAway() throws IOException {
		assertEquals(Arrays.asList("99", "99", "98"), said(new Script("function main takes nothing returns nothing",
				"local texttag old = CreateTextTag()", "local texttag next", "call Say(I2S(GetHandleId(old)))",
				"call DestroyTextTag(old)", "set next = CreateTextTag()", "call Say(I2S(GetHandleId(next)))",
				"call DestroyTextTag(old)", "call Say(I2S(GetHandleId(CreateTextTag())))", "endfunction"), 5));
	}

	@Test
	void aTimerDestroyedInItsOwnExpiryCannotBeStartedAgain() throws IOException {
		assertEquals(Arrays.asList("expired", "other", "expired after 0.000", "other"), said(new Script("globals",
				"timer own", "timer other", "endglobals", "function Again takes nothing returns nothing",
				"call Say(\"again\")", "endfunction", "function Other takes nothing returns nothing",
				"call Say(\"other\")", "endfunction", "function Expired takes nothing returns nothing",
				"local timer t = GetExpiredTimer()", "call Say(\"expired\")", "call DestroyTimer(t)",
				"call DestroyTimer(t)", "set other = CreateTimer()", "call TimerStart(t, 0.1, true, function Again)",
				"call TimerStart(other, 0.2, true, function Other)", "call PauseTimer(t)", "call ResumeTimer(t)",
				"set t = null", "endfunction", "function After takes nothing returns nothing",
				"call Say(\"expired after \" + R2S(TimerGetTimeout(own)))", "endfunction",
				"function main takes nothing returns nothing", "set own = CreateTimer()",
				"call TimerStart(own, 0.1, true, function Expired)",
				"call TimerStart(CreateTimer(), 0.4, false, function After)", "endfunction"), 11));
	}

	@Test
	void aTriggerDestroyedInItsOwnActionRunsToItsEndAndNeverAgain() throws IOException {
		assertEquals(Arrays.asList("action 1", "still 1", "second", "execute", "false"),
				said(new Script("globals", "trigger own", "integer runs = 0", "endglobals",
						"function Action takes nothing returns nothing", "set runs = runs + 1",
						"call Say(\"action \" + I2S(runs))", "call DestroyTrigger(own)", "call DestroyTrigger(own)",
						"call TriggerAddAction(own, function Action)", "call TriggerExecute(own)",
						"call TriggerRegisterTimerEvent(own, 0.1, true)", "call Say(\"still \" + I2S(runs))",
						"endfunction", "function Second takes nothing returns nothing", "call Say(\"second\")",
						"endfunction", "function main takes nothing returns nothing", "set own = CreateTrigger()",
						"call TriggerAddAction(own, function Action)", "call TriggerAddAction(own, function Second)",
						"call TriggerExecute(own)", "call Say(\"execute\")", "call TriggerExecute(own)",
						"if TriggerEvaluate(own) then", "call Say(\"true\")", "else", "call Say(\"false\")", "endif",
						"endfunction"), 20));
	}

	@Test
	void aGroupDestroyedInsideForGroupIsEmptyForWhatComesAfter() throws IOException {
		final List<String> said = said(new Script("globals", "group own", "integer walked = 0", "endglobals",
				"function Walk takes nothing returns nothing", "local group other", "set walked = walked + 1",
				"call DestroyGroup(own)", "set other = CreateGroup()", "call GroupAddUnit(own, GetEnumUnit())",
				"call Say(\"other \" + I2S(BlzGroupGetSize(other)) + \" own \" + I2S(BlzGroupGetSize(own)))",
				"endfunction", "function main takes nothing returns nothing", "set own = CreateGroup()",
				"call GroupAddUnit(own, CreateUnit(Player(0), 'x001', 1100, 1100, 0))",
				"call GroupAddUnit(own, CreateUnit(Player(0), 'x001', 1300, 1100, 0))",
				"call ForGroup(own, function Walk)", "call Say(\"walked \" + I2S(walked))",
				"call ForGroup(own, function Walk)", "call Say(\"walked \" + I2S(walked))", "endfunction"), 5);
		assertEquals("[other 0 own 0, other 0 own 0, walked 2, walked 2]", said.toString());
	}
}
