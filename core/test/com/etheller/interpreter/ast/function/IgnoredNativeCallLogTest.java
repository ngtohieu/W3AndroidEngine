package com.etheller.interpreter.ast.function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;

import net.warsmash.parsers.jass.SmashJassParser;
import com.etheller.warsmash.NoSurvivedErrors;

/** A native called with a value it cannot use does nothing, the thread goes on, and the log names both once. */
@NoSurvivedErrors.Expected("Natives that fail on purpose")
class IgnoredNativeCallLogTest {
	private int reached;

	private String logOf(final String... body) throws Exception {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("Reached", (arguments, globalScope, triggerScope) -> {
			this.reached++;
			return null;
		});
		program.getJassNativeManager().createNative("NameOf", (arguments, globalScope, triggerScope) -> {
			final StringBuilder named = arguments.get(0).visit(ObjectJassValueVisitor.<StringBuilder>getInstance());
			named.append("!");
			return null;
		});
		program.getJassNativeManager().createNative("Other", (arguments, globalScope,
				triggerScope) -> new HandleJassValue((HandleJassType) globalScope.getHandleType("thing"), "other"));
		new SmashJassParser(new StringReader(String.join("\n", "type thing extends handle",
				"native Reached takes nothing returns nothing", "native NameOf takes thing t returns nothing",
				"native Other takes nothing returns thing", "native Nowhere takes nothing returns nothing",
				"function First takes nothing returns nothing", String.join("\n", body), "call Reached()", "endfunction",
				"function Second takes nothing returns nothing", "call First()", String.join("\n", body),
				"call Reached()", "endfunction", ""))).scanAndParse("test.j", program);
		program.initialize();
		final PrintStream previous = System.err;
		final ByteArrayOutputStream captured = new ByteArrayOutputStream();
		System.setErr(new PrintStream(captured, true));
		try {
			for (int run = 0; run < 50; run++) {
				final JassThread thread = program.getGlobalScope().createThread("Second", Collections.emptyList(),
						TriggerExecutionScope.EMPTY);
				program.getGlobalScope().runThreadUntilCompletion(thread);
			}
		}
		finally {
			System.setErr(previous);
		}
		return captured.toString();
	}

	private static int count(final String text, final String needle) {
		return text.split(java.util.regex.Pattern.quote(needle), -1).length - 1;
	}

	private void assertNamedOnce(final String log, final String message) {
		assertEquals(100, this.reached, "both functions go on");
		assertEquals(1, count(log, message + "; the call is ignored: in First (test.j:"), log);
		assertEquals(1, count(log, message + "; the call is ignored: in Second (test.j:"), log);
		assertEquals(2, count(log, message), log);
		assertTrue(log.contains(") <- Second (test.j:"), log);
		assertTrue(log.contains(" at line 6") || log.contains(" at line 7"), log);
	}

	@Test
	void aNullHandle() throws Exception {
		assertNamedOnce(logOf("call NameOf(null)"),
				"Native NameOf failed on a null value or an index out of range");
	}

	@Test
	void aHandleOfAnotherKind() throws Exception {
		assertNamedOnce(logOf("call NameOf(Other())"), "Native NameOf got a handle of the wrong kind");
	}

	@Test
	void aNativeWithoutCode() throws Exception {
		assertNamedOnce(logOf("call Nowhere()"), "Native Nowhere was declared but has no code in the engine");
	}
}
