package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/** What a boolean expression still does once a script destroyed it, in JASS and in Lua. */
class DestroyedBoolExprTest {
	private static final String NATIVES = String.join("\n", "type group extends agent", "type region extends agent",
			"type rect extends agent", "type event extends agent", "type triggercondition extends agent",
			"type triggeraction extends handle", "type conditionfunc extends boolexpr", "type filterfunc extends boolexpr",
			"native ExecuteFunc takes string f returns nothing", "native Condition takes code c returns conditionfunc",
			"native Filter takes code c returns filterfunc", "native DestroyBoolExpr takes boolexpr e returns nothing",
			"native DestroyCondition takes conditionfunc e returns nothing",
			"native DestroyFilter takes filterfunc e returns nothing",
			"native And takes boolexpr a, boolexpr b returns boolexpr", "native Or takes boolexpr a, boolexpr b returns boolexpr",
			"native Not takes boolexpr a returns boolexpr",
			"native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition",
			"native TriggerEvaluate takes trigger t returns boolean", "native CreateGroup takes nothing returns group",
			"native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing",
			"native FirstOfGroup takes group g returns unit", "native GetFilterUnit takes nothing returns unit",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native KillUnit takes unit u returns nothing", "native CreateRegion takes nothing returns region",
			"native Rect takes real a, real b, real c, real d returns rect",
			"native RegionAddRect takes region r, rect a returns nothing",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native SetUnitX takes unit u, real x returns nothing", "");

	private static final String FUNCTIONS = String.join("\n", "globals", "integer asked = 0", "region area = null",
			"trigger array trig", "endglobals", "function Ask takes nothing returns boolean", "set asked = asked + 1",
			"return true", "endfunction", "function Other takes nothing returns boolean", "return true", "endfunction",
			"function Ran takes nothing returns nothing", "call Say(\"action ran\")", "endfunction",
			"function Evaluated takes boolexpr e returns nothing", "local trigger t = CreateTrigger()", "set asked = 0",
			"call TriggerAddCondition(t, e)", "if TriggerEvaluate(t) then", "call Say(\"yes, asked \" + I2S(asked))", "else",
			"call Say(\"no, asked \" + I2S(asked))", "endif", "endfunction",
			"function Enumerated takes boolexpr e returns nothing", "local group g = CreateGroup()", "set asked = 0",
			"call GroupEnumUnitsOfPlayer(g, Player(0), e)", "if FirstOfGroup(g) != null then",
			"call Say(\"found, asked \" + I2S(asked))", "else", "call Say(\"none, asked \" + I2S(asked))", "endif", "endfunction", "");

	/** What is done with the expression e before and after DESTROY. */
	private static final Map<String, String> CASES = new TreeMap<>();
	static {
		CASES.put("condition added before", "local trigger t = CreateTrigger()\ncall TriggerAddCondition(t, e)\nDESTROY\n"
				+ "if TriggerEvaluate(t) then\ncall Say(\"yes, asked \" + I2S(asked))\nelse\ncall Say(\"no, asked \" + I2S(asked))\nendif");
		CASES.put("condition added after", "DESTROY\ncall Evaluated(e)");
		CASES.put("group filter", "DESTROY\ncall Enumerated(e)");
		CASES.put("and made before", "set x = And(e, Condition(function Other))\nDESTROY\ncall Evaluated(x)\ncall Enumerated(x)");
		CASES.put("or made before", "set x = Or(e, Condition(function Other))\nDESTROY\ncall Evaluated(x)\ncall Enumerated(x)");
		CASES.put("not made before", "set x = Not(e)\nDESTROY\ncall Evaluated(x)\ncall Enumerated(x)");
		CASES.put("and made after", "DESTROY\nset x = And(e, Condition(function Other))\ncall Evaluated(x)\ncall Enumerated(x)");
		CASES.put("and made after, second", "DESTROY\nset x = And(Condition(function Other), e)\ncall Evaluated(x)");
		CASES.put("or made after", "DESTROY\nset x = Or(e, Condition(function Other))\ncall Evaluated(x)\ncall Enumerated(x)");
		CASES.put("or made after of two", "DESTROY\nset x = Or(e, e)\ncall Evaluated(x)");
		CASES.put("not made after", "DESTROY\nset x = Not(e)\ncall Evaluated(x)\ncall Enumerated(x)");
		CASES.put("made again", "DESTROY\nset x = MAKE(function Ask)\nif x == e then\ncall Say(\"the same\")\nendif\ncall Evaluated(x)");
		CASES.put("destroyed twice", "DESTROY\nDESTROY\nset x = MAKE(function Ask)\ncall Evaluated(x)");
		CASES.put("the and destroyed", "set x = And(e, Condition(function Other))\ncall DestroyBoolExpr(x)\ncall Evaluated(x)\ncall Evaluated(e)");
		CASES.put("the not destroyed", "set x = Not(e)\ncall DestroyBoolExpr(x)\ncall Evaluated(x)\ncall Evaluated(e)");
		CASES.put("death event filter, before", "set trig[1] = CreateTrigger()\n"
				+ "call TriggerRegisterPlayerUnitEvent(trig[1], Player(0), ConvertPlayerUnitEvent(20), e)\n"
				+ "call TriggerAddAction(trig[1], function Ran)\nDESTROY\ncall KillUnit(CreateUnit(Player(0), 'x001', 500, 500, 0))\n"
				+ "call Say(\"asked \" + I2S(asked))");
		CASES.put("death event filter, after", "DESTROY\nset trig[1] = CreateTrigger()\n"
				+ "call TriggerRegisterPlayerUnitEvent(trig[1], Player(0), ConvertPlayerUnitEvent(20), e)\n"
				+ "call TriggerAddAction(trig[1], function Ran)\ncall KillUnit(CreateUnit(Player(0), 'x001', 500, 500, 0))\n"
				+ "call Say(\"asked \" + I2S(asked))");
		CASES.put("region filter, before", "set trig[1] = CreateTrigger()\nset area = CreateRegion()\n"
				+ "call RegionAddRect(area, Rect(1000, 1000, 1500, 1500))\n"
				+ "call TriggerRegisterEnterRegion(trig[1], area, e)\ncall TriggerAddAction(trig[1], function Ran)\nDESTROY\n"
				+ "call CreateUnit(Player(0), 'x001', 1200, 1200, 0)\ncall Say(\"asked \" + I2S(asked))");
	}

	/** The uses of an expression after it was destroyed, which the two take differently. */
	private static final Set<String> ASKED_IN_JASS_ONLY = new HashSet<>(Arrays.asList("condition added after", "group filter",
			"and made after", "and made after, second", "or made after", "or made after of two", "not made after",
			"the and destroyed", "the not destroyed", "death event filter, after"));

	private static SameScriptBothWays.Told story(final String made, final String type, final String destroy, final String body,
			final boolean inLua) {
		return new SameScriptBothWays.Told(NATIVES + FUNCTIONS + "function Story takes nothing returns nothing\nlocal " + type
				+ " e = " + made + "(function Ask)\nlocal boolexpr x = null\n"
				+ body.replace("DESTROY", "call " + destroy + "(e)").replace("MAKE", made)
				+ "\nendfunction\nfunction main takes nothing returns nothing\n"
				+ "call CreateUnit(Player(0), 'x001', 300, 300, 0)\ncall ExecuteFunc(\"Story\")\ncall Say(\"goes on\")\nendfunction\n") {
			@Override
			boolean inLua() {
				return inLua;
			}
		};
	}

	private static List<String> said(final SameScriptBothWays.Told story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(3);
		game.close();
		final List<String> said = new ArrayList<>();
		for (final String line : game.said) {
			// Without the step: a unit made in a region enters it in the next one in JASS, in the same one in Lua.
			said.add(line.substring(line.indexOf(' ') + 1));
		}
		return said;
	}

	/**
	 * Neither side fails, and the script goes on after each use. JASS goes on asking a destroyed expression; Lua holds it
	 * as nothing, but what was made of it before keeps asking.
	 */
	@Test
	void whatIsLeftOfADestroyedExpression() throws IOException {
		for (final Map.Entry<String, String> one : CASES.entrySet()) {
			for (final String[] kind : new String[][] { { "Condition", "conditionfunc", "DestroyBoolExpr" },
					{ "Condition", "conditionfunc", "DestroyCondition" }, { "Filter", "filterfunc", "DestroyFilter" } }) {
				final List<String> jass = said(story(kind[0], kind[1], kind[2], one.getValue(), false));
				final List<String> lua = said(story(kind[0], kind[1], kind[2], one.getValue(), true));
				assertTrue(jass.contains("goes on") && lua.contains("goes on"), one.getKey());
				if (ASKED_IN_JASS_ONLY.contains(one.getKey())) {
					assertEquals(jass.size(), lua.size(), one.getKey());
					assertTrue(jass.toString().contains("asked 1"), one.getKey());
					assertTrue(lua.toString().contains("asked 0"), one.getKey());
				}
				else {
					assertEquals(jass, lua, one.getKey());
				}
			}
		}
	}

	/** One condition made and destroyed for one trigger after another, as many maps do. */
	@Test
	void aConditionMadeAgainAfterItWasDestroyedIsThereAgain() throws IOException {
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(NATIVES + String.join("\n",
				"native TriggerSleepAction takes real r returns nothing", "globals", "integer asked = 0",
				"conditionfunc last = null", "endglobals", "function Ask takes nothing returns boolean", "set asked = asked + 1",
				"return true", "endfunction", "function Make takes nothing returns trigger", "local trigger t = CreateTrigger()",
				"local conditionfunc c = Condition(function Ask)", "if c == last then", "call Say(\"the same\")", "endif",
				"call TriggerAddCondition(t, c)", "if TriggerEvaluate(t) then", "call Say(\"yes \" + I2S(asked))", "endif",
				"call DestroyBoolExpr(c)", "set last = c", "return t", "endfunction", "function Story takes nothing returns nothing",
				"local integer i = 0", "loop", "exitwhen i == 6", "set i = i + 1", "call Make()", "if i > 2 then",
				"call TriggerSleepAction(0.05)", "endif", "endloop", "endfunction", "function main takes nothing returns nothing",
				"call ExecuteFunc(\"Story\")", "endfunction", "")), 8, 1, 2);
	}
}
