package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.debug.JassException;
import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.GlobalScopeAssignable;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.value.ArrayJassValue;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;

import net.warsmash.parsers.jass.SmashJassParser;
import com.etheller.warsmash.NoSurvivedErrors;

/**
 * Instructions joined into one leave a thread where the single ones do: the same values, line, count of operations and
 * next instruction, wherever it waits, fails or reaches the operation limit.
 */
@NoSurvivedErrors.Expected("Instructions that fail on purpose")
class JoinedInstructionsTest {
	private static final String DECLARATIONS = String.join("\n", //
			"type agent extends handle", //
			"native Mark takes integer a, real b returns integer", //
			"native Give takes integer n returns agent", //
			"native Wait takes nothing returns nothing", //
			"native Fail takes integer n returns boolean", //
			"globals", //
			"    integer gI = 3", //
			"    integer gJ", //
			"    real gR = 1.5", //
			"    boolean gB = true", //
			"    agent gH = null", //
			"    string gS = \"\"", //
			"    integer array gInts", //
			"endglobals", //
			"");
	private static final int FUNCTIONS = 5;

	/** One program with the interpreter it runs in and all that can be seen of a run. */
	private static final class World {
		private final GlobalScope scope;
		private final List<String> seen = new ArrayList<>();
		private final Object[] handles = { "first", "second", "third" };

		World(final String script, final boolean joined) throws Exception {
			final JassProgram program = new JassProgram();
			program.getJassNativeManager().createNative("Mark", (arguments, globalScope, triggerScope) -> {
				note("Mark " + text(arguments.get(0)) + " " + text(arguments.get(1)), globalScope);
				return arguments.get(0);
			});
			program.getJassNativeManager().createNative("Give", (arguments, globalScope, triggerScope) -> {
				note("Give", globalScope);
				final int number = ((IntegerJassValue) arguments.get(0)).getValue();
				return new HandleJassValue((HandleJassType) globalScope.parseType("agent"),
						this.handles[Math.floorMod(number, this.handles.length)]);
			});
			program.getJassNativeManager().createNative("Wait", (arguments, globalScope, triggerScope) -> {
				note("Wait", globalScope);
				globalScope.getCurrentThread().setSleeping(true);
				return null;
			});
			program.getJassNativeManager().createNative("Fail", (arguments, globalScope, triggerScope) -> {
				note("Fail", globalScope);
				if ((((IntegerJassValue) arguments.get(0)).getValue() % 9) == 7) {
					throw new IllegalStateException("failed as asked");
				}
				return BooleanJassValue.TRUE;
			});
			new SmashJassParser(new StringReader(script)).scanAndParse("made.j", program);
			program.initialize();
			this.scope = program.getGlobalScope();
			this.scope.setInstructionsJoined(joined);
		}

		private void note(final String what, final GlobalScope globalScope) {
			// with the text an error here would have
			this.seen.add(what + " " + place(globalScope.getCurrentThread())
					+ new JassException(globalScope, " said", null).getMessage());
		}

		JassThread start(final String function) {
			return this.scope.createThread(this.scope.getUserFunctionInstructionPtr(function),
					TriggerExecutionScope.EMPTY);
		}

		/** Runs the thread to its end, waking it whenever it waits. */
		String run(final JassThread thread) {
			this.scope.queueThread(thread);
			for (int i = 0; (i < 1000) && !this.scope.runThreads(); i++) {
				this.seen.add("waits " + place(thread));
				thread.setSleeping(false);
			}
			this.seen.add("ends " + thread.isHalted() + " " + place(thread));
			for (final GlobalScopeAssignable global : this.scope.getIndexedGlobals()) {
				final JassValue value = global.getValue();
				if (value instanceof ArrayJassValue) {
					for (int i = 0; i < 8; i++) {
						this.seen.add(text(((ArrayJassValue) value).get(i)));
					}
				}
				else {
					this.seen.add(global.isUninitialized() + " " + text(value));
				}
			}
			return String.join("\n", this.seen);
		}
	}

	private static String place(final JassThread thread) {
		final StringBuilder place = new StringBuilder("at " + thread.instructionPtr + " ops " + thread.opCount);
		for (JassStackFrame frame = thread.stackFrame; frame != null; frame = frame.stackBase) {
			place.append(" / ").append(frame.functionNameMetaData == null ? "-" : frame.functionNameMetaData.getName())
					.append(" line ").append(frame.debugLineNo).append(" back to ")
					.append(frame.returnAddressInstructionPtr);
			for (final JassValue value : frame.contents) {
				place.append(' ').append(text(value));
			}
		}
		return place.toString();
	}

	private static String text(final JassValue value) {
		if (value instanceof IntegerJassValue) {
			return "i" + ((IntegerJassValue) value).getValue();
		}
		if (value instanceof RealJassValue) {
			return "r" + Double.doubleToRawLongBits(((RealJassValue) value).getValue());
		}
		if (value instanceof BooleanJassValue) {
			return "b" + ((BooleanJassValue) value).getValue();
		}
		if (value instanceof StringJassValue) {
			return "s" + ((StringJassValue) value).getValue();
		}
		if (value instanceof HandleJassValue) {
			return "h" + ((HandleJassValue) value).getJavaValue();
		}
		return value == null ? "null" : value.getClass().getSimpleName();
	}

	/** Makes functions of everything the joined instructions are made of; what they do may fail, but always the same. */
	private static final class Maker {
		private final Random random;
		private final StringBuilder out = new StringBuilder(DECLARATIONS);
		private int functions;
		private int loops;

		Maker(final long seed) {
			this.random = new Random(seed);
		}

		private String one(final String... choices) {
			return choices[this.random.nextInt(choices.length)];
		}

		String integer(final int depth) {
			if (depth == 0) {
				return one("i", "x", "gI", "7", "0", "2", "gInts[2]", "'hfoo'");
			}
			switch (this.random.nextInt(9)) {
			case 0:
				return "(" + integer(depth - 1) + one(" + ", " - ", " * ") + integer(depth - 1) + ")";
			case 1:
				return "(" + integer(depth - 1) + " / " + one("3", "2", integer(depth - 1)) + ")";
			case 2:
				return "Mark(" + integer(depth - 1) + ", " + real(depth - 1) + ")";
			case 3:
				return this.functions == 0 ? "5"
						: "I" + this.random.nextInt(this.functions) + "(" + integer(depth - 1) + ", " + real(depth - 1) + ")";
			case 4:
				return "gInts[Mark(" + this.random.nextInt(8) + ", 0)]";
			case 5:
				return "-" + integer(0);
			case 6:
				// may not be set yet, which ends the thread
				return this.random.nextInt(40) == 0 ? one("gJ", "u") : "1";
			default:
				return integer(0);
			}
		}

		String real(final int depth) {
			if (depth == 0) {
				return one("r", "gR", "0.25", "3", "i");
			}
			switch (this.random.nextInt(4)) {
			case 0:
				return "(" + real(depth - 1) + one(" + ", " - ", " * ") + real(depth - 1) + ")";
			case 1:
				return this.functions == 0 ? "2.5"
						: "R" + this.random.nextInt(this.functions) + "(" + integer(depth - 1) + ", " + real(depth - 1) + ")";
			default:
				return real(0);
			}
		}

		String condition(final int depth) {
			switch (this.random.nextInt(depth == 0 ? 3 : 6)) {
			case 0:
				return "gB";
			case 1:
				return integer(0) + one(" < ", " == ", " >= ", " != ") + integer(0);
			case 2:
				return "h == null";
			case 3:
				return "(" + condition(depth - 1) + one(" and ", " or ") + condition(depth - 1) + ")";
			case 4:
				return "Fail(" + integer(0) + ")";
			default:
				return "not " + condition(0);
			}
		}

		void statements(final String indent, final int depth) {
			for (int i = 0, n = 1 + this.random.nextInt(5); i < n; i++) {
				this.out.append(indent);
				switch (this.random.nextInt(depth == 0 ? 10 : 13)) {
				case 0:
					this.out.append("set gI = " + integer(2));
					break;
				case 1:
					this.out.append("set x = " + integer(2));
					break;
				case 2:
					this.out.append("set r = " + one(real(2), integer(1)));
					break;
				case 3:
					this.out.append("set gR = " + one(real(2), integer(1)));
					break;
				case 4:
					this.out.append("set " + one("h", "gH") + " = " + one("null", "h", "gH", "Give(" + integer(1) + ")"));
					break;
				case 5:
					this.out.append("set gInts[" + this.random.nextInt(8) + "] = " + integer(2));
					break;
				case 6:
					this.out.append(one("call Wait()", "call Mark(1, 2)", "set gB = " + condition(1)));
					break;
				case 7:
					this.out.append(this.functions == 0 ? "set x = 4"
							: "call " + one("I", "R", "H", "N") + this.random.nextInt(this.functions) + "(" + integer(1)
									+ ", " + real(1) + ")");
					break;
				case 8:
					this.out.append(one("set u = 1", "set gJ = 2", "set gS = gS + \"a\"", "set gS = null"));
					break;
				case 9:
					this.out.append("set gB = " + condition(2));
					break;
				case 10:
				case 11:
					this.out.append("if " + condition(2) + " then\n");
					statements(indent + "    ", depth - 1);
					if (this.random.nextBoolean()) {
						this.out.append(indent + "else\n");
						statements(indent + "    ", depth - 1);
					}
					this.out.append(indent + "endif");
					break;
				default:
					final String counter = "l" + (this.loops++ % 3);
					this.out.append("set " + counter + " = 0\n" + indent + "loop\n" + indent + "    set " + counter + " = "
							+ counter + " + 1\n" + indent + "    exitwhen " + counter + " > 3\n");
					statements(indent + "    ", 0);
					this.out.append(indent + "endloop");
					break;
				}
				this.out.append('\n');
			}
		}

		private void function(final String name, final String type, final String result) {
			this.out.append("function " + name + this.functions + " takes integer i, real r returns " + type + "\n" //
					+ "    local integer x = " + one("1", "i") + "\n    local integer u\n    local integer l0\n" //
					+ "    local integer l1\n    local integer l2\n    local agent h = " + one("null", "gH") + "\n");
			statements("    ", 2);
			if (result != null) {
				this.out.append("    return " + result + "\n");
			}
			this.out.append("endfunction\n");
		}

		String script() {
			for (int i = 0; i < FUNCTIONS; i++) {
				// a function may return a handle as a number, a number's bits as a real and a number as a handle
				function("I", "integer", one(integer(2), "h", "r"));
				function("R", "real", one(real(2), "i"));
				function("H", "agent", one("h", "null", "gH", "i"));
				function("N", "nothing", null);
				this.functions++;
			}
			for (final String function : new String[] { "I", "R", "H", "N" }) {
				this.out.append("function Start" + function + " takes nothing returns nothing\n    call " + function
						+ (FUNCTIONS - 1) + "(" + this.random.nextInt(9) + ", 0.5)\nendfunction\n");
			}
			return this.out.toString();
		}
	}

	@Test
	void madeUpFunctionsDoTheSame() throws Exception {
		int waits = 0;
		int halts = 0;
		int longest = 0;
		for (int seed = 0; seed < 400; seed++) {
			final String script = new Maker(seed).script();
			for (final String function : new String[] { "StartI", "StartR", "StartH", "StartN" }) {
				final World single = new World(script, false);
				final World joined = new World(script, true);
				final String expected = single.run(single.start(function));
				assertEquals(expected, joined.run(joined.start(function)),
						() -> function + " of\n" + script);
				waits += expected.contains("waits ") ? 1 : 0;
				halts += expected.contains("ends true") ? 1 : 0;
				longest = Math.max(longest, single.seen.size());
			}
		}
		System.out.println("Made-up scripts: " + waits + " waited, " + halts + " stopped, longest " + longest);
		assertTrue(waits > 300, "with a wait: " + waits);
		assertTrue((halts > 100) && (halts < 1200), "stopped: " + halts);
		assertTrue(longest > 100, "longest: " + longest);
	}

	/** A script whose run has joined instructions of every kind, short enough to stop at each place of it. */
	private static final String EVERY_KIND = DECLARATIONS + String.join("\n", //
			"function Id takes agent h returns integer", //
			"    return h", //
			"endfunction", //
			"function Handle takes nothing returns agent", //
			"    return gH", //
			"endfunction", //
			"function Real takes integer i, real r returns real", //
			"    local real x = i", //
			"    set gR = x", //
			"    return r + x", //
			"endfunction", //
			"function Start takes nothing returns nothing", //
			"    local integer x = 1", //
			"    local real r", //
			"    set gI = x", //
			"    set x = gI + 4", //
			"    set gH = Give(2)", //
			"    set gR = 5", //
			"    set r = Real(x, 2)", //
			"    if gB then", //
			"        set gInts[x] = Mark(Id(Handle()), r)", //
			"    endif", //
			"    call Wait()", //
			"    set gS = \"end\"", //
			"endfunction", //
			"");

	/** Runs so many single instructions, as a thread that came to that place before the next one is joined. */
	private static void step(final World world, final JassThread thread, final int steps) {
		final List<JassInstruction> program = world.scope.getInstructions();
		for (int i = 0; i < steps; i++) {
			final JassInstruction instruction = program.get(thread.instructionPtr++);
			if (thread.countOps(instruction.opCost())) {
				instruction.run(thread);
			}
		}
	}

	@Test
	void aThreadGoesOnFromEveryPlace() throws Exception {
		final World whole = new World(EVERY_KIND, false);
		final String expected = whole.run(whole.start("Start"));
		assertTrue(expected.contains("ends false") && expected.contains("waits "), expected);
		// Mark and Give ask for the running thread: up to the first of them by hand
		final int until = 14;
		for (int steps = 0; steps < until; steps++) {
			final World world = new World(EVERY_KIND, true);
			final JassThread thread = world.start("Start");
			step(world, thread, steps);
			assertEquals(expected, world.run(thread), "after " + steps);
		}
	}

	@Test
	void theOperationLimitStopsAtTheSamePlace() throws Exception {
		int stopped = 0;
		for (int left = 1; left < 120; left++) {
			final String[] seen = new String[2];
			for (int joined = 0; joined < 2; joined++) {
				final World world = new World(EVERY_KIND, joined == 1);
				final JassThread thread = world.start("Start");
				thread.opCount = JassSettings.OP_LIMIT - left;
				seen[joined] = world.run(thread);
			}
			assertEquals(seen[0], seen[1], left + " left");
			stopped += seen[0].contains("ends true") ? 1 : 0;
		}
		assertTrue((stopped > 40) && (stopped < 119), "stopped: " + stopped);
	}

	@Test
	void aThreadThatWaitsAtTheLimitGoesOnAtTheSamePlace() throws Exception {
		for (int left = 1; left < 120; left++) {
			final String[] seen = new String[2];
			for (int joined = 0; joined < 2; joined++) {
				final World world = new World(EVERY_KIND, joined == 1);
				world.scope.setOperationLimitWait(thread -> thread.setSleeping(true));
				final JassThread thread = world.start("Start");
				thread.opCount = JassSettings.OP_LIMIT - left;
				seen[joined] = world.run(thread);
				assertTrue(seen[joined].contains("ends false"), seen[joined]);
			}
			assertEquals(seen[0], seen[1], left + " left");
		}
	}

	@Test
	void theProgramKeepsItsSingleInstructions() throws Exception {
		final World world = new World(EVERY_KIND, true);
		final List<JassInstruction> before = new ArrayList<>(world.scope.getInstructions());
		world.run(world.start("Start"));
		assertEquals(before.size(), world.scope.getInstructions().size());
		for (int i = 0; i < before.size(); i++) {
			assertSame(before.get(i), world.scope.getInstructions().get(i));
		}
	}
}
