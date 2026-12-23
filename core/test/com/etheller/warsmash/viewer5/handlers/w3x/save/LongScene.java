package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;

/**
 * Plays a scene for hours and looks at it every ten minutes of the game, to see what grows without the world growing.
 * Not a test: run {@link #main} in the core folder with "scene hours folder"; the scene is TOWERS
 * or the number of units of a {@link StepBenchWorld}. Prints a line for each look and writes the sizes of all collections and
 * arrays reachable from the game, by the field that holds them, to a file of its own.
 */
final class LongScene {
	private static final int LOOK_STEPS = 12000;
	private static final int TIMED_STEPS = 2000;

	interface World {
		CSimulation game();

		void step();

		String describe();

		SavingViewer viewer();
	}

	static World world(final String scene) throws IOException {
		if (scene.equals("TOWERS")) {
			final ContinuedGame story = new ContinuedGame(new TowerDefence());
			TestObjects.set(story.viewer(), "projectiles", new ArrayList<>());
			return new World() {
				@Override
				public CSimulation game() {
					return story.game;
				}

				@Override
				public void step() {
					story.playTo(story.game.getGameTurnTick() + 1);
				}

				@Override
				public String describe() {
					return TowerDefence.describe(story) + " units " + story.game.getUnits().size() + " missiles "
							+ story.game.getProjectiles().size() + " items " + story.game.getItems().size();
				}

				@Override
				public SavingViewer viewer() {
					return (SavingViewer) story.viewer();
				}
			};
		}
		final StepBenchWorld bench = new StepBenchWorld(Integer.parseInt(scene));
		final SavingViewer viewer = SavingViewer.of(bench.game);
		return new World() {
			@Override
			public CSimulation game() {
				return bench.game;
			}

			@Override
			public void step() {
				bench.step();
			}

			@Override
			public String describe() {
				return bench.describe();
			}

			@Override
			public SavingViewer viewer() {
				return viewer;
			}
		};
	}

	/** What the collections held by one field, in all objects that have it, come to. */
	private static final class Held {
		private int holders;
		private long elements;
		private long room;
		private int largest;

		void add(final int size, final int capacity) {
			this.holders++;
			this.elements += size;
			this.room += capacity;
			this.largest = Math.max(this.largest, size);
		}
	}

	/** Walks over everything the game reaches through fields, collections and arrays. */
	static final class Reach {
		private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		private final ArrayDeque<Object[]> open = new ArrayDeque<>();
		final Map<String, Held> held = new TreeMap<>();
		final Map<String, Integer> objects = new TreeMap<>();
		private final Map<Class<?>, List<Field>> fields = new HashMap<>();
		/** What an object was reached from, by which field. */
		private final Map<Object, Object[]> from = new IdentityHashMap<>();
		private Object looking;

		Reach(final Object... roots) {
			for (final Object root : roots) {
				reach(root, root.getClass().getName());
			}
			while (!this.open.isEmpty()) {
				final Object[] next = this.open.poll();
				look(next[0], (String) next[1]);
			}
		}

		private void reach(final Object object, final String path) {
			if ((object != null) && !(object instanceof String) && !(object instanceof Number)
					&& !(object instanceof Boolean) && !(object instanceof Enum) && !(object instanceof Class)
					&& !(object instanceof Thread) && !(object instanceof ClassLoader) && this.seen.add(object)) {
				this.open.add(new Object[] { object, path });
				this.from.put(object, new Object[] { this.looking, path });
			}
		}

		private void look(final Object object, final String path) {
			this.looking = object;
			this.objects.merge(object.getClass().getName(), 1, Integer::sum);
			if (object instanceof Map) {
				final Map<?, ?> map = (Map<?, ?>) object;
				held(path, map.size(), map.size());
				for (final Map.Entry<?, ?> entry : map.entrySet()) {
					reach(entry.getKey(), path + "{key}");
					reach(entry.getValue(), path + "{}");
				}
			}
			else if (object instanceof Collection) {
				held(path, ((Collection<?>) object).size(), ((Collection<?>) object).size());
				for (final Object element : (Collection<?>) object) {
					reach(element, path + "[]");
				}
			}
			else if (object.getClass().isArray()) {
				final int length = Array.getLength(object);
				if (object instanceof Object[]) {
					int used = 0;
					for (final Object element : (Object[]) object) {
						if (element != null) {
							used++;
							reach(element, path + "[]");
						}
					}
					held(path, used, length);
				}
				else {
					held(path, length, length);
				}
				return;
			}
			if (!object.getClass().getName().startsWith("java.")) {
				for (final Field field : fieldsOf(object.getClass())) {
					try {
						reach(field.get(object), field.getDeclaringClass().getName()
								.replaceAll(".*\\.|\\$\\$Lambda.*", "") + "." + field.getName());
					}
					catch (final IllegalAccessException e) {
						throw new IllegalStateException(e);
					}
				}
			}
		}

		/** The units the game no longer has but still reaches, counted by the fields that lead to them. */
		Map<String, Integer> goneUnits(final CSimulation game) {
			final Set<Object> there = Collections.newSetFromMap(new IdentityHashMap<>());
			there.addAll(game.getUnits());
			final Map<String, Integer> ways = new TreeMap<>();
			for (final Object object : this.seen) {
				if ((object instanceof CUnit) && !there.contains(object)) {
					final StringBuilder way = new StringBuilder();
					Object[] step = this.from.get(object);
					for (int i = 0; (i < 14) && (step != null) && (step[0] != null); i++) {
						way.append(" < ").append(step[1]);
						if ((i > 0) && (step[0] instanceof CUnit)) {
							way.append(there.contains(step[0]) ? " of a unit" : " of a gone unit");
							break;
						}
						step = this.from.get(step[0]);
					}
					ways.merge(way.toString(), 1, Integer::sum);
				}
			}
			return ways;
		}

		private void held(final String path, final int size, final int capacity) {
			this.held.computeIfAbsent(path, key -> new Held()).add(size, capacity);
		}

		private List<Field> fieldsOf(final Class<?> type) {
			return this.fields.computeIfAbsent(type, key -> {
				final List<Field> found = new ArrayList<>();
				for (Class<?> at = type; (at != null) && !at.getName().startsWith("java."); at = at.getSuperclass()) {
					for (final Field field : at.getDeclaredFields()) {
						if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
							field.setAccessible(true);
							found.add(field);
						}
					}
				}
				return found;
			});
		}

		private Map<String, Integer> gone = new TreeMap<>();

		void write(final File file) throws IOException {
			try (PrintWriter out = new PrintWriter(file)) {
				this.held.forEach((path, held) -> out.println("held\t" + path + "\t" + held.elements + "\t" + held.room
						+ "\t" + held.holders + "\t" + held.largest));
				this.gone.forEach((way, count) -> out.println("gone\t" + way + "\t" + count));
				this.objects.forEach((type, count) -> out.println("objects\t" + type + "\t" + count));
			}
		}
	}

	static long usedHeap() {
		long least = Long.MAX_VALUE;
		for (int i = 0; i < 4; i++) {
			System.gc();
			least = Math.min(least, ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
		}
		return least;
	}

	public static void main(final String[] args) throws IOException {
		final String scene = args[0];
		final int looks = (int) (Double.parseDouble(args[1]) * 6);
		final File folder = new File(args[2]);
		folder.mkdirs();
		final World world = world(scene);
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final File save = new File(folder, scene + ".w3z");
		final Object checksumLines = TestObjects.get(TestObjects.allocate(SimulationChecksum.class), "GAME_LINES");
		System.out.println("minutes heapKB reachable step_us step_B save_KB save_ms checksum_us checksum_B | world");
		for (int look = 1; look <= looks; look++) {
			while (world.game().getGameTurnTick() < ((look * LOOK_STEPS) - TIMED_STEPS)) {
				world.step();
			}
			final long bytes = threads.getThreadAllocatedBytes(thread);
			final long start = System.nanoTime();
			for (int i = 0; i < TIMED_STEPS; i++) {
				world.step();
			}
			final long stepNanos = (System.nanoTime() - start) / TIMED_STEPS;
			final long stepBytes = (threads.getThreadAllocatedBytes(thread) - bytes) / TIMED_STEPS;
			long sumNanos = Long.MAX_VALUE;
			long sumBytes = 0;
			for (int i = 0; i < 12; i++) {
				final long before = threads.getThreadAllocatedBytes(thread);
				final long at = System.nanoTime();
				SimulationChecksum.compute(world.game());
				sumNanos = Math.min(sumNanos, System.nanoTime() - at);
				sumBytes = threads.getThreadAllocatedBytes(thread) - before;
			}
			long saveNanos = Long.MAX_VALUE;
			for (int i = 0; i < 3; i++) {
				saveNanos = Math.min(saveNanos, world.viewer().saveTo(save));
				SavingViewer.finishWriting();
			}
			final long heap = usedHeap();
			final Reach reach = new Reach(world.game(), checksumLines);
			reach.gone = reach.goneUnits(world.game());
			reach.write(new File(folder, scene + "-" + (look * 10) + ".txt"));
			System.out.printf("%d %d %d %.0f %d %d %.1f %.0f %d | %s%n", look * 10, heap / 1024, reach.seen.size(),
					stepNanos / 1000.0, stepBytes, save.length() / 1024, saveNanos / 1e6, sumNanos / 1000.0, sumBytes,
					world.describe());
		}
	}
}
