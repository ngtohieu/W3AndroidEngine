package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.NoSurvivedErrors;

/**
 * The scripts call a native by the order of its arguments and the engine code reads them by number. Every native there
 * is, called in the small game and looked at in the sources, reads no argument past those declared, each as the type
 * it is declared with, and a handle as the thing its type stands for. Where the lists of the tests only know how many
 * arguments a native of the game's own script takes, only that is held against it.
 */
@NoSurvivedErrors.Expected("Natives called in a world without data, map or interface")
class EveryNativeArgumentsTest {
	private static final int[] NUMBERS = { id("x001"), id("AHds"), 1, id("xi01"), id("Rx01"), 2 };
	/** The sleeps need the thread they put to sleep, GetObjectName needs game data. */
	private static final Set<String> NOT_CALLED = new HashSet<>(Arrays.asList("Sleep", "TriggerSleepAction",
			"TriggerWaitForSound", "GetObjectName"));
	private static final Pattern READ_IN_SOURCE = Pattern.compile(
			"(\\w+)\\(arguments, (\\d+)(?:, (?:\\w+\\.)*(\\w+?)JassValueVisitor)?"
					+ "|arguments\\.get\\((\\d+)\\) ?\\.visit\\((?:\\w+\\.)*(\\w+?)JassValueVisitor");

	private static final Map<String, String> VISITORS = new HashMap<>();
	private static final Map<String, String> HELPERS = new HashMap<>();
	/** One code for two natives, which reads the arguments only the longer one has when it is that one. */
	private static final String[] CODE_OF_TWO = {
			"ChooseRandomItemExWithFilter: argument 4 is read, 4 are declared",
			"ChooseRandomItemExWithFilter: argument 5 is read, 4 are declared",
			// a unit in the scripts of maps, the id of its type in those of computer players
			"GetUnitGoldCost: argument 0 (integer) is read as handle",
			"GetUnitWoodCost: argument 0 (integer) is read as handle" };

	static {
		VISITORS.put("Integer", "integer");
		VISITORS.put("Real", "real");
		VISITORS.put("String", "string");
		VISITORS.put("Boolean", "boolean");
		VISITORS.put("Code", "code");
		VISITORS.put("Object", "handle");
		for (final String name : new String[] { "real", "realArg" }) {
			HELPERS.put(name, "real");
		}
		for (final String name : new String[] { "integer", "intArg", "intArgument", "colorByte" }) {
			HELPERS.put(name, "integer");
		}
		for (final String name : new String[] { "string", "mapString", "shownText", "displayedText" }) {
			HELPERS.put(name, "string");
		}
		HELPERS.put("bool", "boolean");
		HELPERS.put("object", "handle");
		HELPERS.put("live", "handle");
		HELPERS.put("color", "color");
	}

	private static int id(final String text) {
		return War3ID.fromString(text).getValue();
	}

	/** The types a native is declared with, null for one the lists know only the number of. */
	private static final class Declared {
		final String name;
		final int count;
		final List<String> types;

		Declared(final String name, final int count, final List<String> types) {
			this.name = name;
			this.count = count;
			this.types = types;
		}

		static Declared in(final String line) {
			final List<String> parts = Arrays.asList(line.split(" "));
			final int count = Integer.parseInt(parts.get(1));
			return new Declared(parts.get(0), count, parts.size() == (count + 2) ? parts.subList(2, count + 2) : null);
		}

		/** What is wrong with reading the argument so, null when it is right. */
		String wrong(final int index, final String as) {
			if (index >= this.count) {
				return this.name + ": argument " + index + " is read, " + this.count + " are declared";
			}
			if (this.types == null) {
				return null;
			}
			final String type = this.types.get(index);
			return as.equals(NativeDeclaration.isHandle(type) ? "handle" : type) ? null
					: this.name + ": argument " + index + " (" + type + ") is read as " + as;
		}
	}

	private static Map<String, Declared> listed(final String file) throws Exception {
		final Map<String, Declared> declared = new TreeMap<>();
		for (final String line : Files
				.readAllLines(NativeGapsTest.folder("test/com/etheller/warsmash/parsers/jass/" + file))) {
			declared.put(line.substring(0, line.indexOf(' ')), Declared.in(line));
		}
		return declared;
	}

	/** Everything the map scripts can call: the game's own natives, those of newer editors, those of the abilities. */
	private static Map<String, Declared> mapNatives() throws Exception {
		final Map<String, Declared> declared = listed("common-natives.txt");
		for (final List<NativeDeclaration> script : Arrays.asList(
				NativeRegistryDeclarationsTest.supplementDeclarations(),
				NativeRegistryDeclarationsTest.gameDeclarations())) {
			for (final NativeDeclaration declaration : script) {
				declared.put(declaration.name,
						new Declared(declaration.name, declaration.types.size(), declaration.types));
			}
		}
		return declared;
	}

	private static void note(final Set<String> problems, final Declared declared, final Collection<Integer> indexes,
			final String as) {
		for (final int index : indexes) {
			final String wrong = declared.wrong(index, as);
			if (wrong != null) {
				problems.add(wrong);
			}
		}
	}

	private static Set<String> misreadWhenCalled(final Collection<Declared> natives, final boolean computerPlayer,
			final Map<String, Set<String>> askedFor) throws Exception {
		final Set<String> problems = new TreeSet<>();
		NativeTestWorld world = null;
		NativeCaller caller = null;
		int calls = 0;
		for (final Declared declared : natives) {
			for (int variant = 0; (variant < (2 * NUMBERS.length)) && !NOT_CALLED.contains(declared.name); variant++) {
				if ((calls++ % 240) == 0) {
					world = world(computerPlayer);
					caller = new NativeCaller(world);
				}
				final JassFunction function = world.program.getJassNativeManager().getUndeclaredNative(declared.name);
				if (function == null) {
					break;
				}
				try {
					caller.freshUnits();
				}
				catch (final RuntimeException exc) {
					// an earlier native left the game unable to go on
					world = world(computerPlayer);
					caller = new NativeCaller(world);
					caller.freshUnits();
				}
				final NativeArguments arguments = caller.arguments(NUMBERS[variant % NUMBERS.length],
						variant >= NUMBERS.length);
				caller.failure(function, arguments);
				note(problems, declared, arguments.numbersRead, "integer");
				note(problems, declared, arguments.realsRead, "real");
				note(problems, declared, arguments.textsRead, "string");
				note(problems, declared, arguments.flagsRead, "boolean");
				note(problems, declared, arguments.codeRead, "code");
				note(problems, declared, arguments.handlesRead, "handle");
				for (int i = 0; (declared.types != null) && (i < declared.count); i++) {
					if (arguments.asked[i] != null) {
						askedFor.computeIfAbsent(declared.types.get(i), type -> new TreeSet<>())
								.add(arguments.asked[i] + " " + declared.name);
					}
				}
			}
		}
		return problems;
	}

	private static NativeTestWorld world(final boolean computerPlayer) throws Exception {
		final NativeTestWorld world = new NativeTestWorld(true);
		if (computerPlayer) {
			new JassAIEnvironment(world.program, null, null, null, world.game, 1, null);
		}
		return world;
	}

	/** What the calls do not get to: every read the sources name, by the helper or the visitor it is read with. */
	private static Set<String> misreadInSource(final Collection<Declared> natives, final Map<String, String> code) {
		final Set<String> problems = new TreeSet<>();
		for (final Declared declared : natives) {
			final Matcher read = READ_IN_SOURCE.matcher(code.getOrDefault(declared.name, ""));
			while (read.find()) {
				final int index = Integer.parseInt(read.group(2) != null ? read.group(2) : read.group(4));
				final String visitor = read.group(3) != null ? read.group(3) : read.group(5);
				final String as = visitor != null ? VISITORS.get(visitor) : HELPERS.get(read.group(1));
				if ("color".equals(as)) {
					note(problems, declared, Arrays.asList(index, index + 1, index + 2, index + 3), "integer");
				}
				else if (as != null) {
					note(problems, declared, Arrays.asList(index), as);
				}
			}
		}
		return problems;
	}

	/** Where natives take one type of handle for things that have nothing to do with each other. */
	private static Set<String> mixedUp(final Map<String, Set<String>> askedFor) throws Exception {
		final Set<String> problems = new TreeSet<>();
		for (final Map.Entry<String, Set<String>> asked : askedFor.entrySet()) {
			final Map<String, Integer> counts = new TreeMap<>();
			for (final String line : asked.getValue()) {
				counts.merge(line.substring(0, line.indexOf(' ')), 1, Integer::sum);
			}
			String usual = null;
			for (final String name : counts.keySet()) {
				usual = (usual == null) || (counts.get(name) > counts.get(usual)) ? name : usual;
			}
			final Class<?> usualClass = Class.forName(usual);
			for (final String line : asked.getValue()) {
				final Class<?> other = Class.forName(line.substring(0, line.indexOf(' ')));
				if (!other.isAssignableFrom(usualClass) && !usualClass.isAssignableFrom(other)) {
					problems.add(line.substring(line.indexOf(' ') + 1) + ": " + asked.getKey() + " is taken for "
							+ other.getSimpleName());
				}
			}
		}
		return problems;
	}

	private static String lines(final Collection<String> problems) {
		return String.join("\n", new TreeSet<>(problems));
	}

	@Test
	void whenCalledNoNativeReadsAnotherArgumentThanDeclared() throws Exception {
		final Map<String, Set<String>> askedFor = new TreeMap<>();
		final Set<String> problems = misreadWhenCalled(mapNatives().values(), false, askedFor);
		problems.addAll(misreadWhenCalled(listed("ai-natives.txt").values(), true, askedFor));
		assertEquals("", lines(problems));
		assertTrue(askedFor.get("unit").size() > 200, "units are asked for");
		assertEquals("", lines(mixedUp(askedFor)));
	}

	@Test
	void noSourceReadsAnotherArgumentThanDeclared() throws Exception {
		final Map<String, String> code = NativeGapsTest.sources(NativeGapsTest.SOURCES);
		final Set<String> problems = misreadInSource(mapNatives().values(), code);
		problems.addAll(misreadInSource(listed("ai-natives.txt").values(), code));
		assertEquals(lines(Arrays.asList(CODE_OF_TWO)), lines(problems));
	}

	/** Each way of being wrong, in a declaration changed against the code, is seen by both. */
	@Test
	void aNativeThatReadsAnotherArgumentIsFound() throws Exception {
		final Map<String, String> code = NativeGapsTest.sources(NativeGapsTest.SOURCES);
		final Map<String, String> wrong = new TreeMap<>();
		wrong.put("SetUnitX 1 unit", "SetUnitX: argument 1 is read, 1 are declared");
		wrong.put("SetUnitX 2 unit integer", "SetUnitX: argument 1 (integer) is read as real");
		wrong.put("SetUnitX 2 real real", "SetUnitX: argument 0 (real) is read as handle");
		wrong.put("SetUnitX 2 unit real", "");
		for (final Map.Entry<String, String> entry : wrong.entrySet()) {
			final List<Declared> declared = Arrays.asList(Declared.in(entry.getKey()));
			assertEquals(entry.getValue(), lines(misreadWhenCalled(declared, false, new TreeMap<>())));
			assertEquals(entry.getValue(), lines(misreadInSource(declared, code)));
		}
		final Map<String, Set<String>> askedFor = new TreeMap<>();
		misreadWhenCalled(Arrays.asList(Declared.in("GetUnitX 1 unit"), Declared.in("GetUnitY 1 unit"),
				Declared.in("GetItemX 1 unit")), false, askedFor);
		assertEquals("GetItemX: unit is taken for CItem", lines(mixedUp(askedFor)));
	}
}
