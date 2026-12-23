package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.JassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.War3ID;

/**
 * A script that hands a native a null handle (a unit that was removed, a player that was never set) gets the default
 * value of the native back; the native must not fail on the dereference and take the whole trigger thread with it.
 * Every registered native is called with every mix of a null handle and plain values.
 */
@NoSurvivedErrors.Expected("Natives called in a world without data, map or interface")
class NativeNullHandlesTest {
	private static final String[] NATIVE_CLASSES = { "AbilityBehaviorNatives", "AbilityDataNatives", "AbilityNatives",
			"AINatives", "CameraNatives", "DestructableNatives", "EffectNatives", "GroupNatives", "HashtableNatives",
			"HeroNatives", "InterfaceNatives", "ItemNatives", "OrderNatives", "PlayerNatives", "PoolNatives",
			"ProjectileBuffNatives", "QuestNatives", "RegionNatives", "ScriptNatives", "SoundNatives",
			"TimerNatives", "TriggerNatives", "UnitNatives", "WorldNatives" };

	private static final String[] VIEWER_NATIVE_CLASSES = { "BlzNatives", "CustomMapNatives", "ObjectFieldNatives",
			"ReforgedEffectNatives", "AbilityFieldNatives", "WeaponFieldNatives", "ReforgedMiscNatives",
			"ReforgedDoodadNatives", "ScriptObjectNatives", "CampaignNatives", "PlatformNatives",
			"ReforgedInputNatives", "FrameNatives" };

	private static JassValue[] palette(final HandleJassType handle) {
		return new JassValue[] { handle.getNullValue(), IntegerJassValue.of(0), RealJassValue.of(0),
				StringJassValue.of(""), BooleanJassValue.of(false) };
	}

	/** The test simulation has no data, allocators or pathing of its own; those are not handles a script passed. */
	private static boolean isMissingSimulationPart(final String message) {
		return message.startsWith("(inside ") || message.contains("\"this.") || message.contains("simulation.CSimulation.get") || message.contains("w3x.War3MapViewer.get") || message.contains("\"handleIds\"")
				|| message.contains("\"pathingGrid\"") || message.contains("\"war3MapViewer\"")
				|| message.contains("\"viewport\"") || message.contains("FrameNatives.gameUI()");
	}

	private static final int ARGUMENTS = 12;

	/** One argument as the natives read it: a number or string of 0, or the object a handle holds. */
	private static final class ProbeValue implements JassValue {
		private final ProbeArguments owner;
		private final int index;

		ProbeValue(final ProbeArguments owner, final int index) {
			this.owner = owner;
			this.index = index;
		}

		@Override
		public <TYPE> TYPE visit(final JassValueVisitor<TYPE> visitor) {
			if (visitor instanceof ObjectJassValueVisitor) {
				this.owner.lastObjectIndex = this.index;
				this.owner.visited[this.index] = true;
				return visitor.accept(new HandleJassValue(this.owner.handle, this.owner.objects[this.index]));
			}
			if (visitor instanceof IntegerJassValueVisitor) {
				return visitor.accept(IntegerJassValue.of(0));
			}
			if (visitor instanceof RealJassValueVisitor) {
				return visitor.accept(RealJassValue.of(0));
			}
			if (visitor instanceof StringJassValueVisitor) {
				this.owner.stringVisited[this.index] = true;
				return visitor.accept(StringJassValue.of(this.owner.nullString[this.index] ? null : ""));
			}
			if (visitor instanceof BooleanJassValueVisitor) {
				return visitor.accept(BooleanJassValue.FALSE);
			}
			return visitor.accept(new HandleJassValue(this.owner.handle, null));
		}
	}

	private static final class ProbeArguments {
		final HandleJassType handle;
		final Object[] objects = new Object[ARGUMENTS];
		final boolean[] visited = new boolean[ARGUMENTS];
		final boolean[] stringVisited = new boolean[ARGUMENTS];
		/** The string arguments a script never assigned: the natives read them as null, not as an empty text. */
		final boolean[] nullString = new boolean[ARGUMENTS];
		final List<JassValue> values = new ArrayList<>();
		int lastObjectIndex = -1;

		ProbeArguments(final HandleJassType handle) {
			this.handle = handle;
			for (int i = 0; i < ARGUMENTS; i++) {
				this.values.add(new ProbeValue(this, i));
			}
		}
	}

	/** A simulation with players, two units (one with an ability) and a group, so that natives reach the paths behind them. */
	private static final class World {
		CSimulation simulation;
		CUnit unit;
		CUnit otherUnit;
		CAbility ability;
		UnitGroup group;
		CPlayer player;
	}

	private static World world;

	private static Object defaultFor(final Class<?> type, final int depth) {
		if (type == String.class) {
			return "";
		}
		if ((type == List.class) || (type == java.util.Collection.class) || (type == ArrayList.class)) {
			return new ArrayList<Object>();
		}
		if (type == java.util.LinkedList.class) {
			return new java.util.LinkedList<Object>();
		}
		if ((type == java.util.Map.class) || (type == java.util.HashMap.class)) {
			return new java.util.HashMap<Object, Object>();
		}
		if (type == java.util.LinkedHashMap.class) {
			return new java.util.LinkedHashMap<Object, Object>();
		}
		if ((type == Set.class) || (type == java.util.HashSet.class)) {
			return new java.util.HashSet<Object>();
		}
		if (type == java.util.LinkedHashSet.class) {
			return new java.util.LinkedHashSet<Object>();
		}
		if ((depth <= 0) || type.isEnum() || type.isInterface() || type.isArray()
				|| java.lang.reflect.Modifier.isAbstract(type.getModifiers())
				|| !type.getName().startsWith("com.etheller.")) {
			return null;
		}
		try {
			final java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor();
			constructor.setAccessible(true);
			return filled(constructor.newInstance(), depth - 1);
		}
		catch (final Throwable exc) {
			try {
				return filled(TestObjects.allocate(type), depth - 1);
			}
			catch (final Throwable exc2) {
				return null;
			}
		}
	}

	/** Gives an object built without its constructor empty collections, texts and parts, as its constructor would. */
	private static <T> T filled(final T object, final int depth) {
		for (Class<?> type = object.getClass(); (type != null) && (type != Object.class); type = type.getSuperclass()) {
			for (final java.lang.reflect.Field field : type.getDeclaredFields()) {
				if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
					continue;
				}
				try {
					field.setAccessible(true);
					if (field.get(object) == null) {
						final Object value = defaultFor(field.getType(), depth);
						if (value != null) {
							field.set(object, value);
						}
					}
				}
				catch (final ReflectiveOperationException | RuntimeException exc) {
					// stays null: a native reaching it is reported as missing simulation
				}
			}
		}
		return object;
	}

	private static World buildWorld() {
		final World built = new World();
		final CSimulation simulation = filled(TestObjects.allocate(CSimulation.class), 2);
		TestObjects.set(simulation, "handleIdAllocator", new HandleIdAllocator());
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = filled(TestObjects.allocate(CPlayer.class), 1);
			TestObjects.set(player, "startLocation", new float[2]);
			players.add(player);
		}
		TestObjects.set(simulation, "players", players);
		built.player = players.get(0);
		final CUnitType unitType = filled(TestObjects.allocate(CUnitType.class), 1);
		TestObjects.set(unitType, "classifications", java.util.EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(unitType, "targetedAs", java.util.EnumSet.noneOf(CTargetType.class));
		TestObjects.set(unitType, "defenseType", CDefenseType.values()[0]);
		built.unit = unit(simulation, unitType, 0, 100f);
		built.otherUnit = unit(simulation, unitType, 1, 400f);
		built.ability = new CAbilityMove(simulation.getHandleIdAllocator().createId());
		@SuppressWarnings("unchecked")
		final List<CAbility> abilities = (List<CAbility>) TestObjects.get(built.unit, "abilities");
		abilities.add(built.ability);
		built.group = new UnitGroup(simulation.getHandleIdAllocator().createHandleId());
		built.group.add(built.unit);
		built.group.add(built.otherUnit);
		built.simulation = simulation;
		return built;
	}

	private static CUnit unit(final CSimulation simulation, final CUnitType unitType, final int playerIndex,
			final float x) {
		final int handleId = simulation.getHandleIdAllocator().createHandleId();
		final CUnit unit = new CUnit(handleId, playerIndex, x, x, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 1f,
				50, 270, 522, 0, unitType);
		TestObjects.set(simulation, "units", listWith(simulation, "units", unit));
		((java.util.Map<Integer, CUnit>) TestObjects.get(simulation, "handleIdToUnit")).put(handleId, unit);
		return unit;
	}

	private static List<CUnit> listWith(final CSimulation simulation, final String field, final CUnit unit) {
		@SuppressWarnings("unchecked")
		final List<CUnit> list = (List<CUnit>) TestObjects.get(simulation, field);
		list.add(unit);
		return list;
	}

	static Object instanceOf(final Class<?> type) {
		if (world != null) {
			if (type == CUnit.class) {
				return world.unit;
			}
			if (type == UnitGroup.class) {
				return world.group;
			}
			if (type == CPlayer.class) {
				return world.player;
			}
			if (type == CSimulation.class) {
				return world.simulation;
			}
			if ((type == CAbility.class) || (type == CAbilityMove.class)) {
				return world.ability;
			}
		}
		if ((type == java.util.List.class) || (type == java.util.Collection.class)) {
			return new ArrayList<Object>();
		}
		if (type == java.util.Map.class) {
			return new java.util.HashMap<Object, Object>();
		}
		if (type == java.util.Set.class) {
			return new java.util.HashSet<Object>();
		}
		if (type.isEnum()) {
			final Object[] constants = type.getEnumConstants();
			return constants.length == 0 ? null : constants[0];
		}
		if (type.isInterface() || java.lang.reflect.Modifier.isAbstract(type.getModifiers()) || type.isArray()) {
			return null;
		}
		try {
			return filled(TestObjects.allocate(type), 1);
		}
		catch (final RuntimeException exc) {
			return null;
		}
	}

	static final java.util.regex.Pattern CAST = java.util.regex.Pattern
			.compile("class ([\\w.$]+) cannot be cast to class ([\\w.$]+)");

	/**
	 * Calls a native with every combination of "the object a handle holds" and null for the handles it reads, and
	 * records the null that the native dereferences. The classes the handles hold are learnt from the cast the native
	 * makes on a plain object. A failure that also happens when every handle is set comes from the empty simulation
	 * of the test and is not reported.
	 */
	private static void checkNative(final String nativeName, final JassFunction function, final HandleJassType handle,
			final GlobalScope globals, final TriggerExecutionScope triggerScope, final Set<String> failures) {
		final ProbeArguments arguments = new ProbeArguments(handle);
		for (int i = 0; i < ARGUMENTS; i++) {
			arguments.objects[i] = new Object();
		}
		boolean[] given = new boolean[ARGUMENTS];
		for (int attempt = 0; attempt < 14; attempt++) {
			try {
				function.call(arguments.values, globals, triggerScope);
				break;
			}
			catch (final ClassCastException exc) {
				final java.util.regex.Matcher matcher = CAST.matcher(String.valueOf(exc.getMessage()));
				if (!matcher.find() || !matcher.group(1).equals("java.lang.Object") || (arguments.lastObjectIndex < 0)) {
					break;
				}
				try {
					final Object instance = instanceOf(Class.forName(matcher.group(2)));
					if (instance == null) {
						arguments.objects[arguments.lastObjectIndex] = null;
					}
					else {
						arguments.objects[arguments.lastObjectIndex] = instance;
						given[arguments.lastObjectIndex] = true;
					}
				}
				catch (final ClassNotFoundException cnf) {
					break;
				}
			}
			catch (final Throwable exc) {
				break;
			}
		}
		final Object[] instances = arguments.objects.clone();
		final String baseline = failureLine(function, arguments, globals, triggerScope);
		UNREACHED.put(nativeName, baselineThrow(function, arguments, globals, triggerScope));
		final List<Integer> positions = new ArrayList<>();
		for (int i = 0; i < ARGUMENTS; i++) {
			if (arguments.visited[i] && (instances[i] != null)) {
				positions.add(i);
			}
		}
		final List<Integer> strings = new ArrayList<>();
		for (int i = 0; i < ARGUMENTS; i++) {
			if (arguments.stringVisited[i]) {
				strings.add(i);
			}
		}
		for (int mask = 1; mask < (1 << positions.size()); mask++) {
			System.arraycopy(instances, 0, arguments.objects, 0, ARGUMENTS);
			for (int bit = 0; bit < positions.size(); bit++) {
				if ((mask & (1 << bit)) != 0) {
					arguments.objects[positions.get(bit)] = null;
				}
			}
			final String line = failureLine(function, arguments, globals, triggerScope);
			if ((line != null) && !line.equals(baseline) && !isMissingSimulationPart(line)) {
				failures.add(nativeName + " @ " + line);
			}
		}
		// A null string with the handles set (and with each handle null in turn): a failure the empty string does not
		// have is a native that dereferences the text.
		for (int mask = 0; mask < (1 << positions.size()); mask++) {
			System.arraycopy(instances, 0, arguments.objects, 0, ARGUMENTS);
			for (int bit = 0; bit < positions.size(); bit++) {
				if ((mask & (1 << bit)) != 0) {
					arguments.objects[positions.get(bit)] = null;
				}
			}
			final String empty = failureLine(function, arguments, globals, triggerScope);
			for (int variant = 0; variant <= strings.size(); variant++) {
				java.util.Arrays.fill(arguments.nullString, false);
				for (int s = 0; s < strings.size(); s++) {
					arguments.nullString[strings.get(s)] = (variant == strings.size()) || (variant == s);
				}
				final String line = failureLine(function, arguments, globals, triggerScope);
				// A null that a helper class dereferences ("(inside ...)") is the native's too: the empty string passed it.
				if ((line != null) && !line.equals(empty)
						&& (line.startsWith("(inside ") || !isMissingSimulationPart(line))) {
					failures.add(nativeName + " @ " + line);
				}
			}
			java.util.Arrays.fill(arguments.nullString, false);
		}
	}

	/** Natives whose call with every handle set still fails, with the failure: the part of the simulation they need. */
	private static final java.util.Map<String, String> UNREACHED = new java.util.TreeMap<>();

	private static String baselineThrow(final JassFunction function, final ProbeArguments arguments,
			final GlobalScope globals, final TriggerExecutionScope triggerScope) {
		try {
			function.call(arguments.values, globals, triggerScope);
			return null;
		}
		catch (final Throwable exc) {
			final StackTraceElement[] trace = exc.getStackTrace();
			return exc.getClass().getSimpleName() + " " + (trace.length > 0 ? trace[0].getClassName() + "."
					+ trace[0].getMethodName() + ":" + trace[0].getLineNumber() : "") + " " + exc.getMessage();
		}
	}

	/** Where a native fails on a dereferenced local with the arguments set, or null when it does not. */
	private static String failureLine(final JassFunction function, final ProbeArguments arguments,
			final GlobalScope globals, final TriggerExecutionScope triggerScope) {
		try {
			function.call(arguments.values, globals, triggerScope);
		}
		catch (final NullPointerException exc) {
			final StackTraceElement[] trace = exc.getStackTrace();
			final String message = String.valueOf(exc.getMessage());
			if ((trace.length > 0) && trace[0].getClassName().startsWith("com.etheller.warsmash.parsers.jass.")) {
				return trace[0].getFileName() + ":" + trace[0].getLineNumber() + "  " + message;
			}
			String caller = "";
			for (final StackTraceElement frame : trace) {
				if (frame.getClassName().startsWith("com.etheller.warsmash.parsers.jass.")) {
					caller = " via " + frame.getFileName() + ":" + frame.getLineNumber();
					break;
				}
			}
			return "(inside " + (trace.length > 0 ? trace[0].getClassName() + "." + trace[0].getMethodName() : "?")
					+ caller + ")";
		}
		catch (final Throwable exc) {
			return null;
		}
		return null;
	}

	/** A program with the engine's natives on the test simulation; no script declared any of them yet. */
	static JassProgram registerNatives() throws Exception {
		world = buildWorld();
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", world.simulation);
		TestObjects.set(environment, "tempRect", new com.badlogic.gdx.math.Rectangle());
		for (final String name : NATIVE_CLASSES) {
			final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass." + name);
			final java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor(CommonEnvironment.class);
			constructor.setAccessible(true);
			final CommonNatives natives = (CommonNatives) constructor.newInstance(environment);
			for (int attempt = 0;; attempt++) {
				try {
					natives.register();
					break;
				}
				catch (final RuntimeException exc) {
					final String message = String.valueOf(exc.getMessage());
					if (!message.startsWith("Unknown type: ") || (attempt > 400)) {
						throw exc;
					}
					globals.loadTypeDefinition(message.substring("Unknown type: ".length()), "handle");
				}
			}
		}
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "scriptUiState", new com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState());
		viewer.doodads = new ArrayList<>();
		viewer.simulation = world.simulation;
		TestObjects.set(viewer, "scriptUbersplats", new ArrayList<>());
		for (final String name : VIEWER_NATIVE_CLASSES) {
			final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass." + name);
			for (final java.lang.reflect.Method method : type.getDeclaredMethods()) {
				if (!method.getName().equals("register") || !java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
					continue;
				}
				final Class<?>[] parameters = method.getParameterTypes();
				final Object[] values = new Object[parameters.length];
				values[0] = program;
				values[1] = viewer;
				method.setAccessible(true);
				for (int attempt = 0;; attempt++) {
					try {
						method.invoke(null, values);
						break;
					}
					catch (final java.lang.reflect.InvocationTargetException wrapped) {
						final String message = String.valueOf(wrapped.getCause().getMessage());
						if (!message.startsWith("Unknown type: ") || (attempt > 400)) {
							throw wrapped;
						}
						globals.loadTypeDefinition(message.substring("Unknown type: ".length()), "handle");
					}
				}
			}
		}
		return program;
	}

	@Test
	void nativesTakeNullHandles() throws Exception {
		final JassProgram program = registerNatives();
		final GlobalScope globals = program.getGlobalScope();
		final HandleJassType handle = globals.getHandleType("handle");
		final TriggerExecutionScope triggerScope = TestObjects.allocate(TriggerExecutionScope.class);
		final Set<String> failures = new TreeSet<>();
		final Set<String> names = program.getJassNativeManager().getUndeclaredNativeNames();
		for (final String nativeName : names) {
			final JassFunction function = program.getJassNativeManager().getUndeclaredNative(nativeName);
			checkNative(nativeName, function, handle, globals, triggerScope, failures);
		}
		final String report = System.getenv("NATIVEFUZZ_REPORT");
		if (report != null) {
			try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Paths.get(report)))) {
				out.println(names.size() + " natives");
				UNREACHED.values().removeIf(java.util.Objects::isNull);
				out.println(UNREACHED.size() + " natives still fail with every handle set");
				UNREACHED.forEach((name, why) -> out.println("# " + name + " : " + why));
				failures.forEach(out::println);
			}
		}
		assertTrue(failures.isEmpty(), failures.size() + " natives fail on a null handle: " + failures);
	}

	/** The plain values a script hands over for a type, with nothing in every handle. */
	private static List<JassValue> defaults(final NativeDeclaration declaration, final HandleJassType handle) {
		final List<JassValue> values = new ArrayList<>();
		for (final String type : declaration.types) {
			switch (type) {
			case "integer":
				values.add(IntegerJassValue.of(0));
				break;
			case "real":
				values.add(RealJassValue.of(0));
				break;
			case "string":
				values.add(StringJassValue.of(""));
				break;
			case "boolean":
				values.add(BooleanJassValue.of(false));
				break;
			case "code":
				values.add(JassType.CODE.getNullValue());
				break;
			default:
				values.add(handle.getNullValue());
				break;
			}
		}
		return values;
	}

	private static Set<String> failOnNullHandles(final JassProgram program,
			final List<NativeDeclaration> declarations) {
		final GlobalScope globals = program.getGlobalScope();
		final Set<String> names = new TreeSet<>();
		for (final NativeDeclaration declaration : declarations) {
			final JassFunction function = program.getJassNativeManager().getUndeclaredNative(declaration.name);
			if ((function == null) || !declaration.takesHandle()) {
				continue;
			}
			if (!globals.getTypes().containsKey(declaration.returnType)) {
				globals.loadTypeDefinition(declaration.returnType, "handle");
			}
			try {
				function.call(defaults(declaration, globals.getHandleType("handle")), globals,
						TestObjects.allocate(TriggerExecutionScope.class));
			}
			catch (final RuntimeException exc) {
				if (!isMissingSimulationPart(String.valueOf(exc.getMessage()))) {
					names.add(declaration.name);
				}
			}
		}
		return names;
	}

	/**
	 * With the arguments the scripts declare, not the ones a native happens to read. A call from a script does not
	 * show such a failure: it logs the native once and reads as nothing.
	 */
	@Test
	void declaredNativesTakeNullHandles() throws Exception {
		final List<NativeDeclaration> declarations = NativeRegistryDeclarationsTest.gameDeclarations();
		declarations.addAll(NativeRegistryDeclarationsTest.supplementDeclarations());
		assertEquals(new TreeSet<>(), failOnNullHandles(registerNatives(), declarations));
		assertEquals(new TreeSet<>(), failOnNullHandles(NativeRegistryDeclarationsTest.registerInterfaceNatives(),
				NativeDeclaration.inScript("common.jui")));
	}

	/** The test above gives the native no unit either, which already ends it. */
	@Test
	void projectileOfAUnitWithoutATargetIsNull() throws Exception {
		final JassProgram program = registerNatives();
		final GlobalScope globals = program.getGlobalScope();
		final List<JassValue> arguments = new ArrayList<>(Arrays.asList(
				new HandleJassValue(globals.getHandleType("unit"), TestObjects.allocate(CUnit.class)),
				IntegerJassValue.ZERO, RealJassValue.ZERO, RealJassValue.ZERO, RealJassValue.ZERO, RealJassValue.ZERO,
				BooleanJassValue.FALSE, globals.getHandleType("abilitytarget").getNullValue()));
		final JassValue projectile = program.getJassNativeManager().getUndeclaredNative("CreateJassProjectile")
				.call(arguments, globals, TestObjects.allocate(TriggerExecutionScope.class));
		assertNull(projectile.visit(ObjectJassValueVisitor.getInstance()));
	}
}
