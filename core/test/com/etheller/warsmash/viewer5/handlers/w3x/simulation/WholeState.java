package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Every field of every object a game holds, and the static fields of the simulation, to find what a call has written.
 * A list, a set or a map is what one meets when going through it, so its order counts too.
 */
public final class WholeState {
	private static final String ENGINE = "com.etheller.";
	/** The game data as it was read from its files; a row splits its texts at the first question. */
	private static final String DATA = "com.etheller.warsmash.units.";
	private static final String SIMULATION = "com/etheller/warsmash/viewer5/handlers/w3x/simulation";
	private static final Map<Class<?>, Field[]> FIELDS = new HashMap<>();
	private static List<Field> statics;

	private final Map<Object, Object[]> contents = new IdentityHashMap<>();
	private final Map<Field, Object> staticValues = new HashMap<>();

	private WholeState() {
	}

	public static WholeState of(final Object root) {
		final WholeState state = new WholeState();
		final ArrayDeque<Object> open = new ArrayDeque<>();
		open.add(root);
		for (final Field field : statics()) {
			final Object value = read(field, null);
			state.staticValues.put(field, value);
			if (value != null) {
				open.add(value);
			}
		}
		while (!open.isEmpty()) {
			final Object object = open.poll();
			if (state.contents.containsKey(object)) {
				continue;
			}
			final Object[] content = content(object);
			if (content == null) {
				continue;
			}
			state.contents.put(object, content);
			for (final Object part : content) {
				if (part != null) {
					open.add(part);
				}
			}
		}
		return state;
	}

	public int size() {
		return this.contents.size();
	}

	/** The fields that hold something else now, as "Class.field", and the collections as "Class.field in ...". */
	public TreeSet<String> changes() {
		final TreeSet<String> changes = new TreeSet<>();
		for (final Map.Entry<Field, Object> entry : this.staticValues.entrySet()) {
			if (!same(entry.getValue(), read(entry.getKey(), null))) {
				changes.add("static " + name(entry.getKey()));
			}
		}
		final IdentityHashMap<Object, String> changedContainers = new IdentityHashMap<>();
		for (final Map.Entry<Object, Object[]> entry : this.contents.entrySet()) {
			final Object object = entry.getKey();
			final Object[] before = entry.getValue();
			final Object[] now = content(object);
			if (isPlain(object)) {
				final Field[] fields = fields(object.getClass());
				for (int i = 0; i < fields.length; i++) {
					if (!same(before[i], now[i])) {
						changes.add(name(fields[i]));
					}
				}
			}
			else if (!sameAll(before, now)) {
				changedContainers.put(object, object.getClass().getSimpleName());
			}
		}
		if (!changedContainers.isEmpty()) {
			nameContainers(changedContainers, changes);
		}
		return changes;
	}

	private void nameContainers(final IdentityHashMap<Object, String> changed, final TreeSet<String> changes) {
		for (int depth = 0; (depth < 4) && !changed.isEmpty(); depth++) {
			final IdentityHashMap<Object, String> outer = new IdentityHashMap<>();
			for (final Map.Entry<Field, Object> entry : this.staticValues.entrySet()) {
				if (changed.containsKey(entry.getValue())) {
					changes.add("in static " + name(entry.getKey()));
				}
			}
			for (final Map.Entry<Object, Object[]> entry : this.contents.entrySet()) {
				final Object[] before = entry.getValue();
				for (int i = 0; i < before.length; i++) {
					if ((before[i] != null) && changed.containsKey(before[i])) {
						if (isPlain(entry.getKey())) {
							changes.add("in " + name(fields(entry.getKey().getClass())[i]));
						}
						else {
							outer.put(entry.getKey(), "");
						}
					}
				}
			}
			changed.clear();
			changed.putAll(outer);
		}
	}

	private static String name(final Field field) {
		return field.getDeclaringClass().getName().replaceAll(".*\\.", "") + "." + field.getName();
	}

	private static boolean sameAll(final Object[] before, final Object[] now) {
		if (before.length != now.length) {
			return false;
		}
		for (int i = 0; i < before.length; i++) {
			if (!same(before[i], now[i])) {
				return false;
			}
		}
		return true;
	}

	private static boolean same(final Object before, final Object now) {
		return (before == now) || ((before != null) && isValue(before) && before.equals(now));
	}

	private static boolean isValue(final Object object) {
		return (object instanceof Number) || (object instanceof Boolean) || (object instanceof Character)
				|| (object instanceof String) || (object instanceof Packed);
	}

	/** An engine object, or one of libGDX, whose contents are its fields. */
	private static boolean isPlain(final Object object) {
		final String name = object.getClass().getName();
		return !object.getClass().isArray() && !(object instanceof Collection) && !(object instanceof Map)
				&& (name.startsWith(ENGINE) || name.startsWith("com.badlogic.gdx."));
	}

	/** What an object holds, or null for one that is not looked into. */
	private static Object[] content(final Object object) {
		if (isValue(object) || (object instanceof Enum) || (object instanceof Class)) {
			return null;
		}
		final Class<?> type = object.getClass();
		if (type.isArray()) {
			if (type.getComponentType().isPrimitive()) {
				return new Object[] { new Packed(object) };
			}
			return ((Object[]) object).clone();
		}
		if (type.getName().startsWith(DATA)) {
			return null;
		}
		if (object instanceof Map) {
			final List<Object> parts = new ArrayList<>();
			try {
				for (final Map.Entry<?, ?> entry : ((Map<?, ?>) object).entrySet()) {
					parts.add(entry.getKey());
					parts.add(entry.getValue());
				}
			}
			catch (final UnsupportedOperationException exception) {
				return null;
			}
			return parts.toArray();
		}
		if (object instanceof Collection) {
			return ((Collection<?>) object).toArray();
		}
		if (object instanceof Random) {
			return new Object[] { new Packed(serialized(object)) };
		}
		if (object instanceof BitSet) {
			return new Object[] { new Packed(((BitSet) object).toLongArray()) };
		}
		if (object instanceof StringBuilder) {
			return new Object[] { object.toString() };
		}
		if (object instanceof Buffer) {
			if (object instanceof ByteBuffer) {
				final ByteBuffer copy = ((ByteBuffer) object).duplicate();
				copy.clear();
				final byte[] bytes = new byte[copy.remaining()];
				copy.get(bytes);
				return new Object[] { new Packed(bytes) };
			}
			return null;
		}
		if (!isPlain(object)) {
			return null;
		}
		final Field[] fields = fields(type);
		final Object[] values = new Object[fields.length];
		for (int i = 0; i < fields.length; i++) {
			values[i] = read(fields[i], object);
		}
		return values;
	}

	private static byte[] serialized(final Object object) {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
			out.writeObject(object);
		}
		catch (final IOException exception) {
			throw new UncheckedIOException(exception);
		}
		return bytes.toByteArray();
	}

	private static Object read(final Field field, final Object object) {
		try {
			return field.get(object);
		}
		catch (final IllegalAccessException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private static Field[] fields(final Class<?> type) {
		return FIELDS.computeIfAbsent(type, key -> {
			final List<Field> fields = new ArrayList<>();
			for (Class<?> declaring = key; (declaring != null) && (declaring != Object.class); declaring = declaring
					.getSuperclass()) {
				if (!declaring.getName().startsWith("com.")) {
					break;
				}
				for (final Field field : declaring.getDeclaredFields()) {
					if (!Modifier.isStatic(field.getModifiers())) {
						field.setAccessible(true);
						fields.add(field);
					}
				}
			}
			return fields.toArray(new Field[0]);
		});
	}

	/** The static fields of the simulation's classes that can change, themselves or what they hold. */
	private static List<Field> statics() {
		if (statics == null) {
			final List<Field> found = new ArrayList<>();
			for (final String place : System.getProperty("java.class.path").split(java.io.File.pathSeparator)) {
				final Path classes = Path.of(place, SIMULATION);
				// not the classes of the tests
				if (!Files.isDirectory(classes) || !Files.exists(classes.resolve("CSimulation.class"))) {
					continue;
				}
				final List<Path> files;
				try (Stream<Path> stream = Files.walk(classes)) {
					files = stream.filter(file -> file.toString().endsWith(".class")).sorted()
							.collect(Collectors.toList());
				}
				catch (final IOException exception) {
					throw new UncheckedIOException(exception);
				}
				for (final Path file : files) {
					final String name = Path.of(place).relativize(file).toString().replace(".class", "")
							.replace(java.io.File.separatorChar, '.');
					try {
						for (final Field field : Class.forName(name).getDeclaredFields()) {
							final boolean constant = Modifier.isFinal(field.getModifiers())
									&& (field.getType().isPrimitive() || (field.getType() == String.class));
							if (Modifier.isStatic(field.getModifiers()) && !constant && !field.isSynthetic()) {
								field.setAccessible(true);
								found.add(field);
							}
						}
					}
					catch (final ClassNotFoundException | LinkageError error) {
						throw new IllegalStateException(name, error);
					}
				}
			}
			statics = found;
		}
		return statics;
	}

	/** The numbers of an array. */
	private static final class Packed {
		private final Object array;

		Packed(final Object array) {
			final int length = Array.getLength(array);
			this.array = Array.newInstance(array.getClass().getComponentType(), length);
			System.arraycopy(array, 0, this.array, 0, length);
		}

		@Override
		public boolean equals(final Object other) {
			return (other instanceof Packed)
					&& Arrays.deepEquals(new Object[] { this.array }, new Object[] { ((Packed) other).array });
		}

		@Override
		public int hashCode() {
			return Arrays.deepHashCode(new Object[] { this.array });
		}
	}
}
