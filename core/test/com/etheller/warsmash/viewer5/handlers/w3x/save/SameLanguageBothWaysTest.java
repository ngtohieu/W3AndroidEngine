package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;

/** The language itself, each case in a thread of its own: what a script says is the same as JASS and written out as Lua. */
@NoSurvivedErrors.Expected("Cases that end their thread")
class SameLanguageBothWaysTest {
	private static final String NATIVES = String.join("\n", "type force extends agent", "type group extends agent",
			"type location extends agent", "type hashtable extends agent", "type playercolor extends handle",
			"type conditionfunc extends boolexpr", "type filterfunc extends boolexpr", "type effect extends agent",
			"type triggercondition extends handle", "type limitop extends handle", "type event extends agent",
			"native ExecuteFunc takes string name returns nothing",
			"native CreateGroup takes nothing returns group", "native Location takes real x, real y returns location",
			"native GetLocationX takes location l returns real",
			"native StringLength takes string s returns integer",
			"native SubString takes string s, integer a, integer b returns string",
			"native StringCase takes string s, boolean up returns string",
			"native StringHash takes string s returns integer", "native S2I takes string s returns integer",
			"native S2R takes string s returns real", "native R2I takes real r returns integer",
			"native I2R takes integer i returns real", "native R2SW takes real r, integer w, integer p returns string",
			"native ConvertPlayerColor takes integer i returns playercolor",
			"native Condition takes code c returns conditionfunc", "native Filter takes code c returns filterfunc",
			"native InitHashtable takes nothing returns hashtable",
			"native SaveStr takes hashtable t, integer a, integer b, string s returns boolean",
			"native SaveInteger takes hashtable t, integer a, integer b, integer s returns nothing",
			"native LoadInteger takes hashtable t, integer a, integer b returns integer",
			"native LoadStr takes hashtable t, integer a, integer b returns string",
			"native LoadUnitHandle takes hashtable t, integer a, integer b returns unit",
			"native GetUnitName takes unit u returns string",
			"native ConvertLimitOp takes integer i returns limitop",
			"native TriggerRegisterVariableEvent takes trigger t, string s, limitop o, real r returns event",
			"native GetUnitState2 takes unit u returns real", "");

	/** Each is the body of a function; "?" before an expression of a type says its value. */
	private static final String[] CASES = {
			// integers
			"int 2147483647 + 1", "int -2147483647 - 2", "int 2147483647 * 2147483647", "int 65536 * 65536",
			"int -2147483648", "int -(-2147483648)", "int -2147483648 / -1", "int 4294967295", "int 0xFFFFFFFF",
			"int 0XfF", "int $1f", "int 010", "int 7 / 2", "int -7 / 2", "int 7 / -2", "int 7 / 0", "int 0 / 0",
			"int 'A'", "int 'hfoo'", "int '\\\\'", "int '\\n'", "int -5 - -5", "int 2 + 3 * 4 - 10 / 3", "int -2 * -3",
			"int - - 5", "int +5", "int gi / gz", "int -gmin", "int gmin / -1", "int gmin / gm1", "int gmin * gm1",
			// reals
			"real 1 / 3.", "real 1.0 / 3", "real 1 / 0.0", "real 0.0 / 0.0", "real 1.5 / gz", "real .5 + 1",
			"real 16777217", "real 16777217 + 0.5", "real 2147483647 * 1.0", "real -0.0", "real -(1.0 - 1.0)",
			"real 0.1 + 0.2", "real 1000000.0 * 1000000.0", "real 0.000001 * 0.000001", "real 123456789.0",
			"real gr * 3", "real -gr", "real -gzr", "real gr - gr", "real gbig * gbig", "real -gbig * gbig",
			"real gbig * gbig - gbig * gbig", "real gtiny * gtiny", "real gi * gr / gi", "real 10000000000.0", "real gi",
			// between them
			"int R2I(1.9)", "int R2I(-1.9)", "int R2I(3000000000.0)", "int R2I(-3000000000.0)", "int R2I(gbig * gbig)",
			"real I2R(2147483647)", "real I2R(16777217)", "int R2I(I2R(16777217))", "int R2I(I2R(-2147483648))",
			// comparisons
			"bool 0.1 + 0.2 == 0.3", "bool 1.0 == 1.0009", "bool 1.0 == 1.002", "bool 1.0 != 1.0001", "bool 1 == 1.0",
			"bool 1 == 1.0005", "bool 16777217 == 16777216.0", "bool gb24 == gr24", "bool gb24 != gr24",
			"bool gb24 > gr24", "bool gb24 <= gr24", "bool gr24 < gb24", "bool gr24 >= gb24", "bool 1 < 1.0005",
			"bool gi == null", "bool gz == null", "bool gzr == null", "bool null == gz", "bool gbool == null",
			"bool gfalse == null", "bool gfalse != null", "bool gr != null", "bool gz != null", "bool 3 > 2 == true",
			"bool not gfalse == gfalse", "bool not (gi == gi)", "bool not gbool or gbool", "bool gbool and not gfalse",
			"bool gbool or Seen(1)", "bool gfalse and Seen(2)", "bool Seen(3) or gbool", "bool not not gbool",
			"bool gfalse and gfalse or gbool", "bool gbool or gfalse and gfalse", "bool gbool == gbool and gfalse",
			// text
			"text null", "text gs", "text gnull", "text gnull + gnull", "text gnull + \"a\"", "text \"a\" + null",
			"bool gnull == null", "bool gs == null", "bool gempty == null", "bool gempty == \"\"", "bool gnull == \"\"",
			"bool gnull == gempty", "bool gnull != gempty", "bool gnull + gnull == null", "bool gnull + gempty == null",
			"bool gs == \"text\"", "bool gs == \"TEXT\"", "text SubString(gs, 1, 3)", "text SubString(gs, -1, 3)",
			"text SubString(gs, 3, 1)", "text SubString(gs, 2, 99)", "text SubString(gs, 99, 100)", "text SubString(gs, 2, 2)",
			"text SubString(null, 0, 1)", "bool SubString(null, 0, 1) == null", "bool SubString(gs, 9, 10) == null",
			"bool SubString(gs, 9, 10) == \"\"", "bool SubString(gs, 0, 0) == null", "text SubString(\"\u00e4\u00f6\", 0, 1)",
			"int StringLength(SubString(\"\u00e4\u00f6\", 1, 3))",
			"text SubString(\"\u00e4\", 0, 1) + SubString(\"\u00e4\", 1, 2)", "int StringLength(\"\u00e4\u20ac\")",
			"int StringLength(null)", "int StringHash(null)", "int StringHash(\"\")", "int StringHash(gs)",
			"int StringHash(\"A/b\\\\C\")", "int StringHash(\"\u00e4\")", "text StringCase(\"aB\u00e4\", true)",
			"text StringCase(null, true)", "bool StringCase(null, true) == null", "int S2I(\" 12x\")", "int S2I(\"-\")",
			"int S2I(null)", "int S2I(\"99999999999\")", "int S2I(\"0x10\")", "real S2R(\"1.5e3\")", "real S2R(null)",
			"real S2R(\"-.5\")", "text I2S(-2147483648)", "text R2S(1.0 / 3.0)", "text R2SW(-1.5, 9, 2)", "text R2SW(gbig * gbig, 0, 0)",
			"text \"a\\\\b\\\"c\\'d\\te\"", "int StringLength(\"\\b\\f\\n\\r\")", "text glong",
			"int StringHash(glong)", "text SubString(glong, 1020, 1030)", "int StringLength(glong + glong)",
			"text LoadStr(gtable, 1, 1)", "bool LoadStr(gtable, 1, 1) == null", "bool SaveStr(gtable, 2, 2, null)",
			"bool LoadStr(gtable, 2, 2) == null", "bool GetUnitName(null) == null", "text GetUnitName(null)",
			// arrays
			"int ga[-1]", "int ga[0]", "int ga[8191]", "int ga[8192]", "int ga[32767]", "int ga[32768]", "int ga[2147483647]",
			"text gsa[5]", "bool gsa[5] == null", "bool gba[7]", "real gra[-7]", "bool gga[3] == null",
			// handles
			"bool gg == gg", "bool gg == gg2", "bool gg != null", "bool ggnull == null", "bool null == ggnull", "bool null == null",
			"bool Player(0) == Player(0)", "bool Player(0) == Player(1)", "bool Player(99) == null", "bool Player(-1) == null",
			"bool ConvertPlayerColor(0) == null", "bool ConvertPlayerColor(1) == null", "bool ConvertPlayerColor(0) != null",
			"bool null == ConvertPlayerColor(0)", "bool gcolor == gcolor0", "bool gcolor0 == gcolor", "bool ConvertPlayerColor(77) == null",
			"bool ConvertPlayerColor(3) == ConvertPlayerColor(3)", "bool Condition(null) == null", "bool Filter(null) == null",
			"bool Condition(function Yes) == null", "bool Condition(function Yes) == Condition(function Yes)",
			"int GetHandleId(null)", "int GetHandleId(gg) - GetHandleId(gg)", "int GetHandleId(ConvertPlayerColor(5))",
			"bool LoadUnitHandle(gtable, 9, 9) == null", "real GetLocationX(null)",
			// variables with no value
			"int gunset", "text gsunset", "bool ggunset == null", "bool gbunset", "real grunset", "int gunset2",
			"int NoReturn(1)", "int NoReturn(0)", "int Ends(0)", "text Ends2(0)", "int Deep(5000)" };

	private static final String GLOBALS = String.join("\n", "globals", "integer gi = 7", "integer gz = 0", "integer gm1 = -1",
			"integer gmin = -2147483648", "real gr = 2.5", "real gzr = 0", "real gbig = 100000000000000000000.0 * 1000000000.0",
			"real gtiny = 0.0000000000000000001", "integer gb24 = 16777217", "real gr24 = 16777216.0", "boolean gbool = true",
			"boolean gfalse = false", "string gs = \"text\"", "string gnull = null", "string gempty = \"\"", "string glong = \"\"",
			"integer array ga", "string array gsa", "boolean array gba", "real array gra", "group array gga", "group gg = null",
			"group gg2 = null", "group ggnull = null", "hashtable gtable = null", "playercolor gcolor = null", "playercolor gcolor0 = null",
			"integer gunset", "integer gunset2", "string gsunset", "group ggunset", "boolean gbunset", "real grunset", "real watched = 0",
			"real unwatched", "integer count = 0", "integer next = 1", "integer pairs = 2", "integer table = 3",
			"integer string_ = 4", "integer self", "integer nil = 0", "real end = 0", "integer first = S2I(\"5\")", "integer second = first + count",
			"endglobals", "");

	private static final String FUNCTIONS = String.join("\n", "function B2S takes boolean b returns string", "if b then",
			"return \"yes\"", "endif", "return \"no\"", "endfunction", "function Yes takes nothing returns boolean", "return true",
			"endfunction", "function Seen takes integer i returns boolean", "call Say(\"seen \" + I2S(i))", "return i == 3",
			"endfunction", "function NoReturn takes integer i returns integer", "if i == 1 then", "return 5", "endif",
			"endfunction", "function Ends takes integer i returns integer", "local integer x = 1 / i", "return 4", "endfunction",
			"function Ends2 takes integer i returns string", "return I2S(Ends(i))", "endfunction",
			"function SetUnset takes nothing returns nothing", "set gunset2 = 6", "endfunction",
			"function Raise takes nothing returns integer", "set count = count + 1", "return count", "endfunction",
			"function Three takes integer a, integer b, integer c returns integer", "return a * 100 + b * 10 + c", "endfunction",
			"function Half takes real r returns real", "return r / 2", "endfunction",
			"function until takes nothing returns nothing", "call Say(\"until\")", "endfunction",
			"function repeat takes integer do returns nothing", "local integer while = do", "loop", "exitwhen while == 0",
			"set while = while - 1", "endloop", "call Say(\"repeat \" + I2S(do))", "endfunction",
			"function select takes nothing returns nothing", "call Say(\"select\")", "endfunction",
			"function Changed takes nothing returns nothing", "call Say(\"changed \" + R2S(watched) + R2S(end) + I2S(count))", "endfunction",
			"function Deep takes integer i returns integer", "if i == 0 then", "return 1", "endif", "return Deep(i - 1) + 1",
			"endfunction", "");

	/** The bodies of functions, run one after the other. */
	private static final String[] BODIES = {
			// written outside an array
			"set ga[-1] = 5\nset ga[32768] = 6\nset ga[32767] = 7\nset ga[0] = 8\n"
					+ "call Say(I2S(ga[-1]) + I2S(ga[32768]) + I2S(ga[32767]) + I2S(ga[0]))",
			"set gsa[1] = \"a\"\nset gsa[1] = null\ncall Say(\"x\" + gsa[1])\nset gga[-3] = gg\nset gga[3] = gg\n"
					+ "call Say(B2S(gga[-3] == null) + B2S(gga[3] == gg))\nset gga[3] = null",
			"local integer array a\nset a[2] = 3\nset a[a[2]] = a[2] + a[1]\ncall Say(I2S(a[3]) + I2S(a[-5]))",
			// variables without a value, on every way to them
			"local integer i\nif gbool then\nset i = 1\nendif\ncall Say(I2S(i))",
			"local integer i\nif gfalse then\nset i = 1\nendif\ncall Say(I2S(i))",
			"local integer i\nif gfalse then\nset i = 1\nelse\nset i = 2\nendif\ncall Say(I2S(i))",
			"local integer i\nif gfalse then\nset i = 1\nelseif gfalse then\nset i = 2\nendif\ncall Say(I2S(i))",
			"local integer i\nloop\nset i = 1\nexitwhen true\nendloop\ncall Say(I2S(i))",
			"local integer i\nloop\nexitwhen true\nset i = 1\nendloop\ncall Say(I2S(i))",
			"local integer i\nlocal integer n = 0\nloop\nexitwhen n > 1\nif n == 1 then\ncall Say(I2S(i))\nendif\n"
					+ "set i = n\nset n = n + 1\nendloop\ncall Say(I2S(i))",
			"local integer i\nset i = i + 1\ncall Say(\"on\")", "local group g\nset g = gg\ncall Say(B2S(g == gg))",
			"local group g\ncall Say(\"before\")\nif g == null then\ncall Say(\"null\")\nendif\ncall Say(\"after\")",
			"local string s\nset s = s + \"a\"\ncall Say(s)", "local boolean b\nif b then\ncall Say(\"b\")\nendif\ncall Say(\"on\")",
			"local boolean b\nif gbool or b then\ncall Say(\"not read\")\nendif\nif gfalse or b then\nendif\ncall Say(\"on\")",
			"call SetUnset()\ncall Say(I2S(gunset2))\nset gunset2 = gunset2 + 1\ncall Say(I2S(gunset2))",
			"set ggunset = null\ncall Say(B2S(ggunset == null))\nset gsunset = null\ncall Say(gsunset)",
			"local integer i\nlocal integer j = 0\nloop\nloop\nexitwhen j > 3\nset j = j + 1\nset i = j\nendloop\n"
					+ "exitwhen j > 3\nendloop\ncall Say(I2S(i))",
			// a change in the middle of an expression
			"set count = 1\ncall Say(I2S(count + Raise() * 10 + count * 100))", "set count = 2\nset ga[count] = Raise()\n"
					+ "call Say(I2S(ga[2]) + \" \" + I2S(ga[3]))",
			"set count = 0\ncall Say(I2S(Three(Raise(), Raise(), Raise())))",
			// null, real parameters given integers
			"call Say(R2S(Half(7)))\ncall Say(R2S(Half(null)))\ncall Say(I2S(Three(null, 2, null)))",
			"local real r = 7\nset r = r / 2\ncall Say(R2S(r))\nset gra[1] = 7\ncall Say(R2S(gra[1] / 2))",
			// names that mean something in Lua
			"call repeat(3)\ncall ExecuteFunc(\"until\")\ncall ExecuteFunc(\"nobody\")\ncall ExecuteFunc(\"\")\ncall Say(\"on\")",
			"set next = 4\nset pairs = 5\nset table = 6\nset string_ = 7\nset self = 8\nset nil = 9\n"
					+ "call Say(I2S(next + pairs + table + string_ + self + nil))",
			"call select()\ncall ExecuteFunc(\"select\")", "call ExecuteFunc(null)\ncall Say(\"on\")",
			// the changes of variables
			"local trigger t = CreateTrigger()\ncall TriggerRegisterVariableEvent(t, \"watched\", ConvertLimitOp(4), 3)\n"
					+ "call TriggerRegisterVariableEvent(t, \"end\", ConvertLimitOp(4), 3)\n"
					+ "call TriggerRegisterVariableEvent(t, \"unwatched\", ConvertLimitOp(2), 0)\n"
					+ "call TriggerRegisterVariableEvent(t, \"ga\", ConvertLimitOp(2), 0)\n"
					+ "call TriggerRegisterVariableEvent(t, \"nothing\", ConvertLimitOp(2), 0)\n"
					+ "call TriggerRegisterVariableEvent(t, \"count\", ConvertLimitOp(2), 0)\n"
					+ "call TriggerAddAction(t, function Changed)\nset watched = 2\nset watched = 4\nset watched = 5\n"
					+ "set watched = 1\nset watched = 10\nset end = 9\nset unwatched = 0\nset unwatched = 1\n"
					+ "set unwatched = 0\nset count = 0\nset count = 1\nset ga[0] = 1\nset ga[0] = 0\ncall Say(R2S(watched))",
			"call Three(1, 2, 1 / gz)\ncall Say(\"not here\")", "local integer i = 0\nloop\nset i = i + 1\nexitwhen i == 20000\n"
					+ "endloop\ncall Say(I2S(i))",
			"call Say(I2S(StringLength(" + chain("\"a\"", 150) + ")))", "call Say(I2S(" + chain("gi", 150) + "))",
			"call Say(B2S(" + "not not not " + "gbool))", branches(80), manyLocals("integer", "1", 260),
			manyLocals("group", "gg", 130) };

	private static String chain(final String part, final int count) {
		return String.join(" + ", java.util.Collections.nCopies(count, part));
	}

	private static String branches(final int count) {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < count; i++) {
			text.append(i == 0 ? "if" : "elseif").append(" gi == ").append(100 - i).append(" then\ncall Say(\"").append(i)
					.append("\")\n");
		}
		return text.append("endif").toString();
	}

	private static String manyLocals(final String type, final String value, final int count) {
		final StringBuilder text = new StringBuilder();
		final StringBuilder rest = new StringBuilder();
		for (int i = 0; i < count; i++) {
			text.append("local ").append(type).append(" v").append(i).append(i % 2 == 0 ? " = " + value : "").append('\n');
			rest.append("set v").append(i).append(" = v").append(i - (i % 2)).append('\n');
		}
		return text.append(rest).append("if v").append(count - 1).append(" == v0 then\ncall Say(\"held\")\nendif").toString();
	}

	private static String said(final String kind, final String expression) {
		switch (kind) {
		case "int":
			return "I2S(" + expression + ")";
		case "real":
			return "R2SW(" + expression + ", 0, 9)";
		case "bool":
			return "B2S(" + expression + ")";
		default:
			return expression;
		}
	}

	private static String script(final String... more) {
		final StringBuilder text = new StringBuilder(NATIVES).append(GLOBALS).append(FUNCTIONS);
		final StringBuilder calls = new StringBuilder();
		int count = 0;
		for (final String one : CASES) {
			final int space = one.indexOf(' ');
			final String kind = one.substring(0, space);
			final String expression = one.substring(space + 1);
			text.append("function Case").append(count).append(" takes nothing returns nothing\ncall Say(\"").append(count)
					.append(" begins\")\ncall Say(\"").append(expression.replace("\\", "/").replace("\"", "'")).append(" = \" + ")
					.append(said(kind, expression)).append(")\nendfunction\n");
			calls.append("call ExecuteFunc(\"Case").append(count++).append("\")\n");
		}
		int number = 0;
		for (final String body : more) {
			text.append("function More").append(number).append(" takes nothing returns nothing\n").append(body)
					.append("\nendfunction\n");
			calls.append("call Say(\"more ").append(number).append("\")\ncall ExecuteFunc(\"More").append(number++).append("\")\n");
		}
		return text.append("function main takes nothing returns nothing\nlocal integer i = 0\nset gg = CreateGroup()\n"
				+ "set gg2 = CreateGroup()\nset gtable = InitHashtable()\nset gcolor0 = ConvertPlayerColor(0)\nloop\nexitwhen i > 120\n"
				+ "set glong = glong + \"0123456789\"\nset i = i + 1\nendloop\n").append(calls).append("endfunction\n").toString();
	}

	@Test
	void theLanguageIsTheSame() throws IOException {
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script(BODIES)), 3, 1);
	}

	/** Expressions put together at random, the same ones in every run. */
	@Test
	void expressionsPutTogetherAtRandomAreTheSame() throws IOException {
		final Random random = new Random(7);
		final String[] bodies = new String[1500];
		for (int i = 0; i < bodies.length; i++) {
			final String[] kinds = { "int", "real", "bool", "text" };
			final String kind = kinds[random.nextInt(4)];
			bodies[i] = "call Say(\"= \" + " + said(kind, expression(random, kind, 4)) + ")";
		}
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(script(bodies)), 1);
	}

	private static String expression(final Random random, final String kind, final int depth) {
		if ((depth == 0) || (random.nextInt(8) == 0)) {
			switch (kind) {
			case "int":
				return pick(random, "gi", "gz", "gm1", "gmin", "gb24", "0", "3", "2147483647", "'A'", "ga[gi]", "Raise()", "-1");
			case "real":
				return pick(random, "gr", "gzr", "gbig", "gtiny", "gr24", "0.1", ".5", "7.", "gra[1]", "1000000.0");
			case "bool":
				return pick(random, "gbool", "gfalse", "true", "false", "gba[2]", "Seen(3)", "Seen(4)");
			default:
				return pick(random, "gs", "gnull", "gempty", "\"a b\"", "gsa[4]", "null + \"c\"");
			}
		}
		final int next = depth - 1;
		switch (kind) {
		case "int":
			switch (random.nextInt(8)) {
			case 0:
				return "-" + "(" + expression(random, "int", next) + ")";
			case 1:
				return "R2I(" + expression(random, "real", next) + ")";
			case 2:
				return "S2I(" + expression(random, "text", next) + ")";
			case 3:
				return "(" + expression(random, "int", next) + ")";
			default:
				return expression(random, "int", next) + pick(random, " + ", " - ", " * ", " / ")
						+ expression(random, "int", next);
			}
		case "real":
			switch (random.nextInt(7)) {
			case 0:
				return "-(" + expression(random, "real", next) + ")";
			case 1:
				return "I2R(" + expression(random, "int", next) + ")";
			case 2:
				return "(" + expression(random, "int", next) + ") * " + expression(random, "real", next);
			default:
				return expression(random, "real", next) + pick(random, " + ", " - ", " * ", " / ")
						+ expression(random, pick(random, "real", "real", "int"), next);
			}
		case "bool":
			switch (random.nextInt(6)) {
			case 0:
				return "not " + expression(random, "bool", next);
			case 1:
				final String compared = pick(random, "int", "real");
				return "(" + expression(random, compared, next) + pick(random, " == ", " != ", " < ", " > ", " <= ", " >= ")
						+ expression(random, pick(random, "int", "real"), next) + ")";
			case 2:
				return "(" + expression(random, "text", next) + pick(random, " == ", " != ")
						+ pick(random, "null", expression(random, "text", next)) + ")";
			case 3:
				return "(" + expression(random, "bool", next) + ")";
			default:
				return expression(random, "bool", next) + pick(random, " and ", " or ") + expression(random, "bool", next);
			}
		default:
			switch (random.nextInt(4)) {
			case 0:
				return "SubString(" + expression(random, "text", next) + ", " + expression(random, "int", 0) + ", "
						+ expression(random, "int", 0) + ")";
			case 1:
				return said(pick(random, "int", "real", "bool"), pick(random, "1", "gi", "ga[0]")).replace("B2S(", "I2S(");
			default:
				return expression(random, "text", next) + " + " + expression(random, "text", next);
			}
		}
	}

	private static String pick(final Random random, final String... from) {
		return from[random.nextInt(from.length)];
	}
}
