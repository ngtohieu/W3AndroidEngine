package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * JASS reads "or" before "and": "a and b or c" is "a and (b or c)"; "not" takes only the operand right after it.
 */
class JassBooleanPrecedenceTest {
	private static final String SCRIPT = String.join("\n", //
			"globals", //
			"    boolean gT = true", //
			"    boolean gF = false", //
			"    real gKk = 0.0", //
			"    real gVh = 0.03125", //
			"    real gKl = 0.03125", //
			"    boolean orAnd = false", //
			"    boolean orAnd2 = false", //
			"    boolean andOr = false", //
			"    boolean andOr2 = false", //
			"    boolean notAnd = true", //
			"    boolean stage = true", //
			"    boolean limit = true", //
			"    boolean low = true", //
			"    boolean inside = false", //
			"    boolean grouped = false", //
			"    boolean chain = false", //
			"endglobals", //
			"function Run takes nothing returns nothing", //
			"    set orAnd = gT or gF and gF", //
			"    set orAnd2 = gF or gT and gT", //
			"    set andOr = gF and gF or gT", //
			"    set andOr2 = gT and gF or gT", //
			"    set notAnd = not gT and gF", //
			"    set stage = not (gKk <= 0. and gVh > 0.) and gKl == gKk or gKl > gKk", //
			"    set low = 1. == 3. or 1. > 3. and 1. == 8. or 1. < 8. and gF", //
			"    set inside = 5. == 3. or 5. > 3. and 5. == 8. or 5. < 8.", //
			"    set grouped = (gT or gF) and (gF or gF)", //
			"    set chain = gF and gT or gT and gT or gF", //
			"endfunction", //
			"");

	private static boolean global(final JassProgram program, final String name) {
		return program.getGlobalScope().getGlobal(name).visit(BooleanJassValueVisitor.getInstance());
	}

	@Test
	void orIsReadBeforeAnd() throws Exception {
		final JassProgram program = new JassProgram();
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("test.j", program);
		program.initialize();
		final JassThread thread = program.getGlobalScope().createThread("Run", Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		program.getGlobalScope().runThreadUntilCompletion(thread);
		assertEquals(false, global(program, "orAnd"));
		assertEquals(true, global(program, "orAnd2"));
		assertEquals(false, global(program, "andOr"));
		assertEquals(true, global(program, "andOr2"));
		assertEquals(false, global(program, "notAnd"));
		// A stage without a limit: the length only counts when there is one.
		assertEquals(false, global(program, "stage"));
		assertEquals(false, global(program, "low"));
		assertEquals(true, global(program, "inside"));
		assertEquals(false, global(program, "grouped"));
		// F and (T or T) and (T or F)
		assertEquals(false, global(program, "chain"));
	}

	/** Every operand leaves its name in the trace, so a result also says what was evaluated and in which order. */
	private static final String TRACE_SCRIPT = String.join("\n", //
			"globals", //
			"    string trace = \"\"", //
			"endglobals", //
			"function T takes string name returns boolean", //
			"    set trace = trace + name", //
			"    return true", //
			"endfunction", //
			"function F takes string name returns boolean", //
			"    set trace = trace + name", //
			"    return false", //
			"endfunction", //
			"function N takes string name, integer value returns integer", //
			"    set trace = trace + name", //
			"    return value", //
			"endfunction", //
			"");

	/** The value of the expression and the operands evaluated for it, as "true:ab". */
	private static String traceOf(final String expression) throws Exception {
		return traceOf(expression, false);
	}

	/** The thread ends at the "not": the operands named were evaluated and the result kept its first value. */
	private static void assertStopsAtNot(final String trace, final String expression) throws Exception {
		assertEquals("true:" + trace, traceOf(expression, true), expression);
		assertEquals("false:" + trace, traceOf(expression, false), expression);
	}

	private static String traceOf(final String expression, final boolean firstValue) throws Exception {
		final JassProgram program = new JassProgram();
		final String script = TRACE_SCRIPT + "globals\n    boolean result = " + firstValue + "\nendglobals\n"
				+ "function Run takes nothing returns nothing\n    set result = " + expression + "\nendfunction\n";
		new SmashJassParser(new StringReader(script)).scanAndParse("test.j", program);
		program.initialize();
		final JassThread thread = program.getGlobalScope().createThread("Run", Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		program.getGlobalScope().runThreadUntilCompletion(thread);
		return global(program, "result") + ":"
				+ program.getGlobalScope().getGlobal("trace").visit(StringJassValueVisitor.getInstance());
	}

	@Test
	void theLeftOperandDecidesWhetherTheRightOneRuns() throws Exception {
		assertEquals("true:ab", traceOf("T(\"a\") and T(\"b\")"));
		assertEquals("false:ab", traceOf("T(\"a\") and F(\"b\")"));
		assertEquals("false:a", traceOf("F(\"a\") and T(\"b\")"));
		assertEquals("true:a", traceOf("T(\"a\") or F(\"b\")"));
		assertEquals("true:ab", traceOf("F(\"a\") or T(\"b\")"));
		assertEquals("false:ab", traceOf("F(\"a\") or F(\"b\")"));
	}

	@Test
	void skippedOperandsFollowTheGroupingOfOrBeforeAnd() throws Exception {
		// a and (b or c)
		assertEquals("false:a", traceOf("F(\"a\") and T(\"b\") or T(\"c\")"));
		assertEquals("true:ab", traceOf("T(\"a\") and T(\"b\") or T(\"c\")"));
		assertEquals("true:abc", traceOf("T(\"a\") and F(\"b\") or T(\"c\")"));
		// (a or b) and c
		assertEquals("false:ac", traceOf("T(\"a\") or T(\"b\") and F(\"c\")"));
		assertEquals("false:ab", traceOf("F(\"a\") or F(\"b\") and T(\"c\")"));
		// parentheses that say what "and" before "or" would mean
		assertEquals("true:ac", traceOf("(F(\"a\") and T(\"b\")) or T(\"c\")"));
		assertEquals("true:a", traceOf("T(\"a\") or (T(\"b\") and F(\"c\"))"));
		assertEquals("false:a", traceOf("F(\"a\") and T(\"b\") and T(\"c\")"));
		assertEquals("true:ab", traceOf("F(\"a\") or T(\"b\") or F(\"c\")"));
	}

	@Test
	void notTakesTheOperandOrTheParenthesesAfterIt() throws Exception {
		assertEquals("false:a", traceOf("not T(\"a\") and T(\"b\")"));
		assertEquals("true:ab", traceOf("not F(\"a\") and T(\"b\")"));
		assertEquals("true:ab", traceOf("not T(\"a\") or T(\"b\")"));
		assertEquals("true:a", traceOf("not (F(\"a\") and T(\"b\"))"));
		assertEquals("false:a", traceOf("not (T(\"a\") or T(\"b\"))"));
		assertEquals("false:ab", traceOf("T(\"a\") and not (T(\"b\") or F(\"c\"))"));
		assertEquals("true:a", traceOf("not not T(\"a\")"));
		assertEquals("true:a", traceOf("not (not (T(\"a\")))"));
		assertEquals("true:ab", traceOf("not T(\"a\") == F(\"b\")"));
		assertEquals("true:ab", traceOf("not (N(\"a\", 1) == N(\"b\", 2))"));
	}

	/**
	 * "not" belongs to the operand right after it, before any arithmetic or comparison: a number or a string has no
	 * "not", so the thread stops there and neither the right side nor the assignment runs.
	 */
	@Test
	@NoSurvivedErrors.Expected("A script that negates a number or a text")
	void notOfANumberOrStringBeforeAComparisonStopsTheThread() throws Exception {
		for (final String sign : new String[] { "==", "!=", "<", ">", "<=", ">=" }) {
			assertStopsAtNot("a", "not N(\"a\", 1) " + sign + " N(\"b\", 2)");
		}
		assertStopsAtNot("a", "not N(\"a\", 3) + N(\"b\", 4) == 7");
		assertStopsAtNot("a", "not N(\"a\", 2) * N(\"b\", 2) > 2");
		assertStopsAtNot("a", "not not N(\"a\", 1) == N(\"b\", 2)");
		assertStopsAtNot("a", "not (N(\"a\", 1)) == N(\"b\", 2)");
		assertStopsAtNot("a", "(not N(\"a\", 1)) == N(\"b\", 2)");
		assertStopsAtNot("a", "not N(\"a\", 4) == 4 and T(\"b\")");
		assertStopsAtNot("ab", "F(\"a\") or not N(\"b\", 1) > 2");
		assertStopsAtNot("ab", "T(\"a\") == not N(\"b\", 1) > 2");
		assertStopsAtNot("", "not 1 == 2");
		assertStopsAtNot("", "not -1 == 1");
		assertStopsAtNot("", "not \"x\" == \"a\"");
	}

	@Test
	void notOfAParenthesizedComparisonHasAValue() throws Exception {
		assertEquals("true:", traceOf("not (1 == 2)"));
		assertEquals("false:ab", traceOf("not (N(\"a\", 1) < N(\"b\", 2))"));
		assertEquals("false:abc", traceOf("not (N(\"a\", 1) + N(\"b\", 2) == N(\"c\", 3))"));
		assertEquals("true:ab", traceOf("T(\"a\") and not (N(\"b\", 1) == 2)"));
		assertEquals("false:ab", traceOf("not (N(\"a\", 1) == 2) and F(\"b\")"));
		assertEquals("true:ab", traceOf("T(\"a\") == not (N(\"b\", 1) > 2)"));
	}

	/** For booleans "(not a) == b" and "not (a == b)" are the same, so nothing that had a value gets another. */
	@Test
	void notBeforeBooleansComparesAsBefore() throws Exception {
		final boolean[] values = { false, true };
		for (final boolean a : values) {
			for (final boolean b : values) {
				final String left = (a ? "T" : "F") + "(\"a\")";
				final String right = (b ? "T" : "F") + "(\"b\")";
				assertEquals((!a == b) + ":ab", traceOf("not " + left + " == " + right));
				assertEquals((!a != b) + ":ab", traceOf("not " + left + " != " + right));
				assertEquals((!a == b) + ":ab", traceOf("(not " + left + ") == " + right));
				assertEquals((a == !b) + ":ab", traceOf(left + " == not " + right));
				assertEquals((a != !b) + ":ab", traceOf(left + " != not " + right));
				assertEquals((!a == !b) + ":ab", traceOf("not " + left + " == not " + right));
				assertEquals(((!a == b) == true) + ":ab", traceOf("not " + left + " == " + right + " == true"));
				assertEquals((a == b) + ":ab", traceOf("not not " + left + " == " + right));
			}
		}
	}

	@Test
	void bothSidesOfAComparisonRunFromLeftToRight() throws Exception {
		assertEquals("false:ab", traceOf("N(\"a\", 3) < N(\"b\", 2)"));
		assertEquals("true:abcd",
				traceOf("N(\"a\", 1) < N(\"b\", 2) and N(\"c\", 4) >= N(\"d\", 4)"));
		assertEquals("false:ab", traceOf("N(\"a\", 3) < N(\"b\", 2) and N(\"c\", 4) >= N(\"d\", 4)"));
	}
}
