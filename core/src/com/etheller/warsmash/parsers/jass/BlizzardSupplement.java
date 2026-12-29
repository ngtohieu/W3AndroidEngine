package com.etheller.warsmash.parsers.jass;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The functions that newer game versions added to blizzard.j over natives the engine has: the scripts the editor writes
 * for a trigger call them. What the data's blizzard.j lacks is declared after the file, as with CommonSupplement; a
 * function over something that the data's common.j has neither itself nor from there is left out.
 */
public final class BlizzardSupplement {
	private static final String[] GLOBALS = {
		"constant integer bj_MOUSEEVENTTYPE_DOWN = 0",
		"constant integer bj_MOUSEEVENTTYPE_UP = 1",
		"constant integer bj_MOUSEEVENTTYPE_MOVE = 2",
		"minimapicon bj_lastCreatedMinimapIcon = null",
		"commandbuttoneffect bj_lastCreatedCommandButtonEffect = null",
	};

	/** In the order they are declared: a function only calls ones above it. */
	private static final String[] FUNCTIONS = {
		"function TriggerRegisterPlayerMouseEventBJ takes trigger trig, player whichPlayer, integer meType returns event\n"
				+ "if meType == bj_MOUSEEVENTTYPE_DOWN then\n"
				+ "return TriggerRegisterPlayerEvent(trig, whichPlayer, EVENT_PLAYER_MOUSE_DOWN)\n"
				+ "elseif meType == bj_MOUSEEVENTTYPE_UP then\n"
				+ "return TriggerRegisterPlayerEvent(trig, whichPlayer, EVENT_PLAYER_MOUSE_UP)\n"
				+ "elseif meType == bj_MOUSEEVENTTYPE_MOVE then\n"
				+ "return TriggerRegisterPlayerEvent(trig, whichPlayer, EVENT_PLAYER_MOUSE_MOVE)\n"
				+ "endif\n"
				+ "return null\n",
		"function SetPlayerHandicapReviveTimeBJ takes player whichPlayer, real handicapPercent returns nothing\n"
				+ "call SetPlayerHandicapReviveTime(whichPlayer, handicapPercent * 0.01)\n",
		"function GetPlayerHandicapReviveTimeBJ takes player whichPlayer returns real\n"
				+ "return GetPlayerHandicapReviveTime(whichPlayer) * 100\n",
		"function SetPlayerHandicapDamageBJ takes player whichPlayer, real handicapPercent returns nothing\n"
				+ "call SetPlayerHandicapDamage(whichPlayer, handicapPercent * 0.01)\n",
		"function GetPlayerHandicapDamageBJ takes player whichPlayer returns real\n"
				+ "return GetPlayerHandicapDamage(whichPlayer) * 100\n",
		"function GetLastCreatedMinimapIcon takes nothing returns minimapicon\n"
				+ "return bj_lastCreatedMinimapIcon\n",
		"function CreateMinimapIconOnUnitBJ takes unit whichUnit, integer red, integer green, integer blue, string pingPath, fogstate fogVisibility returns minimapicon\n"
				+ "set bj_lastCreatedMinimapIcon = CreateMinimapIconOnUnit(whichUnit, red, green, blue, pingPath, fogVisibility)\n"
				+ "return bj_lastCreatedMinimapIcon\n",
		"function CreateMinimapIconAtLocBJ takes location where, integer red, integer green, integer blue, string pingPath, fogstate fogVisibility returns minimapicon\n"
				+ "set bj_lastCreatedMinimapIcon = CreateMinimapIconAtLoc(where, red, green, blue, pingPath, fogVisibility)\n"
				+ "return bj_lastCreatedMinimapIcon\n",
		"function CreateMinimapIconBJ takes real x, real y, integer red, integer green, integer blue, string pingPath, fogstate fogVisibility returns minimapicon\n"
				+ "set bj_lastCreatedMinimapIcon = CreateMinimapIcon(x, y, red, green, blue, pingPath, fogVisibility)\n"
				+ "return bj_lastCreatedMinimapIcon\n",
		"function GetLastCreatedCommandButtonEffectBJ takes nothing returns commandbuttoneffect\n"
				+ "return bj_lastCreatedCommandButtonEffect\n",
		"function CreateCommandButtonEffectBJ takes integer abilityId, string order returns commandbuttoneffect\n"
				+ "set bj_lastCreatedCommandButtonEffect = CreateCommandButtonEffect(abilityId, order)\n"
				+ "return bj_lastCreatedCommandButtonEffect\n",
		"function CreateTrainCommandButtonEffectBJ takes integer unitId returns commandbuttoneffect\n"
				+ "set bj_lastCreatedCommandButtonEffect = CreateCommandButtonEffect('Aque', UnitId2String(unitId))\n"
				+ "return bj_lastCreatedCommandButtonEffect\n",
		"function CreateUpgradeCommandButtonEffectBJ takes integer techId returns commandbuttoneffect\n"
				+ "set bj_lastCreatedCommandButtonEffect = CreateUpgradeCommandButtonEffect(techId)\n"
				+ "return bj_lastCreatedCommandButtonEffect\n",
		"function CreateCommonCommandButtonEffectBJ takes string order returns commandbuttoneffect\n"
				+ "set bj_lastCreatedCommandButtonEffect = CreateCommandButtonEffect(0, order)\n"
				+ "return bj_lastCreatedCommandButtonEffect\n",
		"function CreateLearnCommandButtonEffectBJ takes integer abilityId returns commandbuttoneffect\n"
				+ "set bj_lastCreatedCommandButtonEffect = CreateLearnCommandButtonEffect(abilityId)\n"
				+ "return bj_lastCreatedCommandButtonEffect\n",
	};

	private static final Pattern DECLARED = Pattern.compile("(?m)^[ \\t]*(?:constant[ \\t]+)?(\\w+)[ \\t]+(\\w+)");

	/** The natives a function calls and the events it names. */
	private static final Pattern NEEDED = Pattern.compile("\\b(?:([A-Z]\\w*)\\(|(EVENT_\\w+))");

	private BlizzardSupplement() {
	}

	/** The names of every function the list declares. */
	public static Set<String> names() {
		final Set<String> names = new LinkedHashSet<>();
		for (final String function : FUNCTIONS) {
			names.add(nameIn(function));
		}
		return names;
	}

	/**
	 * @param commonJ the text of the game data's common.j
	 * @param blizzardJ the text of the game data's blizzard.j
	 * @return JASS source that declares the listed functions the file does not and their variables, or an empty string
	 */
	public static String missingFrom(final String commonJ, final String blizzardJ) {
		final Set<String> declared = declaredIn(CommonSupplement.withoutComments(blizzardJ));
		if (declared.containsAll(names())) {
			return "";
		}
		final Set<String> common = declaredIn(CommonSupplement.withoutComments(commonJ));
		common.addAll(declaredIn(CommonSupplement.missingFrom(commonJ)));
		final StringBuilder variables = new StringBuilder();
		for (final String variable : GLOBALS) {
			if (!declared.contains(nameIn(variable))) {
				variables.append(variable).append('\n');
			}
		}
		final StringBuilder source = new StringBuilder();
		if (variables.length() > 0) {
			source.append("globals\n").append(variables).append("endglobals\n");
		}
		for (final String function : FUNCTIONS) {
			if (!declared.contains(nameIn(function)) && common.containsAll(neededBy(function))) {
				source.append(function).append("endfunction\n");
			}
		}
		return source.toString();
	}

	/** The names a script declares; that of a constant or a variable stands after its type. */
	private static Set<String> declaredIn(final String script) {
		final Set<String> declared = new HashSet<>();
		final Matcher matcher = DECLARED.matcher(script);
		while (matcher.find()) {
			declared.add(matcher.group(2));
		}
		return declared;
	}

	private static Set<String> neededBy(final String function) {
		final Set<String> needed = new HashSet<>();
		final Matcher matcher = NEEDED.matcher(function);
		while (matcher.find()) {
			needed.add(matcher.group(1) == null ? matcher.group(2) : matcher.group(1));
		}
		return needed;
	}

	private static String nameIn(final String declaration) {
		final Matcher matcher = DECLARED.matcher(declaration);
		matcher.find();
		return matcher.group(2);
	}
}
