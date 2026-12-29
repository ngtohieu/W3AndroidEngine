package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPool;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameRing;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a map with very many trees costs in the frames between the simulation and the screen. */
class ManyTreesTest {
	private static final int CELLS = 960;
	private static final int TREES = 20_000;
	private static final int UNITS = 300;
	private static final int CAPACITY = 32;

	private static final class Forest extends ContinuedGame.Story {
		@Override
		OldSaveWorld.Ground ground() {
			return new OldSaveWorld.Ground() {
				@Override
				public short pathing(final int cellX, final int cellY) {
					return 0;
				}

				@Override
				public int cells() {
					return CELLS;
				}
			};
		}

		@Override
		String units() {
			return "[x0h1]\n" + OldSaveWorld.FIGHTER + "\nacquire=600\nHP=90000\n";
		}

		@Override
		String destructables() {
			return "[xtre]\nHP=50\ntargType=tree\npathTex=own4\npathTexDeath=none\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			final War3ID tree = War3ID.fromString("xtre");
			int made = 0;
			// in rows with a free row between each two
			for (int y = 0; (y < (CELLS / 4)) && (made < TREES); y += 2) {
				for (int x = 0; (x < (CELLS / 4)) && (made < TREES); x++) {
					if ((x % 16) < 14) {
						game.game.createDestructable(tree, (x * 128) + 64, (y * 128) + 64, 0, 1, 0);
						made++;
					}
				}
			}
			assertEquals(TREES, game.game.getDestructables().size());
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < UNITS; i++) {
					game.place("x0h1", i % 2, 1000 + ((i % 20) * 1400), 192 + ((i / 20) * 256));
				}
			}
			if (step == 10) {
				for (int i = 0; i < UNITS; i++) {
					final CUnit unit = game.unit("x0h1", i % 2, i / 2);
					if ((i % 3) != 0) {
						game.order(unit, "CAbilityMove", OrderIds.patrol, unit.getX() + 900, unit.getY(), false);
					}
				}
			}
		}
	}

	private static long bytesOf(final Object object, final Set<Object> seen) {
		if ((object == null) || !seen.add(object)) {
			return 0;
		}
		final Class<?> type = object.getClass();
		if (type.isArray()) {
			final int length = Array.getLength(object);
			final Class<?> of = type.getComponentType();
			if (!of.isPrimitive()) {
				long bytes = 16 + (length * 4L);
				for (int i = 0; i < length; i++) {
					bytes += bytesOf(Array.get(object, i), seen);
				}
				return bytes;
			}
			final int each = (of == byte.class) || (of == boolean.class) ? 1
					: (of == short.class) || (of == char.class) ? 2 : (of == long.class) || (of == double.class) ? 8 : 4;
			return 16 + ((long) length * each);
		}
		if (!type.getName().contains("simthread")) {
			return 0;
		}
		long bytes = 16;
		for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
			for (final Field field : c.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) {
					continue;
				}
				bytes += field.getType() == long.class ? 8 : 4;
				if (!field.getType().isPrimitive()) {
					field.setAccessible(true);
					try {
						bytes += bytesOf(field.get(object), seen);
					}
					catch (final IllegalAccessException e) {
						throw new IllegalStateException(e);
					}
				}
			}
		}
		return bytes;
	}

	/** The arrays of all frames of the ring, each counted once. */
	private static long bytesOf(final SimFrameRing ring) {
		final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		long bytes = 0;
		for (final Object frame : (Object[]) TestObjects.get(ring, "frames")) {
			for (final Field field : SimFrame.class.getFields()) {
				try {
					if (!field.getType().isPrimitive()) {
						final Object part = field.get(frame);
						bytes += bytesOf(part, seen);
					}
				}
				catch (final IllegalAccessException e) {
					throw new IllegalStateException(e);
				}
			}
		}
		return bytes;
	}

	private static long allocated() {
		return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
				.getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	private static final int[] BURSTS = { 1, 2, 5, 20 };

	@Test
	void costOfAFrame() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Forest());
		game.playTo(200);
		int changes = 0;
		for (int round = 0; round < 3; round++) {
			for (final int burst : BURSTS) {
				final SimFrameRing ring = new SimFrameRing(CAPACITY, new RenderEventPool());
				final SimFrameWriter writer = new SimFrameWriter(ring, 0);
				long stepNanos = 0;
				long nanos = 0;
				long bytes = 0;
				int steps = 0;
				byte[] fog = null;
				int fogs = 0;
				for (int i = 0; i < 200; i++) {
					for (int k = 0; (k < burst) && (steps < 400); k++) {
						final long s0 = System.nanoTime();
						game.playTo(game.game.getGameTurnTick() + 1);
						final long b0 = allocated();
						final long s1 = System.nanoTime();
						writer.onStepEnd(game.game);
						nanos += System.nanoTime() - s1;
						bytes += allocated() - b0;
						stepNanos += s1 - s0;
						steps++;
						final SimFrame frame = ring.get(ring.publishedCount() - 1);
						if (frame.fogChanged) {
							fog = Arrays.copyOf(frame.fog, frame.fogLength);
							fogs++;
						}
						assertArrayEquals(game.game.getPlayer(0).getFogOfWar().getFogOfWarBuffer().array(), fog,
								"fog of step " + steps);
					}
					// the screen keeps the last three
					ring.release(ring.publishedCount() - 3);
				}
				System.out.printf("%d steps per picture: %d bytes made and %.1f us per frame, step %.1f us, ring %d bytes%n",
						burst, bytes / steps, nanos / 1000.0 / steps, stepNanos / 1000.0 / steps, bytesOf(ring));
				changes += fogs - 1;
				assertTrue(fogs < (steps / 4), "fogs " + fogs + " of " + steps);
				if (round == 2) {
					// a row for each tree and frame would be some 400 KB
					assertTrue((bytes / steps) < 30_000, (bytes / steps) + " bytes per frame, " + burst + " steps");
					assertTrue(bytesOf(ring) < 6_000_000, bytesOf(ring) + " bytes in the ring, " + burst + " steps");
				}
			}
		}
		assertTrue(changes > 5, "the fog changed " + changes + " times");
		game.close();
	}
}
