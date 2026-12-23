package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.CodeJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

import net.warsmash.parsers.jass.SmashJassParser;

/** A native reads its arguments where the call put them, also after it ran other functions, and no call makes a list. */
class NativeCallArgumentsTest {
	private static final String SCRIPT = String.join("\n", //
			"native Sum takes integer a, integer b, integer c, integer d returns integer", //
			"native Around takes integer a, code inner, integer b returns integer", //
			"globals", //
			"    integer gResult = 0", //
			"    integer gInner = 0", //
			"    integer gDepth = 0", //
			"endglobals", //
			"function Inner takes nothing returns nothing", //
			"    set gInner = gInner + Sum(100, 200, 300, 400)", //
			"    if gDepth < 5 then", //
			"        set gDepth = gDepth + 1", //
			"        set gInner = gInner + Around(1000 * gDepth, function Inner, gDepth)", //
			"    endif", //
			"endfunction", //
			"function Nested takes nothing returns nothing", //
			"    set gResult = Sum(1, Around(10, function Inner, 20), Sum(1, 2, 3, 4), 5)", //
			"endfunction", //
			"function Many takes nothing returns nothing", //
			"    local integer i = 0", //
			"    loop", //
			"        exitwhen i == 100", //
			"        call Sum(1, 2, 3, 4)", //
			"        set i = i + 1", //
			"    endloop", //
			"endfunction", //
			"");

	private final GlobalScope scope;
	private final List<String> seen = new ArrayList<>();
	private boolean noting = true;

	NativeCallArgumentsTest() throws Exception {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("Sum", (arguments, globalScope, triggerScope) -> {
			int sum = 0;
			for (int i = 0; i < arguments.size(); i++) {
				sum += integer(arguments, i);
			}
			if (this.noting) {
				this.seen.add("Sum " + arguments.size() + "=" + sum);
			}
			return IntegerJassValue.of(sum);
		});
		program.getJassNativeManager().createNative("Around", (arguments, globalScope, triggerScope) -> {
			final CodeJassValue inner = arguments.get(1).visit(CodeJassValueVisitor.getInstance());
			globalScope.runThreadUntilCompletion(globalScope.createThread(inner, triggerScope));
			// read only now: the calls in between had frames of their own
			this.seen.add("Around " + arguments.size() + "=" + integer(arguments, 0) + "+" + integer(arguments, 2));
			return IntegerJassValue.of(integer(arguments, 0) + integer(arguments, 2));
		});
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("natives.j", program);
		program.initialize();
		this.scope = program.getGlobalScope();
	}

	private static int integer(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(IntegerJassValueVisitor.getInstance());
	}

	private int global(final String name) {
		return this.scope.getAssignableGlobal(name).getValue().visit(IntegerJassValueVisitor.getInstance());
	}

	private void run(final String function) {
		this.scope.runThreadUntilCompletion(
				this.scope.createThread(this.scope.getUserFunctionInstructionPtr(function)));
	}

	@Test
	void aNativeStillHasItsArgumentsAfterItRanOtherFunctions() {
		run("Nested");
		assertEquals(1 + 30 + 10 + 5, global("gResult"));
		assertEquals("Around 3=5000+5", this.seen.get(6));
		assertEquals("Around 3=1000+1", this.seen.get(10));
		assertEquals(List.of("Around 3=10+20", "Sum 4=10", "Sum 4=46"), this.seen.subList(11, 14));
		// the outermost sum was read before the calls inside it changed the global
		assertEquals(1000 + 1000 + 1, global("gInner"));
	}

	@Test
	void aCallMakesNoListOfItsArguments() {
		this.noting = false;
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		run("Many");
		final long before = threads.getThreadAllocatedBytes(thread);
		for (int i = 0; i < 1000; i++) {
			run("Many");
		}
		final long perCall = (threads.getThreadAllocatedBytes(thread) - before) / 100000;
		// the list and its array were 56 bytes
		assertTrue(perCall < 40, perCall + " bytes a call");
	}
}
