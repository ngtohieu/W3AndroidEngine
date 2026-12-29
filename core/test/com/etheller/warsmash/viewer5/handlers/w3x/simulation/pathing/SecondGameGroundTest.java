package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.SharedGraph;

/** The parts and regions a second game on the same ground takes over are the ones it would find, bit for bit. */
class SecondGameGroundTest {
	private static final float[] COLLISIONS = { 16f, 31f, 32f, 48f };

	/** Counts the points that were tested one by one, which taking the finished parts and regions needs none of. */
	private static final class CountingGrid extends PathingGrid {
		private int tests;

		CountingGrid(final War3MapWpm wpm) {
			super(wpm, new float[] { 0, 0 });
		}

		@Override
		public boolean isFootprintPathable(final int firstX, final int firstY, final int cells,
				final MovementType pathingType) {
			this.tests++;
			return super.isFootprintPathable(firstX, firstY, cells, pathingType);
		}
	}

	private static CountingGrid grid(final int size) throws IOException {
		final Random random = new Random(5);
		final short[] pathing = new short[size * size];
		for (int i = 0; i < pathing.length; i++) {
			final double drawn = random.nextDouble();
			pathing[i] = drawn < 0.1 ? PathingFlags.UNWALKABLE : drawn < 0.15 ? PathingFlags.UNSWIMABLE : 0;
			if ((((i % size) % 50) == 49) && (((i / size) % 40) > 3)) {
				pathing[i] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE);
			}
		}
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = size;
		wpm.getSize()[1] = size;
		wpm.setPathing(pathing);
		return new CountingGrid(wpm);
	}

	/** Of the size of a phone's and nearly empty, however much the tests before this one have left in the real one. */
	private static final SharedGraph.Heap ROOMY = new SharedGraph.Heap() {
		@Override
		public long max() {
			return 256L << 20;
		}

		@Override
		public long used() {
			return 32L << 20;
		}
	};

	private static SharedGraph prewarmed(final PathingGrid grid) {
		final SharedGraph graph = new SharedGraph();
		graph.useHeap(ROOMY);
		for (final float collision : COLLISIONS) {
			graph.prewarmParts(grid, MovementType.FOOT, collision);
		}
		graph.prewarmParts(grid, MovementType.AMPHIBIOUS, 32f);
		return graph;
	}

	/** Everything the entries hold; the arrays that are made larger than needed up to what is used of them. */
	private static List<String> state(final SharedGraph graph) throws Exception {
		final List<String> state = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			final Object reference = ((Object[]) TestObjects.get(graph, "reachability"))[i];
			add(state, reference == null ? null : ((java.lang.ref.SoftReference<?>) reference).get());
		}
		for (final Object regions : (Object[]) TestObjects.get(graph, "regionGraphs")) {
			add(state, regions);
		}
		return state;
	}

	private static void add(final List<String> state, final Object entry) throws Exception {
		if (entry == null) {
			state.add("none");
			return;
		}
		for (final Field field : entry.getClass().getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers()) || field.getName().startsWith("gather")
					|| field.getName().equals("floodStack") || field.getName().equals("localLabels")) {
				continue;
			}
			field.setAccessible(true);
			final Object value = field.get(entry);
			if ((value == null) || !value.getClass().isArray()) {
				state.add(field.getName() + " " + value);
				continue;
			}
			final int used = field.getName().matches("region(Cluster|Link.*|Center.)")
					? (int) TestObjects.get(entry, "regionsUsed")
					: field.getName().matches("link(To|Rect)") ? (int) TestObjects.get(entry, "linksUsed")
							: field.getName().matches("region(Stamp|Cost|Parent|Pos)|met") ? 0 : Array.getLength(value);
			int hash = 1;
			for (int i = 0; i < used; i++) {
				hash = (31 * hash) + Array.get(value, i).hashCode();
			}
			state.add(field.getName() + " " + used + " " + hash);
		}
	}

	@BeforeEach
	void forget() {
		KeptBetweenGames.release();
	}

	@Test
	void aSecondGameOnTheGroundTakesWhatTheFirstFound() throws Exception {
		final CountingGrid first = grid(200);
		final List<String> found = state(prewarmed(first));
		final CountingGrid second = grid(200);
		assertEquals(found, state(prewarmed(second)));
		assertTrue(first.tests > (200 * 200), "tests of the first game: " + first.tests);
		assertEquals(0, second.tests, "points tested again");
	}

	@Test
	void aFullHeapLeavesTheRegionsOut() throws Exception {
		final SharedGraph graph = new SharedGraph();
		graph.useHeap(new SharedGraph.Heap() {
			@Override
			public long max() {
				return ROOMY.max();
			}

			@Override
			public long used() {
				return ROOMY.max() - 1;
			}
		});
		graph.prewarmParts(grid(200), MovementType.FOOT, 32f);
		assertNull(TestObjects.get(graph, "regionGraphs"));
	}

	@Test
	void anotherGroundIsFoundForItself() throws Exception {
		final CountingGrid other = grid(200);
		for (int x = 0; x < 200; x++) {
			other.setCellPathing(x, 100, PathingFlags.UNWALKABLE);
		}
		final List<String> alone = state(prewarmed(other));
		KeptBetweenGames.release();
		final List<String> plain = state(prewarmed(grid(200)));
		assertNotEquals(plain, alone);
		assertEquals(alone, state(prewarmed(other)));
		assertEquals(plain, state(prewarmed(grid(200))));
	}

	@Test
	void aChangeOfTheGroundInOneGameStaysThere() throws Exception {
		final List<String> found = state(prewarmed(grid(200)));
		final PathingGrid changing = grid(200);
		final SharedGraph graph = prewarmed(changing);
		for (int x = 40; x < 80; x++) {
			changing.setCellPathing(x, 100, PathingFlags.UNWALKABLE);
			for (final float collision : COLLISIONS) {
				graph.regionGraph(changing, MovementType.FOOT, collision, collision == 32f).makeAll(changing);
				graph.canReach(changing, MovementType.FOOT, collision, 200, 200, 6000, 6000, 0f);
			}
		}
		assertEquals(found, state(prewarmed(grid(200))));
	}
}
