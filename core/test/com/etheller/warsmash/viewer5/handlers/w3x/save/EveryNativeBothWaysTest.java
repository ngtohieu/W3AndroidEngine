package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.JassValueVisitor;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.CodeJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;

/**
 * Every native the engine has code for, called by a script played as JASS and written out as Lua with ordinary values,
 * with nothing, with numbers out of range, with empty and long texts and with handles of another kind. There is no list
 * of the natives here: what each takes is what it reads when it is called in a game that is thrown away afterwards.
 */
@NoSurvivedErrors.Expected("Natives called with everything they cannot use")
class EveryNativeBothWaysTest {
	private static final int IN_A_STEP = 60;
	/**
	 * The way the calls are made, what the tests themselves give scripts, FourCC, which JASS does not have and a Lua
	 * script gets from the game's helper file, and what tells the time of the day.
	 */
	private static final Set<String> LEFT_OUT = new HashSet<>(Arrays.asList("ExecuteFunc", "Say", "LocalValue", "Transform", "Board",
			"MakeIllusion", "NewDialog", "NewButton", "NewSound", "PlaySound", "FourCC", "JNGetLocalDateTime", "JNGetLocalUnixTime",
			"JNServerTime", "JNServerUnixTime",
			// the switch of the model cinematics belongs to the viewer, which is not saved here
			"BlzSetCinematicEnabledDE"));
	/** Calls that make a text or a table of the size they are given, until the memory is full. */
	private static final Set<String> TOO_LARGE = new HashSet<>(Arrays.asList("R4_R2SW"));
	private static final Pattern CAST = Pattern.compile("class (\\S+) cannot be cast to class (\\S+)");

	/** A handle of each kind and how a script makes it. */
	private static final Map<String, String> MADE = new LinkedHashMap<>();
	static {
		for (final String[] kind : HandlesUsedAgainTest.KINDS) {
			MADE.put(kind[0], kind[1]);
		}
		MADE.put("player", "Player(0)");
		MADE.put("conditionfunc", "Condition(function Count)");
		MADE.put("hashtable", "InitHashtable()");
	}

	private static final class Signature {
		final String name;
		final TreeMap<Integer, String> types = new TreeMap<>();
		String returns;

		Signature(final String name) {
			this.name = name;
		}

		int count() {
			return this.types.isEmpty() ? 0 : this.types.lastKey() + 1;
		}

		String type(final int index) {
			return this.types.getOrDefault(index, "integer");
		}

		String declaration() {
			final StringBuilder text = new StringBuilder("native ").append(this.name).append(" takes ");
			for (int i = 0; i < count(); i++) {
				text.append(i == 0 ? "" : ", ").append(type(i)).append(" p").append(i);
			}
			return text.append(count() == 0 ? "nothing" : "").append(" returns ").append(this.returns).append('\n').toString();
		}
	}

	/** Reads as whatever the native asks for, and notes what that was. */
	private static final class Asked implements JassValue {
		private final int index;
		private final Signature signature;
		private final Map<String, HandleJassValue> handles;
		private final Map<Integer, String> chosen;
		private int[] lastObject;

		Asked(final int index, final Signature signature, final Map<String, HandleJassValue> handles,
				final Map<Integer, String> chosen, final int[] lastObject) {
			this.index = index;
			this.signature = signature;
			this.handles = handles;
			this.chosen = chosen;
			this.lastObject = lastObject;
		}

		@Override
		public <T> T visit(final JassValueVisitor<T> visitor) {
			final Object asked = visitor;
			if (asked instanceof IntegerJassValueVisitor) {
				return as("integer", visitor, IntegerJassValue.of(1));
			}
			if (asked instanceof RealJassValueVisitor) {
				return as("real", visitor, RealJassValue.of(1));
			}
			if (asked instanceof BooleanJassValueVisitor) {
				return as("boolean", visitor, BooleanJassValue.TRUE);
			}
			if (asked instanceof StringJassValueVisitor) {
				return as("string", visitor, StringJassValue.of("a"));
			}
			if (asked instanceof CodeJassValueVisitor) {
				this.signature.types.put(this.index, "code");
				return null;
			}
			this.lastObject[0] = this.index;
			final String kind = this.chosen.computeIfAbsent(this.index, key -> "unit");
			this.signature.types.put(this.index, kind);
			return this.handles.get(kind).visit(visitor);
		}

		private <T> T as(final String type, final JassValueVisitor<T> visitor, final JassValue value) {
			this.signature.types.put(this.index, type);
			return value.visit(visitor);
		}
	}

	/** Holds one handle of each kind in the variables h_kind. */
	private static String holding(final boolean withFrames) {
		final StringBuilder text = new StringBuilder("globals\nhashtable table = null\nunit walker = null\nmultiboard board = null\n"
				+ "trigger host = null\nconditionfunc counting = null\ntimer clock = null\nrect place = null\ninteger counter = 0\n");
		for (final String kind : MADE.keySet()) {
			if (withFrames || !kind.equals("framehandle")) {
				text.append(kind).append(" h_").append(kind).append(" = null\n");
			}
		}
		text.append("endglobals\nfunction Count takes nothing returns boolean\nset counter = counter + 1\nreturn true\nendfunction\n")
				.append("function Work takes nothing returns nothing\nset counter = counter + 1\nendfunction\n")
				.append("function Again takes nothing returns nothing\nset table = InitHashtable()\n")
				.append("set board = CreateMultiboard()\nset host = CreateTrigger()\nset counting = Condition(function Count)\n")
				.append("set clock = CreateTimer()\nset place = Rect(1000, 1000, 1200, 1200)\n")
				.append("set walker = CreateUnit(Player(0), 'x001', 900, 900, 0)\nendfunction\n");
		for (final Map.Entry<String, String> kind : MADE.entrySet()) {
			if (!withFrames && kind.getKey().equals("framehandle")) {
				continue;
			}
			final String variable = "set h_" + kind.getKey() + " = ";
			text.append("function Make_").append(kind.getKey()).append(" takes nothing returns nothing\n");
			switch (kind.getKey()) {
			case "unit":
				// else thousands of them would look for a place at the same point
				text.append("call RemoveUnit(h_unit)\n").append(variable).append(kind.getValue()).append('\n');
				break;
			case "button":
				text.append("call Make_dialog()\n").append(variable).append("DialogAddButton(h_dialog, \"7\", 0)\n");
				break;
			case "questitem":
				text.append("call Make_quest()\n").append(variable).append("QuestCreateItem(h_quest)\n");
				break;
			case "event":
				text.append("call Make_trigger()\n").append(variable)
						.append("TriggerRegisterTimerEvent(h_trigger, 70, false)\n");
				break;
			case "triggeraction":
				text.append(variable).append("TriggerAddAction(host, function Work)\n");
				break;
			default:
				text.append(variable).append(kind.getValue()).append('\n');
			}
			text.append("endfunction\n");
		}
		return text.toString();
	}

	private static String declarationsOf(final Set<String> known) {
		final StringBuilder kept = new StringBuilder();
		for (final String line : (HandlesUsedAgainTest.declarations()).split("\n")) {
			if (line.startsWith("type ") || line.startsWith("native ")) {
				final String name = line.split(" ")[1];
				if (known.add(name)) {
					kept.append(line).append('\n');
				}
			}
		}
		return kept.toString();
	}

	private static SameScriptBothWays.Told told(final String script) {
		return new SameScriptBothWays.Told(script);
	}

	/** Made anew from time to time, as natives destroy what they are given. */
	private static final class Scratch {
		final ContinuedGame game;
		final Map<String, HandleJassValue> handles = new LinkedHashMap<>();

		Scratch(final Map<String, String> enums) throws IOException {
			final Set<String> known = new HashSet<>();
			final StringBuilder script = new StringBuilder(declarationsOf(known));
			for (final String type : missingTypes) {
				if (!BUILT_IN.contains(type) && known.add(type)) {
					script.append("type ").append(type).append(" extends handle\n");
				}
			}
			script.append(holding(false));
			script.append("function main takes nothing returns nothing\ncall Again()\n");
			for (final String kind : MADE.keySet()) {
				if (!kind.equals("framehandle")) {
					script.append("call Make_").append(kind).append("()\n");
				}
			}
			this.game = new ContinuedGame(told(script.append("endfunction\n").toString()));
			this.game.playTo(1);
			final GlobalScope globals = this.game.game.getGlobalScope();
			for (final String kind : MADE.keySet()) {
				if (!kind.equals("framehandle")) {
					this.handles.put(kind, (HandleJassValue) globals.getGlobal("h_" + kind));
				}
			}
			for (final String name : natives()) {
				if (name.startsWith("Convert")) {
					final JassValue value;
					try {
						value = code(name).call(Collections.singletonList(IntegerJassValue.of(1)), globals,
								TriggerExecutionScope.EMPTY);
					}
					catch (final RuntimeException e) {
						noteMissingType(e);
						continue;
					}
					if (value instanceof HandleJassValue) {
						final String type = ((HandleJassValue) value).getType().getName();
						if (this.handles.putIfAbsent(type, (HandleJassValue) value) == null) {
							enums.put(type, name);
						}
					}
				}
			}
		}

		Set<String> natives() {
			return this.game.program.getJassNativeManager().getUndeclaredNativeNames();
		}

		JassFunction code(final String name) {
			return this.game.program.getJassNativeManager().getUndeclaredNative(name);
		}
	}

	/** The types the natives want a script to have declared, found as they ask for them. */
	private static final Set<String> missingTypes = new TreeSet<>();

	private static void noteMissingType(final Throwable failure) {
		final Matcher unknown = Pattern.compile("Unknown type: (\\w+)").matcher(String.valueOf(failure.getMessage()));
		if (unknown.find()) {
			missingTypes.add(unknown.group(1));
		}
	}

	private static Signature read(final Scratch scratch, final String name) {
		final Signature signature = new Signature(name);
		final Map<Integer, String> chosen = new HashMap<>();
		final Set<String> tried = new HashSet<>();
		for (int attempt = 0; attempt < 12; attempt++) {
			final int[] lastObject = { -1 };
			final List<JassValue> arguments = new AbstractList<JassValue>() {
				@Override
				public JassValue get(final int index) {
					signature.types.putIfAbsent(index, "integer");
					return new Asked(index, signature, scratch.handles, chosen, lastObject);
				}

				@Override
				public int size() {
					return 20;
				}
			};
			try {
				final JassValue result = scratch.code(name).call(arguments, scratch.game.game.getGlobalScope(),
						TriggerExecutionScope.EMPTY);
				signature.returns = typeOf(result);
				return named(signature, scratch.handles.keySet());
			}
			catch (final ClassCastException e) {
				final Matcher cast = CAST.matcher(String.valueOf(e.getMessage()));
				if ((lastObject[0] < 0) || !cast.find()) {
					break;
				}
				final String kind = fitting(scratch.handles, cast.group(2), cast.group(1), chosen, lastObject, tried);
				if (kind == null) {
					break;
				}
			}
			catch (final RuntimeException | Error e) {
				noteMissingType(e);
				break;
			}
		}
		signature.returns = "nothing";
		return named(signature, scratch.handles.keySet());
	}

	/** A handle the native took without minding what it was is of the kind the native is named after, if it is. */
	private static Signature named(final Signature signature, final Set<String> handles) {
		final Set<String> kinds = new TreeSet<>(handles);
		kinds.addAll(missingTypes);
		String longest = "";
		for (final String kind : kinds) {
			if (signature.name.toLowerCase(Locale.ROOT).contains(kind) && (kind.length() > longest.length())) {
				longest = kind;
			}
		}
		for (final Map.Entry<Integer, String> type : signature.types.entrySet()) {
			if (type.getValue().equals("unit") && !longest.isEmpty() && !signature.name.toLowerCase(Locale.ROOT)
					.contains("unit" + longest) && ((type.getKey() > 0) || signature.name.startsWith("Destroy"))) {
				type.setValue(longest);
			}
			else if (type.getValue().equals("unit") && signature.name.startsWith("Destroy")
					&& !signature.name.contains("Unit")) {
				// A kind there is no handle of here: all that can be given is nothing.
				type.setValue(signature.name.substring("Destroy".length()).toLowerCase(Locale.ROOT));
				missingTypes.add(type.getValue());
			}
		}
		return signature;
	}

	/** The natives the engine's own script file declares. */
	private static Map<String, Signature> declared() throws IOException {
		final Map<String, Signature> declared = new HashMap<>();
		File file = new File("resources/Scripts/abilitiesCommon.j");
		if (!file.exists()) {
			file = new File("..", file.getPath());
		}
		final Matcher line = Pattern.compile("(?m)^\\s*(?:constant\\s+)?native\\s+(\\w+)\\s+takes\\s+(.*?)\\s+returns\\s+(\\w+)")
				.matcher(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
		while (line.find()) {
			final Signature signature = new Signature(line.group(1));
			signature.returns = line.group(3);
			for (final String part : line.group(2).split(",")) {
				if (!part.trim().equals("nothing")) {
					signature.types.put(signature.types.size(), part.trim().split("\\s+")[0]);
				}
			}
			declared.put(signature.name, signature);
		}
		return declared;
	}

	/** Puts a handle of the class that was wanted where the one of the other class was given. */
	private static String fitting(final Map<String, HandleJassValue> handles, final String wanted, final String given,
			final Map<Integer, String> chosen, final int[] lastObject, final Set<String> tried) {
		int index = lastObject[0];
		for (final Map.Entry<Integer, String> one : chosen.entrySet()) {
			if (handles.get(one.getValue()).getJavaValue().getClass().getName().equals(given)) {
				index = one.getKey();
			}
		}
		for (final Map.Entry<String, HandleJassValue> handle : handles.entrySet()) {
			try {
				if (Class.forName(wanted).isInstance(handle.getValue().getJavaValue())
						&& tried.add(index + handle.getKey())) {
					chosen.put(index, handle.getKey());
					return handle.getKey();
				}
			}
			catch (final ClassNotFoundException e) {
				return null;
			}
		}
		return null;
	}

	private static String typeOf(final JassValue value) {
		if (value instanceof IntegerJassValue) {
			return "integer";
		}
		if (value instanceof RealJassValue) {
			return "real";
		}
		if (value instanceof BooleanJassValue) {
			return "boolean";
		}
		if (value instanceof StringJassValue) {
			return "string";
		}
		return (value instanceof HandleJassValue) && (((HandleJassValue) value).getType() != null)
				? ((HandleJassValue) value).getType().getName() : "nothing";
	}

	private static List<Signature> signatures(final Map<String, String> enums) throws IOException {
		int missing;
		do {
			missing = missingTypes.size();
			readAll(new HashMap<>());
		} while (missingTypes.size() > missing);
		return readAll(enums);
	}

	private static List<Signature> readAll(final Map<String, String> enums) throws IOException {
		final List<Signature> all = new ArrayList<>();
		Scratch scratch = new Scratch(enums);
		final Map<String, Signature> declared = declared();
		int count = 0;
		for (final String name : new TreeSet<>(scratch.natives())) {
			if (LEFT_OUT.contains(name)) {
				continue;
			}
			if (declared.containsKey(name)) {
				all.add(declared.get(name));
				missingTypes.addAll(all.get(all.size() - 1).types.values());
				continue;
			}
			if ((++count % 10) == 0) {
				scratch.game.close();
				scratch = new Scratch(new HashMap<>());
			}
			all.add(read(scratch, name));
		}
		scratch.game.close();
		return all;
	}

	/** How each round fills an argument of a type. */
	private static final List<Function<String, String>> ROUNDS = Arrays.asList(type -> {
		switch (type) {
		case "integer":
			return "1";
		case "real":
			return "1.5";
		case "string":
			return "\"a\"";
		case "boolean":
			return "true";
		default:
			return "function Count";
		}
	}, type -> {
		switch (type) {
		case "integer":
			return "0";
		case "real":
			return "0.0";
		case "boolean":
			return "false";
		default:
			return "null";
		}
	}, type -> {
		switch (type) {
		case "integer":
			return "2147483647";
		case "real":
			return "100000000000000000000.0";
		case "string":
			return "long";
		case "boolean":
			return "true";
		default:
			return "function Count";
		}
	}, type -> {
		switch (type) {
		case "integer":
			return "-1";
		case "real":
			return "-1";
		case "string":
			return "\"\"";
		case "boolean":
			return "false";
		default:
			return "function Work";
		}
	}, type -> {
		switch (type) {
		case "integer":
			return "'x001'";
		case "real":
			return "1000";
		case "string":
			return "\"\u00e4 %s\\\\\"";
		case "boolean":
			return "true";
		default:
			return "null";
		}
	});

	private static final Set<String> PLAIN = new HashSet<>(
			Arrays.asList("integer", "real", "string", "boolean", "code"));
	/** Types nobody has to declare. */
	private static final Set<String> BUILT_IN = new HashSet<>(
			Arrays.asList("integer", "real", "string", "boolean", "code", "handle", "nothing"));

	private static String said(final String returns, final String call) {
		switch (returns) {
		case "nothing":
		case "code":
			return "";
		case "integer":
			return "I2S(" + call + ")";
		case "real":
			return "R2S(" + call + ")";
		case "string":
			return "Text(" + call + ")";
		case "boolean":
			return "Truth(" + call + ")";
		default:
			return "I2S(GetHandleId(" + call + "))";
		}
	}

	private static String script(final List<Signature> natives, final Map<String, String> enums) {
		final Set<String> known = new HashSet<>();
		final StringBuilder declarations = new StringBuilder(declarationsOf(known));
		final Set<String> types = new TreeSet<>(enums.keySet());
		types.addAll(missingTypes);
		types.removeAll(BUILT_IN);
		for (final String type : types) {
			if (known.add(type)) {
				declarations.append("type ").append(type).append(" extends handle\n");
			}
		}
		final Map<String, String> loaders = new HashMap<>();
		for (final Signature signature : natives) {
			if (!BUILT_IN.contains(signature.returns) && known.add(signature.returns)) {
				declarations.append("type ").append(signature.returns).append(" extends handle\n");
			}
			if (known.add(signature.name)) {
				declarations.append(signature.declaration());
			}
			if (signature.name.matches("Load\\w+Handle")) {
				loaders.putIfAbsent(signature.returns, signature.name);
			}
		}
		final StringBuilder text = new StringBuilder(declarations).append(holding(false)).append(String.join("\n",
				"globals", "string long = \"\"", "integer batch = 0", "hashtable mixed = null", "endglobals",
				"function Truth takes boolean b returns string", "if b then", "return \"yes\"", "endif", "return \"no\"",
				"endfunction", "function Text takes string s returns string", "if s == null then", "return \"null\"", "endif",
				"return \"'\" + s + \"'\"", "endfunction", ""));
		final List<StringBuilder> batches = new ArrayList<>();
		int count = 0;
		for (final Signature signature : natives) {
			if ((count++ % IN_A_STEP) == 0) {
				batches.add(new StringBuilder());
			}
			final StringBuilder batch = batches.get(batches.size() - 1);
			final Set<String> kinds = new TreeSet<>(signature.types.values());
			for (int round = 0; round <= ROUNDS.size(); round++) {
				final boolean mixed = round == ROUNDS.size();
				final List<String> arguments = new ArrayList<>();
				boolean differs = !mixed && ((round == 0) || (signature.count() > 0));
				for (int i = 0; i < signature.count(); i++) {
					final String type = signature.type(i);
					if (PLAIN.contains(type)) {
						arguments.add(ROUNDS.get(mixed ? 0 : round).apply(type));
					}
					else if (mixed && loaders.containsKey(type)) {
						arguments.add(loaders.get(type) + "(mixed, " + (type.equals("group") ? 1 : 0) + ", 0)");
						differs = true;
					}
					else if (enums.containsKey(type)) {
						arguments.add(round == 1 ? "null" : enums.get(type) + "(" + new int[] { 1, 0, 9999, 0, 2, 1 }[round] + ")");
					}
					else {
						arguments.add((round == 1) || !MADE.containsKey(type) ? "null" : "h_" + type);
					}
				}
				if (!differs || TOO_LARGE.contains("R" + round + "_" + signature.name)) {
					continue;
				}
				final String name = "R" + round + "_" + signature.name;
				final String call = signature.name + "(" + String.join(", ", arguments) + ")";
				text.append("function ").append(name).append(" takes nothing returns nothing\n");
				for (final String kind : kinds) {
					if (MADE.containsKey(kind)) {
						text.append("call Make_").append(kind).append("()\n");
					}
				}
				final String returned = said(signature.returns, call);
				if (returned.isEmpty()) {
					text.append("call ").append(call).append("\ncall Say(\"").append(name).append("\")\n");
				}
				else {
					text.append("call Say(\"").append(name).append(" \" + ").append(returned).append(")\n");
				}
				text.append("endfunction\n");
				batch.append("call ExecuteFunc(\"").append(name).append("\")\n");
			}
		}
		for (int i = 0; i < batches.size(); i++) {
			text.append("function Batch").append(i).append(" takes nothing returns nothing\n").append(batches.get(i))
					.append("endfunction\n");
		}
		return text.append("function Next takes nothing returns nothing\ncall ExecuteFunc(\"Again\")\n"
				+ "call ExecuteFunc(\"Batch\" + I2S(batch))\nset batch = batch + 1\nendfunction\n"
				+ "function main takes nothing returns nothing\nloop\nexitwhen StringLength(long) > 3000\n"
				+ "set long = long + \"0123456789\"\nendloop\nset mixed = InitHashtable()\ncall Make_group()\ncall Make_timer()\n"
				+ "call SaveGroupHandle(mixed, 0, 0, h_group)\ncall SaveTimerHandle(mixed, 1, 0, h_timer)\n"
				+ "call TimerStart(CreateTimer(), 0.05, true, function Next)\nendfunction\n").toString();
	}

	@Test
	void everyNativeDoesTheSame() throws IOException {
		final Map<String, String> enums = new TreeMap<>();
		final List<Signature> natives = signatures(enums);
		final String script = script(natives, enums);
		SameScriptBothWays.assertAlike(() -> told(script), (natives.size() / IN_A_STEP) + 3, 9, 27);
	}
}
