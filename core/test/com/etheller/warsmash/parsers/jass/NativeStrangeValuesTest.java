package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Matcher;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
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
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.testing.OwnTime;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.sun.management.ThreadMXBean;

/**
 * Every native a map or an ability script can call, in a whole small game, with the values scripts get wrong: nothing in a handle, a dead or
 * a removed unit, an id that does not exist, zero, a negative and a huge number. The original goes on after them, so
 * none may fail, neither in the call nor in the next steps of the game. The values are tried one argument at a time
 * around a call that works.
 */
@NoSurvivedErrors.Expected("Natives called in a world without data, map or interface")
class NativeStrangeValuesTest {
	private static final int[] STRANGE_NUMBERS = { 0, -1, 2, 10_000_000, Integer.MAX_VALUE, Integer.MIN_VALUE, id("zzzz") };
	private static final float[] STRANGE_REALS = { 0, -1, 1e9f, -1e9f, Float.POSITIVE_INFINITY, Float.NaN };
	private static final int[] GOOD_NUMBERS = { id("x001"), id("AHds"), 1, id("xi01"), id("Rx01"), 2 };
	/** So many calls that work are changed: one of each kind of number and flag shows nearly all there is to see. */
	private static final int CALLS_CHANGED = 3;
	private static final int MOST_ARGUMENTS = 24;
	private static final long SLOW_NANOS = 2_000_000_000L;
	private static final long MUCH_MEMORY = 64_000_000L;
	private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
	/**
	 * Not called: the sleeps need the thread they put to sleep. GetObjectName needs game data.
	 */
	private static final Set<String> LEFT_OUT = new HashSet<>(Arrays.asList("Sleep", "TriggerSleepAction",
			"TriggerWaitForSound", "GetObjectName"));
	private static final TriggerExecutionScope SCOPE = CommonTriggerExecutionScope
			.filterScope(TriggerExecutionScope.EMPTY, (CUnit) null);

	/** The kinds of things that are easily taken for each other: what may stand behind a handle of the type. */
	private static final Map<String, Class<?>[]> CLASSES_OF_TYPES = new LinkedHashMap<>();
	private static final Set<String> WIDER_TYPES = new HashSet<>(
			Arrays.asList("handle", "agent", "widget", "buff", "abilitytarget"));

	static {
		CLASSES_OF_TYPES.put("unit", new Class<?>[] { CUnit.class });
		CLASSES_OF_TYPES.put("item", new Class<?>[] { CItem.class });
		CLASSES_OF_TYPES.put("destructable", new Class<?>[] { CDestructable.class });
		CLASSES_OF_TYPES.put("player", new Class<?>[] { CPlayer.class });
		CLASSES_OF_TYPES.put("location", new Class<?>[] { LocationJass.class, AbilityPointTarget.class });
		CLASSES_OF_TYPES.put("rect", new Class<?>[] { Rectangle.class });
		CLASSES_OF_TYPES.put("group", new Class<?>[] { UnitGroup.class });
		CLASSES_OF_TYPES.put("ability", new Class<?>[] { CAbility.class });
		CLASSES_OF_TYPES.put("timer", new Class<?>[] { CTimerJass.class });
		CLASSES_OF_TYPES.put("trigger", new Class<?>[] { Trigger.class });
	}

	private NativeTestWorld world;
	private CUnit hero;
	private CUnit dead;
	private CUnit gone;
	private CUnit building;
	private CItem item;
	private UnitGroup group;
	private CDestructable tree;
	private String now = "";

	private static int id(final String text) {
		return War3ID.fromString(text).getValue();
	}

	/** The arguments of one call: each is of the kind the native reads it as, and remembers that it was read. */
	private static final class Arguments {
		final HandleJassType handle;
		final Object[] objects = new Object[MOST_ARGUMENTS];
		final boolean[] nothing = new boolean[MOST_ARGUMENTS];
		final int[] numbers = new int[MOST_ARGUMENTS];
		final float[] reals = new float[MOST_ARGUMENTS];
		final String[] texts = new String[MOST_ARGUMENTS];
		final boolean flag;
		CUnit unit;
		final Set<Integer> objectsRead = new TreeSet<>();
		final Set<Integer> numbersRead = new TreeSet<>();
		final Set<Integer> realsRead = new TreeSet<>();
		final Set<Integer> textsRead = new TreeSet<>();
		final Set<Integer> codeRead = new TreeSet<>();
		final Set<Integer> read = new TreeSet<>();
		final List<JassValue> values = new ArrayList<>() {
			@Override
			public JassValue get(final int index) {
				Arguments.this.read.add(index);
				return super.get(index);
			}
		};
		int lastObject = -1;

		Arguments(final HandleJassType handle, final int number, final boolean flag, final CUnit unit) {
			this.handle = handle;
			this.flag = flag;
			this.unit = unit;
			Arrays.fill(this.numbers, number);
			Arrays.fill(this.reals, 1200);
			Arrays.fill(this.texts, "some");
			for (int i = 0; i < MOST_ARGUMENTS; i++) {
				final int index = i;
				this.objects[i] = new Object();
				this.values.add(new JassValue() {
					@Override
					public <TYPE> TYPE visit(final JassValueVisitor<TYPE> visitor) {
						return read(index, visitor);
					}
				});
			}
		}

		<TYPE> TYPE read(final int index, final JassValueVisitor<TYPE> visitor) {
			if (visitor instanceof IntegerJassValueVisitor) {
				this.numbersRead.add(index);
				return visitor.accept(IntegerJassValue.of(this.numbers[index]));
			}
			if (visitor instanceof RealJassValueVisitor) {
				this.realsRead.add(index);
				return visitor.accept(RealJassValue.of(this.reals[index]));
			}
			if (visitor instanceof StringJassValueVisitor) {
				this.textsRead.add(index);
				return visitor.accept(new StringJassValue(this.texts[index]));
			}
			if (visitor instanceof BooleanJassValueVisitor) {
				return visitor.accept(BooleanJassValue.of(this.flag));
			}
			if (visitor instanceof CodeJassValueVisitor) {
				this.codeRead.add(index);
				// a function that has ended before its first instruction
				return visitor.accept(new InstructionCodeJassValue(-1));
			}
			this.objectsRead.add(index);
			this.lastObject = index;
			return visitor.accept(new HandleJassValue(this.handle, this.nothing[index] ? null : this.objects[index]));
		}

		/** Which argument holds the object of this class a cast failed on: the last one read, else the first such. */
		int wronglyTyped(final String className) {
			if (holds(this.lastObject, className)) {
				return this.lastObject;
			}
			for (final int index : this.objectsRead) {
				if (holds(index, className)) {
					return index;
				}
			}
			return -1;
		}

		private boolean holds(final int index, final String className) {
			return (index != -1) && (this.objects[index] != null)
					&& this.objects[index].getClass().getName().equals(className);
		}
	}

	private void newWorld() throws Exception {
		this.world = new NativeTestWorld();
		this.building = this.world.game.createUnit(new War3ID(id("x0b1")), 0, 1024, 1024, 270);
		this.tree = this.world.tree();
		this.hero = null;
	}

	private void freshUnits() throws Exception {
		if (this.hero != null) {
			this.world.game.removeUnit(this.hero);
			this.world.game.removeUnit(this.dead);
			this.world.game.removeItem(this.item);
		}
		this.hero = this.world.game.createUnit(new War3ID(id("Xh01")), 0, 1500, 1024, 90);
		this.dead = this.world.game.createUnit(new War3ID(id("x001")), 0, 2000, 1024, 90);
		this.dead.kill(this.world.game);
		this.gone = this.world.game.createUnit(new War3ID(id("x001")), 0, 2500, 1024, 90);
		this.world.game.removeUnit(this.gone);
		this.item = this.world.game.createItem(new War3ID(id("xi02")), 1500, 1100);
		this.group = new UnitGroup(this.world.game.getHandleIdAllocator().createHandleId());
		this.group.add(this.hero);
		this.group.add(this.dead);
		this.world.game.update();
	}

	private Object objectOf(final Class<?> type, final CUnit unit) {
		if ((type == CUnit.class) || (type == CWidget.class)) {
			return unit;
		}
		if (type == CItem.class) {
			return this.item;
		}
		if (type == CDestructable.class) {
			return this.tree;
		}
		if (type == CPlayer.class) {
			return this.world.game.getPlayer(0);
		}
		if (type == UnitGroup.class) {
			return this.group;
		}
		if (type == Rectangle.class) {
			return new Rectangle(1000, 1000, 600, 600);
		}
		if (type == CAbility.class) {
			return this.hero.getAbilities().get(0);
		}
		if (type == NonStackingStatBuff.class) {
			return new NonStackingStatBuff(NonStackingStatBuffType.ALLATK, "some", 1);
		}
		if (type.isInterface() && !Collection.class.isAssignableFrom(type) && (type != Map.class)) {
			return type.isInstance(unit) ? unit : null;
		}
		return NativeNullHandlesTest.instanceOf(type);
	}

	/** A handle whose type is not the one of its object; null when they fit. */
	private static Throwable wrongType(final JassValue result) {
		final HandleJassValue handle = result instanceof HandleJassValue ? (HandleJassValue) result : null;
		if ((handle == null) || (handle.getJavaValue() == null)) {
			return null;
		}
		final String type = handle.getType().getName();
		final Object object = handle.getJavaValue();
		for (final Map.Entry<String, Class<?>[]> known : CLASSES_OF_TYPES.entrySet()) {
			final boolean fits = Arrays.stream(known.getValue()).anyMatch(c -> c.isInstance(object));
			if (type.equals(known.getKey()) ? !fits : (fits && !WIDER_TYPES.contains(type))) {
				return new ClassCastException(object.getClass() + " given as " + type);
			}
		}
		return null;
	}

	/** What a call ended with, or null when it went through or got as far as the render side. */
	private Throwable failure(final JassFunction function, final Arguments arguments) throws Exception {
		int learnt = 0;
		String declared = null;
		while (true) {
			try {
				final JassValue result = function.call(arguments.values, this.world.program.getGlobalScope(), SCOPE);
				return wrongType(result);
			}
			catch (final NativeTestWorld.RenderSideAsked exc) {
				return null;
			}
			catch (final Exception exc) {
				if (!String.valueOf(exc.getMessage()).equals(declared) && this.world.declareMissingType(exc)) {
					declared = exc.getMessage();
					continue;
				}
				// The class a handle holds is learnt from the cast the native makes on a plain object.
				final Matcher matcher = NativeNullHandlesTest.CAST.matcher(String.valueOf(exc.getMessage()));
				final int index = (exc instanceof ClassCastException) && matcher.find()
						? arguments.wronglyTyped(matcher.group(1))
						: -1;
				if ((index == -1) || (++learnt > MOST_ARGUMENTS)) {
					return exc;
				}
				arguments.objects[index] = objectOf(Class.forName(matcher.group(2)), arguments.unit);
			}
		}
	}

	private static String describe(final Throwable exc) {
		final StringBuilder text = new StringBuilder(exc.toString());
		int frames = 0;
		for (final StackTraceElement frame : exc.getStackTrace()) {
			if (frame.getClassName().startsWith("com.etheller.") && (frames++ < 3)) {
				text.append(" at ").append(frame.getFileName()).append(':').append(frame.getLineNumber());
			}
		}
		return text.toString();
	}

	/** Calls the native and plays on; the line says what went wrong, null for nothing. */
	private String line(final String what, final JassFunction function, final Arguments arguments) throws Exception {
		this.now = what;
		String line = null;
		try {
			final long start = OwnTime.nanos();
			final long allocated = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
			final Throwable failure = failure(function, arguments);
			if (failure != null) {
				line = describe(failure);
			}
			else if ((OwnTime.nanos() - start) > SLOW_NANOS) {
				line = "took " + ((OwnTime.nanos() - start) / 1_000_000) + " ms";
			}
			this.world.game.update();
			this.world.game.update();
			final long taken = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId()) - allocated;
			if ((line == null) && (taken > MUCH_MEMORY)) {
				line = "took " + (taken / 1_000_000) + " MB";
			}
		}
		catch (final Exception exc) {
			newWorld();
			return "in the game afterwards: " + describe(exc);
		}
		return line;
	}

	private Arguments arguments(final int number, final boolean flag, final Map<String, String> failures)
			throws Exception {
		try {
			freshUnits();
		}
		catch (final Exception exc) {
			failures.put(this.now, "later in the game: " + describe(exc));
			newWorld();
			freshUnits();
		}
		return new Arguments(this.world.program.getGlobalScope().getHandleType("handle"), number, flag, this.hero);
	}

	/** The changes to make to a call that works, by what they are. */
	private Map<String, Consumer<Arguments>> changes(final Arguments read) {
		final Map<String, Consumer<Arguments>> changes = new LinkedHashMap<>();
		for (final int index : read.objectsRead) {
			changes.put("null at " + index, a -> a.nothing[index] = true);
		}
		for (final int index : read.codeRead) {
			changes.put("no function at " + index, a -> a.values.set(index, null));
		}
		changes.put("nulls", a -> Arrays.fill(a.nothing, true));
		changes.put("a dead unit", a -> a.unit = this.dead);
		changes.put("a removed unit", a -> a.unit = this.gone);
		changes.put("a building", a -> a.unit = this.building);
		for (final int index : read.numbersRead) {
			for (final int strange : STRANGE_NUMBERS) {
				changes.put(strange + " at " + index, a -> a.numbers[index] = strange);
			}
		}
		for (final int index : read.realsRead) {
			for (final float strange : STRANGE_REALS) {
				changes.put(strange + " at " + index, a -> a.reals[index] = strange);
			}
		}
		for (final int index : read.textsRead) {
			changes.put("no text at " + index, a -> a.texts[index] = null);
		}
		return changes;
	}

	private void checkNatives(final Map<String, String> failures, final Set<String> neverWorked) throws Exception {
		newWorld();
		final Set<String> names = new TreeSet<>(this.world.program.getJassNativeManager().getUndeclaredNativeNames());
		names.removeAll(LEFT_OUT);
		int count = 0;
		for (final String name : names) {
			if ((count++ % 40) == 0) {
				newWorld();
			}
			int worked = 0;
			for (int variant = 0; (variant < GOOD_NUMBERS.length) && (worked < CALLS_CHANGED); variant++) {
				final int number = GOOD_NUMBERS[variant];
				final boolean flag = (variant % 2) == 1;
				final Arguments usual = arguments(number, flag, failures);
				final String usualLine = line(name, function(name), usual);
				if (usualLine != null) {
					// not a call that works, or one that needs a part this small game does not have
					failures.putIfAbsent(name + " never", usualLine);
					continue;
				}
				worked++;
				for (final Map.Entry<String, Consumer<Arguments>> change : changes(usual).entrySet()) {
					final Arguments arguments = arguments(number, flag, failures);
					change.getValue().accept(arguments);
					final String line = line(name + " with " + change.getKey(), function(name), arguments);
					if (line != null) {
						failures.put(name + " with " + change.getKey(), line);
					}
					this.world.game.getTerrainDeformations().stopAll(this.world.game);
				}
			}
			final String never = failures.remove(name + " never");
			if (worked == 0) {
				neverWorked.add(name + ": " + never);
			}
		}
		assertTrue(neverWorked.size() < (names.size() / 20), () -> "natives that never worked: " + neverWorked);
	}

	/** Which arguments each native reads, over a few usual calls. */
	Map<String, Set<Integer>> argumentsRead() throws Exception {
		final Map<String, String> failures = new TreeMap<>();
		final Map<String, Set<Integer>> read = new TreeMap<>();
		newWorld();
		for (final String name : new TreeSet<>(
				this.world.program.getJassNativeManager().getUndeclaredNativeNames())) {
			final Set<Integer> indexes = new TreeSet<>();
			read.put(name, indexes);
			for (int variant = 0; (variant < GOOD_NUMBERS.length) && !LEFT_OUT.contains(name); variant++) {
				final Arguments usual = arguments(GOOD_NUMBERS[variant], (variant % 2) == 1, failures);
				line(name, function(name), usual);
				indexes.addAll(usual.read);
			}
		}
		return read;
	}

	private JassFunction function(final String name) {
		return this.world.program.getJassNativeManager().getUndeclaredNative(name);
	}

	@Test
	void noNativeFailsOnStrangeValues() {
		final Map<String, String> failures = Collections.synchronizedMap(new TreeMap<>());
		final Set<String> neverWorked = Collections.synchronizedSet(new TreeSet<>());
		assertTimeoutPreemptively(Duration.ofSeconds(180), () -> checkNatives(failures, neverWorked),
				() -> "it hangs in " + this.now);
		assertEquals("", String.join("\n", lines(failures)));
	}

	private static List<String> lines(final Map<String, String> failures) {
		final List<String> lines = new ArrayList<>();
		failures.forEach((what, line) -> lines.add(what + ": " + line));
		return lines;
	}
}
