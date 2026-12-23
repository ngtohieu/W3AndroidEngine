package com.etheller.interpreter.ast.scope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassParseCache;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

/** A computer player's program starts as the map's, holds in common what both only read, and changes nothing of it. */
class InheritedScopeTest {
	private static final String MAP = String.join("\n", //
			"native Source takes nothing returns integer", //
			"globals", //
			"    integer common = 1", //
			"    integer array list", //
			"endglobals", //
			"function Shared takes integer x returns integer", //
			"    set common = common + x", //
			"    return common", //
			"endfunction", //
			"function Over takes integer x returns integer", //
			"    return Source() + x", //
			"endfunction", //
			"");
	private static final String AI = String.join("\n", //
			"native Source takes nothing returns integer", //
			"globals", //
			"    integer mine = 100", //
			"endglobals", //
			"function Over takes integer x returns integer", //
			"    set mine = mine + x", //
			"    return Source() + mine", //
			"endfunction", //
			"function Calls takes integer x returns integer", //
			"    return Over(x) + Shared(x)", //
			"endfunction", //
			"");

	private static final String OWN = "function Mine takes integer x returns integer\n    return x\nendfunction\n";

	private static JassProgram program(final int source, final JassProgram parent) {
		final JassProgram program = new JassProgram();
		if (parent != null) {
			program.inheritFrom(parent);
		}
		program.getJassNativeManager().createNative("Source",
				(arguments, globalScope, triggerScope) -> IntegerJassValue.of(source));
		return program;
	}

	private static JassProgram load(final JassProgram program, final String script) throws Exception {
		JassParseCache.parse("inherited-test.j", script.getBytes(StandardCharsets.UTF_8), program, false);
		program.initialize();
		return program;
	}

	private static int call(final JassProgram program, final String function, final int x) {
		final GlobalScope scope = program.getGlobalScope();
		return scope.runThreadUntilCompletionAndReadReturnValue(
				scope.createThreadCapturingReturnValue(scope.getUserFunctionInstructionPtr(function),
						Collections.singletonList(IntegerJassValue.of(x)), TriggerExecutionScope.EMPTY),
				"test", null).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void eachProgramKeepsItsOwnFunctionsNativesAndGlobals() throws Exception {
		final JassProgram map = load(program(1000, null), MAP);
		final JassProgram first = load(program(2000, map), AI);
		final JassProgram second = load(program(3000, map), AI);

		// Over is the map's own there and the computer player's own here; the globals of the map are one for all.
		assertEquals(2105 + 6, call(first, "Calls", 5));
		assertEquals(3105 + 11, call(second, "Calls", 5));
		assertEquals(2110 + 16, call(first, "Calls", 5));
		assertEquals(1005, call(map, "Over", 5));
		assertEquals(17, call(map, "Shared", 1));

		assertNull(map.getGlobalScope().getUserFunctionInstructionPtr("Calls"));
		assertEquals(-1, map.getGlobalScope().getGlobalId("mine"));
		assertEquals(map.getGlobalScope().getGlobalId("common"), first.getGlobalScope().getGlobalId("common"));
	}

	@Test
	void whatTheMapLoadsLaterIsNotSeenByTheComputerPlayer() throws Exception {
		final JassProgram map = load(program(1000, null), MAP);
		final JassProgram ai = load(program(2000, map), AI);
		final int size = ai.getGlobalScope().getInstructions().size();
		load(map, "function Late takes integer x returns integer\n    return Shared(x) * 2\nendfunction\n");
		assertEquals(12, call(map, "Late", 5));
		assertNull(ai.getGlobalScope().getUserFunctionInstructionPtr("Late"));
		assertEquals(size, ai.getGlobalScope().getInstructions().size());
		assertEquals(2105 + 11, call(ai, "Calls", 5));

		final JassProgram later = load(program(3000, map), AI);
		assertEquals(3105 + 16, call(later, "Calls", 5));
		assertEquals(42, call(later, "Late", 5));
	}

	private static long usedHeap() throws InterruptedException {
		final Runtime runtime = Runtime.getRuntime();
		long used = Long.MAX_VALUE;
		for (int i = 0; i < 4; i++) {
			System.gc();
			Thread.sleep(20);
			used = Math.min(used, runtime.totalMemory() - runtime.freeMemory());
		}
		return used;
	}

	private static String largeScript(final int functions) {
		final StringBuilder script = new StringBuilder("globals\n");
		for (int i = 0; i < functions; i++) {
			script.append("    integer number_").append(i).append(" = ").append(i).append('\n');
		}
		script.append("endglobals\n");
		for (int i = 0; i < functions; i++) {
			script.append("function Work_").append(i).append(" takes integer x returns integer\n");
			for (int line = 0; line < 4; line++) {
				script.append("    set number_").append(i).append(" = number_").append(i).append(" + x * ").append(line)
						.append('\n');
			}
			script.append("    return number_").append(i).append("\nendfunction\n");
		}
		return script.toString();
	}

	@Test
	void aComputerPlayerDoesNotCopyTheProgramOfALargeMap() throws Exception {
		final JassProgram map = load(program(1000, null), largeScript(4000));
		load(program(0, map), OWN);
		final List<JassProgram> players = new ArrayList<>();
		final long before = usedHeap();
		for (int i = 0; i < 8; i++) {
			players.add(load(program(i, map), OWN));
		}
		final long each = (usedHeap() - before) / players.size();
		System.out.println("heap of a computer player's program: " + (each / 1024) + " kB for "
				+ map.getGlobalScope().getInstructions().size() + " instructions of the map");
		assertTrue(each < (200 * 1024), "one computer player holds " + each + " bytes");
		assertEquals(8, players.size());
	}

	@Test
	void sharedListsBehaveAsCopies() {
		final Random random = new Random(5);
		final List<SharedPrefixList<Integer>> lists = new ArrayList<>();
		final List<List<Integer>> copies = new ArrayList<>();
		lists.add(new SharedPrefixList<>());
		copies.add(new ArrayList<>());
		for (int step = 0; step < 60000; step++) {
			final int at = random.nextInt(lists.size());
			final SharedPrefixList<Integer> list = lists.get(at);
			final List<Integer> copy = copies.get(at);
			if ((random.nextInt(4000) == 0) && (lists.size() < 9)) {
				final SharedPrefixList<Integer> child = new SharedPrefixList<>();
				child.shareFrom(list);
				lists.add(child);
				copies.add(new ArrayList<>(copy));
			}
			else if ((random.nextInt(3) == 0) && !copy.isEmpty()) {
				final int index = random.nextInt(copy.size());
				assertEquals(copy.set(index, step), list.set(index, step));
			}
			else {
				copy.add(step);
				list.add(step);
			}
		}
		assertEquals(9, lists.size());
		assertEquals(copies, lists);
		assertThrows(IndexOutOfBoundsException.class, () -> lists.get(0).get(lists.get(0).size()));
	}

	@Test
	void sharedMapsBehaveAsCopies() {
		final Random random = new Random(6);
		final List<SharedBaseMap<Integer>> maps = new ArrayList<>();
		final List<Map<String, Integer>> copies = new ArrayList<>();
		maps.add(new SharedBaseMap<>());
		copies.add(new HashMap<>());
		for (int step = 0; step < 20000; step++) {
			final int at = random.nextInt(maps.size());
			final SharedBaseMap<Integer> map = maps.get(at);
			final Map<String, Integer> copy = copies.get(at);
			final String key = "k" + random.nextInt(400);
			if ((random.nextInt(500) == 0) && (maps.size() < 9)) {
				final SharedBaseMap<Integer> child = new SharedBaseMap<>();
				child.shareFrom(map);
				maps.add(child);
				copies.add(new HashMap<>(copy));
			}
			else if (random.nextInt(5) == 0) {
				assertEquals(copy.remove(key), map.remove(key));
			}
			else {
				assertEquals(copy.put(key, step), map.put(key, step));
			}
			assertEquals(copy.size(), map.size());
			assertEquals(copy.get(key), map.get(key));
			assertEquals(copy.containsKey(key), map.containsKey(key));
		}
		assertEquals(9, maps.size());
		for (int i = 0; i < maps.size(); i++) {
			assertEquals(copies.get(i), new HashMap<>(maps.get(i)));
			assertEquals(copies.get(i).size(), maps.get(i).entrySet().size());
			assertFalse(maps.get(i).containsKey("other"));
		}
	}
}
