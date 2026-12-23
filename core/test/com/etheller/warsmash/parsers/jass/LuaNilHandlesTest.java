package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.JassValueVisitor;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.CodeJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A Lua script that hands a native nil for a handle or a function gets what a JASS script gets for null: every
 * registered native that takes one is called from both, and has to receive the same arguments, to do the same with them
 * and to give the script the same value.
 */
@NoSurvivedErrors.Expected("Natives called in a world without data, map or interface")
class LuaNilHandlesTest {
	private static final int ARGUMENTS = 30;

	/** Learns the types of a native's parameters from how it reads them. */
	private static final class Probe extends AbstractList<JassValue> {
		final HandleJassType handle;
		final Object[] objects = new Object[ARGUMENTS];
		final String[] types = new String[ARGUMENTS];
		int size;
		int lastObject = -1;

		Probe(final HandleJassType handle) {
			this.handle = handle;
			Arrays.fill(this.objects, new Object());
		}

		@Override
		public int size() {
			return ARGUMENTS;
		}

		@Override
		public JassValue get(final int index) {
			if (index >= ARGUMENTS) {
				throw new IndexOutOfBoundsException();
			}
			this.size = Math.max(this.size, index + 1);
			return new JassValue() {
				@Override
				public <TYPE> TYPE visit(final JassValueVisitor<TYPE> visitor) {
					return read(index, visitor);
				}
			};
		}

		private <TYPE> TYPE read(final int index, final JassValueVisitor<TYPE> visitor) {
			if (visitor instanceof IntegerJassValueVisitor) {
				this.types[index] = "integer";
				return visitor.accept(IntegerJassValue.of(0));
			}
			if (visitor instanceof RealJassValueVisitor) {
				this.types[index] = "real";
				return visitor.accept(RealJassValue.of(0));
			}
			if (visitor instanceof StringJassValueVisitor) {
				this.types[index] = "string";
				return visitor.accept(StringJassValue.of(""));
			}
			if (visitor instanceof BooleanJassValueVisitor) {
				this.types[index] = "boolean";
				return visitor.accept(BooleanJassValue.FALSE);
			}
			if (visitor instanceof CodeJassValueVisitor) {
				this.types[index] = "code";
				return null;
			}
			if (visitor instanceof ObjectJassValueVisitor) {
				this.types[index] = "handle";
				this.lastObject = index;
			}
			return visitor.accept(new HandleJassValue(this.handle, this.objects[index]));
		}
	}

	private static List<String> parameterTypes(final JassFunction code, final HandleJassType handle,
			final GlobalScope scope) {
		final Probe probe = new Probe(handle);
		for (int attempt = 0; attempt < 20; attempt++) {
			try {
				code.call(probe, scope, TriggerExecutionScope.EMPTY);
				break;
			}
			catch (final ClassCastException e) {
				final Matcher matcher = NativeNullHandlesTest.CAST.matcher(String.valueOf(e.getMessage()));
				if (!matcher.find() || !matcher.group(1).equals("java.lang.Object") || (probe.lastObject < 0)) {
					break;
				}
				try {
					probe.objects[probe.lastObject] = NativeNullHandlesTest.instanceOf(Class.forName(matcher.group(2)));
				}
				catch (final ClassNotFoundException missing) {
					break;
				}
			}
			catch (final Throwable e) {
				break;
			}
		}
		final List<String> types = new ArrayList<>();
		for (int i = 0; i < probe.size; i++) {
			types.add(probe.types[i] == null ? "handle" : probe.types[i]);
		}
		// What it reads after a value the probe could not give.
		while (types.size() < ARGUMENTS) {
			final List<JassValue> nothing = new ArrayList<>();
			for (final String type : types) {
				nothing.add(type.equals("handle") ? handle.getNullValue()
						: type.equals("code") ? null
								: type.equals("integer") ? IntegerJassValue.ZERO
										: type.equals("real") ? RealJassValue.of(0)
												: type.equals("string") ? StringJassValue.of("") : BooleanJassValue.FALSE);
			}
			try {
				code.call(nothing, scope, TriggerExecutionScope.EMPTY);
				break;
			}
			catch (final IndexOutOfBoundsException e) {
				if (!String.valueOf(e.getMessage()).startsWith("Index " + types.size() + " out of bounds")) {
					break;
				}
				types.add("integer");
			}
			catch (final Throwable e) {
				break;
			}
		}
		return types;
	}

	/** What a native was given and gave back, as the native sees it. */
	private static final class Calls {
		final Map<String, String> last = new HashMap<>();
		/** The value for the script, in words both scripts have. */
		final Map<String, String> result = new HashMap<>();

		JassFunction recording(final String name, final JassFunction code) {
			return (arguments, scope, triggerScope) -> {
				final StringBuilder text = new StringBuilder();
				for (final JassValue argument : arguments) {
					text.append(describe(argument)).append(", ");
				}
				try {
					final JassValue value = code.call(arguments, scope, triggerScope);
					this.result.put(name, forScript(value));
					this.last.put(name, text + "-> " + (value == null ? "no value" : describe(value)));
					return value;
				}
				catch (final RuntimeException e) {
					this.last.put(name, text + "-> " + e.getClass().getSimpleName() + ' '
							+ String.valueOf(e.getMessage()).split("\n")[0]);
					throw e;
				}
			};
		}

		private static String describe(final JassValue value) {
			if (value == null) {
				return "null";
			}
			if (value instanceof HandleJassValue) {
				final Object object = ((HandleJassValue) value).getJavaValue();
				return ((HandleJassValue) value).getType().getName() + ' '
						+ (object == null ? "null" : object.getClass().getSimpleName());
			}
			if (value instanceof CodeJassValue) {
				return "code";
			}
			return value.getClass().getSimpleName() + ' '
					+ (value instanceof StringJassValue ? ((StringJassValue) value).getValue() : value.toString());
		}

		private static String forScript(final JassValue value) {
			if (value instanceof HandleJassValue) {
				return ((HandleJassValue) value).getJavaValue() == null ? "nil" : "userdata";
			}
			if (value instanceof BooleanJassValue) {
				return "boolean";
			}
			if (value instanceof CodeJassValue) {
				return ((CodeJassValue) value).isNull() ? "nil" : "function";
			}
			return value == null ? "nil" : value instanceof StringJassValue ? "string" : "number";
		}
	}

	/** Natives that make an object of the code of a trigger give a Lua script one for nil too, as the game's Lua does. */
	private static final List<String> OBJECT_WITHOUT_CODE = Arrays.asList("Condition", "Filter", "TriggerAddAction",
			"TriggerAddCondition");

	@Test
	void nativesTakeNilAsNull() throws Exception {
		final JassProgram program = NativeNullHandlesTest.registerNatives();
		final GlobalScope scope = program.getGlobalScope();
		scope.registerHandleType("equipmentType");
		scope.registerHandleType("itemTag");
		final HandleJassType handle = scope.getHandleType("handle");
		final JassNativeManager manager = program.getJassNativeManager();
		final Map<String, List<String>> natives = new TreeMap<>();
		final Calls calls = new Calls();
		final StringBuilder script = new StringBuilder();
		final StringBuilder functions = new StringBuilder("globals\n    handle nothingHandle = null\nendglobals\n");
		for (final String name : new ArrayList<>(manager.getUndeclaredNativeNames())) {
			final JassFunction code = manager.getUndeclaredNative(name);
			final List<String> types = parameterTypes(code, handle, scope);
			if (!types.contains("handle") && !types.contains("code")) {
				continue;
			}
			natives.put(name, types);
			manager.createNative(name, calls.recording(name, code));
			script.append("native ").append(name).append(" takes ");
			final StringBuilder literals = new StringBuilder();
			final StringBuilder variables = new StringBuilder();
			for (int i = 0; i < types.size(); i++) {
				final String separator = i == 0 ? "" : ", ";
				final String type = types.get(i);
				script.append(separator).append(type).append(" p").append(i);
				literals.append(separator).append(value(type, "null"));
				variables.append(separator).append(value(type, type.equals("code") ? "null" : "nothingHandle"));
			}
			script.append(" returns handle\n");
			functions.append("function Literal_" + name + " takes nothing returns nothing\n    call " + name + "("
					+ literals + ")\nendfunction\n");
			functions.append("function Variable_" + name + " takes nothing returns nothing\n    call " + name + "("
					+ variables + ")\nendfunction\n");
		}
		new SmashJassParser(new StringReader(script.toString() + functions)).scanAndParse("nil.j", program);
		program.initialize();

		final List<String> different = new ArrayList<>();
		final List<String> table = new ArrayList<>();
		try (LuaEnvironment lua = new LuaEnvironment(scope, host())) {
			for (final Map.Entry<String, List<String>> entry : natives.entrySet()) {
				final String name = entry.getKey();
				// Once before, as a native may do something only the first time.
				runJass(scope, calls, "Literal_" + name, name);
				final String literal = runJass(scope, calls, "Literal_" + name, name);
				final String variable = runJass(scope, calls, "Variable_" + name, name);
				final String nil = runLua(lua, scope, calls, name, entry.getValue(), false);
				final String omitted = runLua(lua, scope, calls, name, entry.getValue(), true);
				final String inJass = calls.result.get(name);
				final String inLua = calls.result.containsKey(name) ? resultType(lua) : null;
				String difference = null;
				if (!literal.equals(variable) || !literal.equals(nil) || !literal.equals(omitted)) {
					difference = literal + " | " + variable + " | " + nil + " | " + omitted;
				}
				else if ((inJass != null) && !inJass.equals(inLua) && !(OBJECT_WITHOUT_CODE.contains(name)
						&& "nil".equals(inJass) && "userdata".equals(inLua))) {
					difference = "the script reads " + inJass + " | " + inLua;
				}
				table.add(name + entry.getValue() + " : " + literal + " : " + inJass + " / " + inLua);
				if (difference != null) {
					different.add(name + entry.getValue() + ": " + difference);
				}
			}
		}
		final String report = System.getenv("NATIVEFUZZ_REPORT");
		if (report != null) {
			try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Paths.get(report)))) {
				table.forEach(out::println);
				out.println("DIFFERENT " + different.size());
				different.forEach(out::println);
			}
		}
		assertTrue(natives.size() > 500, natives.size() + " natives");
		assertEquals(Collections.emptyList(), different);
	}

	private static String value(final String type, final String none) {
		switch (type) {
		case "integer":
			return "0";
		case "real":
			return "0.0";
		case "string":
			return "\"\"";
		case "boolean":
			return "false";
		default:
			return none;
		}
	}

	private static String runJass(final GlobalScope scope, final Calls calls, final String function,
			final String name) {
		calls.last.remove(name);
		calls.result.remove(name);
		final JassThread thread = scope.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY);
		scope.runThreadUntilCompletion(thread);
		return calls.last.get(name);
	}

	/** Calls it from the function of a thread, as a map's script does. */
	private static String runLua(final LuaEnvironment lua, final GlobalScope scope, final Calls calls, final String name,
			final List<String> types, final boolean omit) {
		int given = types.size();
		while (omit && (given > 0) && (types.get(given - 1).equals("handle") || types.get(given - 1).equals("code"))) {
			given--;
		}
		final StringBuilder arguments = new StringBuilder();
		for (int i = 0; i < given; i++) {
			arguments.append(i == 0 ? "" : ", ").append(value(types.get(i), "nil"));
		}
		calls.last.remove(name);
		calls.result.remove(name);
		lua.run("function call() result = nil result = " + name + "(" + arguments + ") end", "=nil");
		final JassThread thread = scope.createThread(lua.getGlobalFunction("call"), TriggerExecutionScope.EMPTY);
		scope.runThreadUntilCompletion(thread);
		return calls.last.get(name);
	}

	private static String resultType(final LuaEnvironment lua) {
		lua.run("kind = type(result)", "=nil");
		lua.getLuaState().getGlobal("kind");
		final String kind = lua.getLuaState().toStringValue(-1);
		lua.getLuaState().pop(1);
		return kind;
	}

	private static LuaEnvironment.Host host() {
		return new LuaEnvironment.Host() {
			@Override
			public LuaRandomSource random() {
				return () -> 4;
			}

			@Override
			public void print(final String text) {
			}

			@Override
			public double gameSeconds() {
				return 0;
			}

			@Override
			public long startTimeSeconds() {
				return 1_000_000;
			}
		};
	}
}
