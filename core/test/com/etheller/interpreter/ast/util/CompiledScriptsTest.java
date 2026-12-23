package com.etheller.interpreter.ast.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.execution.instruction.TypeCheckInstruction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

/** The game runs what the lobby compiled, with globals, natives and types of its own. */
class CompiledScriptsTest {
	private static final String SCRIPT = String.join("\n", //
			"type unit extends handle", //
			"native Start takes nothing returns integer", //
			"globals", //
			"    integer g = Start()", //
			"    integer array list", //
			"    unit u = null", //
			"endglobals", //
			"function Next takes integer x returns integer", //
			"    local unit w = u", //
			"    set g = g + x", //
			"    set list[x] = list[x] + 1", //
			"    if g > 100 then", //
			"        return list[x]", //
			"    endif", //
			"    return g * 10 + list[x]", //
			"endfunction", //
			"");

	private static JassProgram program(final int start) {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("Start",
				(arguments, globalScope, triggerScope) -> IntegerJassValue.of(start));
		return program;
	}

	private static CompiledScripts compile(final JassProgram program, final String script) throws Exception {
		JassParseCache.parse("compiled-test.j", script.getBytes(StandardCharsets.UTF_8), program, false);
		final List<List<JassDefinitionBlock>> outlines = new ArrayList<>();
		outlines.add(CompiledScripts.outline(program.everythingElse));
		program.keepCompiledScripts(outlines);
		program.initialize();
		return program.takeCompiledScripts();
	}

	private static int next(final JassProgram program, final int x) {
		final GlobalScope scope = program.getGlobalScope();
		return scope.runThreadUntilCompletionAndReadReturnValue(
				scope.createThreadCapturingReturnValue(scope.getUserFunctionInstructionPtr("Next"),
						Collections.singletonList(IntegerJassValue.of(x)), TriggerExecutionScope.EMPTY),
				"test", null).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void anotherProgramStartsWithItsOwnGlobalsAndNatives() throws Exception {
		final JassProgram lobby = program(3);
		final CompiledScripts scripts = compile(lobby, SCRIPT);
		assertNotNull(scripts);
		assertNull(lobby.takeCompiledScripts());
		assertEquals(51, next(lobby, 2));
		assertEquals(72, next(lobby, 2));

		final JassProgram game = program(5);
		game.useCompiledScripts(scripts);
		game.initialize();
		assertEquals(71, next(game, 2));
		assertEquals(92, next(game, 2));
	}

	@Test
	void handleTypesAreThoseOfTheProgram() throws Exception {
		final JassProgram lobby = program(3);
		final CompiledScripts scripts = compile(lobby, SCRIPT);
		final JassProgram game = program(5);
		game.useCompiledScripts(scripts);
		game.initialize();
		assertNotSame(lobby.getGlobalScope().parseType("unit"), game.getGlobalScope().parseType("unit"));
		int checks = 0;
		for (final JassInstruction instruction : game.getGlobalScope().getInstructions()) {
			if ((instruction instanceof TypeCheckInstruction)
					&& (((TypeCheckInstruction) instruction).getType() instanceof HandleJassType)) {
				assertSame(game.getGlobalScope().parseType("unit"), ((TypeCheckInstruction) instruction).getType());
				checks++;
			}
		}
		assertNotSame(0, checks);
	}

	private static boolean readsNumbers(final String... lines) throws Exception {
		final JassProgram lobby = program(3);
		final CompiledScripts scripts = compile(lobby, SCRIPT + "native Find takes nothing returns unit\n"
				+ "globals\nunit array units\nendglobals\n" + String.join("\n", lines) + "\n");
		final JassProgram game = program(5);
		game.useCompiledScripts(scripts);
		game.initialize();
		assertEquals(lobby.getGlobalScope().isNumberReadAsHandle(), game.getGlobalScope().isNumberReadAsHandle());
		return game.getGlobalScope().isNumberReadAsHandle();
	}

	@Test
	void aScriptThatReturnsANumberAsAHandleIsKnown() throws Exception {
		final String first = "function U takes integer i, unit p returns unit";
		assertFalse(readsNumbers(first, "local unit l = p", "if i == 1 then", "return p", "elseif i == 2 then",
				"return u", "elseif i == 3 then", "return units[i]", "elseif i == 4 then", "return Find()", "endif",
				"return null", "endfunction", "function V takes nothing returns unit", "return U(3, null)", "endfunction"));
		assertTrue(readsNumbers(first, "return i", "return null", "endfunction"));
		assertTrue(readsNumbers(first, "return g", "endfunction"));
		assertTrue(readsNumbers(first, "return list[i]", "endfunction"));
		assertTrue(readsNumbers(first, "return Next(i)", "endfunction"));
		assertTrue(readsNumbers(first, "return Start()", "endfunction"));
		assertTrue(readsNumbers(first, "return i + 1", "endfunction"));
		assertTrue(readsNumbers(first, "return 1048576", "endfunction"));
	}

	@Test
	void whatTheLobbyCompiledGoesToTheGameOnceAndOnlyForTheSameFiles() throws Exception {
		final CompiledScripts scripts = compile(program(3), SCRIPT);
		JassParseCache.putCompiled("a", scripts);
		assertNull(JassParseCache.getCompiled("b"));
		assertSame(scripts, JassParseCache.getCompiled("a"));
		assertSame(scripts, JassParseCache.takeCompiled("a"));
		assertNull(JassParseCache.takeCompiled("a"));
		JassParseCache.putCompiled("a", scripts);
		assertNull(JassParseCache.takeCompiled("b"));
		assertNull(JassParseCache.takeCompiled("a"));
	}

	@Test
	void linesAreThoseOfTheFile() throws Exception {
		final JassProgram program = program(3);
		compile(program, SCRIPT);
		final GlobalScope scope = program.getGlobalScope();
		final JassThread thread = scope.createThreadCapturingReturnValue(scope.getUserFunctionInstructionPtr("Next"),
				Collections.singletonList(IntegerJassValue.of(2)), TriggerExecutionScope.EMPTY);
		final List<Integer> lines = new ArrayList<>();
		while (thread.instructionPtr != -1) {
			scope.getInstructions().get(thread.instructionPtr++).run(thread);
			if ((thread.stackFrame != null) && (thread.stackFrame.functionNameMetaData != null)) {
				final int line = thread.stackFrame.debugLineNo;
				if (lines.isEmpty() || (lines.get(lines.size() - 1) != line)) {
					lines.add(line);
				}
			}
		}
		// 0 is before the first statement; an if is at the line of its end.
		assertEquals(Arrays.asList(0, 9, 10, 11, 14, 15), lines);
	}
}
