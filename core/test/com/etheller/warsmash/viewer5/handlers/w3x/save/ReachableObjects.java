package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.lang.ref.Reference;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Everything that is reachable from some objects, counted by class, and how much each field that holds a list, a set, a
 * map or an array has in it over all objects of its class.
 */
public final class ReachableObjects {
	private static final Map<Class<?>, Field[]> FIELDS = new HashMap<>();

	public final Map<String, Integer> instances = new TreeMap<>();
	public final Map<String, Integer> held = new TreeMap<>();
	private IdentityHashMap<Object, Object[]> foundFrom = new IdentityHashMap<>();
	private final ArrayDeque<Object> open = new ArrayDeque<>();

	public ReachableObjects(final Object... roots) {
		for (final Object root : roots) {
			reach(root, null, root.getClass().getSimpleName());
		}
		Object next;
		while ((next = this.open.poll()) != null) {
			visit(next);
		}
	}

	private static String name(final Object object) {
		// The number of a lambda's class differs from run to run.
		return object.getClass().getName().replaceAll("/0x.*", "").replace("com.etheller.warsmash.viewer5.handlers.w3x.",
				"");
	}

	private void reach(final Object object, final Object from, final String how) {
		if ((object == null) || (object instanceof Class) || (object instanceof ClassLoader) || (object instanceof Thread)
				|| (object instanceof Enum) || (object instanceof Reference) || (object instanceof WeakHashMap)
				|| this.foundFrom.containsKey(object)) {
			return;
		}
		this.foundFrom.put(object, new Object[] { from, how });
		this.instances.merge(name(object), 1, Integer::sum);
		this.open.add(object);
	}

	private void visit(final Object object) {
		if (object instanceof Object[]) {
			for (final Object entry : (Object[]) object) {
				reach(entry, object, "[]");
			}
			return;
		}
		if (object instanceof Collection) {
			for (final Object entry : ((Collection<?>) object).toArray()) {
				reach(entry, object, "()");
			}
		}
		else if (object instanceof Map) {
			for (final Map.Entry<?, ?> entry : new ArrayList<>(((Map<?, ?>) object).entrySet())) {
				reach(entry.getKey(), object, "key");
				reach(entry.getValue(), object, "value");
			}
		}
		if (object.getClass().getName().startsWith("java.") || object.getClass().isArray()) {
			return;
		}
		for (final Field field : fields(object.getClass())) {
			final Object value;
			try {
				value = field.get(object);
			}
			catch (final IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
			final int size = value instanceof WeakHashMap ? 0 : value instanceof Collection ? ((Collection<?>) value).size()
					: value instanceof Map ? ((Map<?, ?>) value).size()
							: (value != null) && value.getClass().isArray() ? Array.getLength(value) : 0;
			if (size > 0) {
				this.held.merge(field.getDeclaringClass().getSimpleName() + "." + field.getName(), size, Integer::sum);
			}
			reach(value, object, field.getName());
		}
	}

	private static Field[] fields(final Class<?> type) {
		return FIELDS.computeIfAbsent(type, key -> {
			final List<Field> fields = new ArrayList<>();
			for (Class<?> at = type; (at != null) && !at.getName().startsWith("java."); at = at.getSuperclass()) {
				for (final Field field : at.getDeclaredFields()) {
					if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
						field.setAccessible(true);
						fields.add(field);
					}
				}
			}
			return fields.toArray(new Field[0]);
		});
	}

	/** How the objects of a class that a test asks for are held, from the root on, with how many are held each way. */
	public <T> Map<String, Integer> ways(final Class<T> type, final Predicate<T> which) {
		final Map<String, Integer> ways = new TreeMap<>();
		for (final Object object : this.foundFrom.keySet()) {
			if (type.isInstance(object) && which.test(type.cast(object))) {
				ways.merge(way(object), 1, Integer::sum);
			}
		}
		return ways;
	}

	private String way(final Object object) {
		final StringBuilder way = new StringBuilder();
		Object at = object;
		while (at != null) {
			final Object[] from = this.foundFrom.get(at);
			way.insert(0, " ." + from[1] + "=" + at.getClass().getSimpleName());
			at = from[0];
		}
		return way.toString();
	}

	/** The numbers stay; the objects themselves may go. */
	public void forgetObjects() {
		this.foundFrom = null;
	}
}
