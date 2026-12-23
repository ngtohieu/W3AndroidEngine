package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/** The walking distances the computer player measures from its town. */
class AIWalkingTest {
	private static final int REFRESH_TICKS = (int) (60f / WarsmashConstants.SIMULATION_STEP_TIME);

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private PathingGrid grid;

	/** A map of one character per cell, the first row the lowest: '#' cannot be walked on. */
	private void map(final String... rows) throws IOException {
		final short[] pathing = new short[rows.length * rows[0].length()];
		for (int y = 0; y < rows.length; y++) {
			for (int x = 0; x < rows[y].length(); x++) {
				pathing[(y * rows[y].length()) + x] = rows[y].charAt(x) == '#' ? PathingFlags.UNWALKABLE : 0;
			}
		}
		map(rows[0].length(), rows.length, pathing);
	}

	private void map(final int width, final int height, final short[] pathing) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = width;
		wpm.getSize()[1] = height;
		wpm.setPathing(pathing);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.ai, "simulation", this.game);
		TestObjects.set(this.ai, "attackCaptain", new AICaptain());
	}

	/** The middle of a cell. */
	private static float at(final int cell) {
		return (cell * 32f) + 16f;
	}

	private AIWalking from(final int cellX, final int cellY) {
		return AIWalking.of(this.ai, at(cellX), at(cellY));
	}

	private void tick(final int tick) {
		TestObjects.set(this.game, "gameTurnTick", tick);
	}

	/** A structure that covers whole cells, the lowest left one given. */
	private PathingGrid.RemovablePathingMapInstance build(final int cellX, final int cellY, final int width,
			final int height) {
		final int[] pixels = new int[width * height];
		Arrays.fill(pixels, 0xFFFF00FF);
		return this.grid.blitRemovablePathingOverlayTexture((cellX + (width / 2)) * 32f, (cellY + (height / 2)) * 32f, 270,
				new ArgbImage(width, height, pixels));
	}

	@Test
	void openGroundIsWalkedInEightDirectionsAndTheKnightsMovesBetween() throws IOException {
		map(16, 16, new short[256]);
		final AIWalking walking = from(2, 2);
		assertEquals(0f, walking.distanceTo(at(2), at(2)));
		assertEquals(320f, walking.distanceTo(at(12), at(2)), 0.01f);
		assertEquals(320f * Math.sqrt(2), walking.distanceTo(at(12), at(12)), 0.01f);
		assertEquals(160f * Math.sqrt(5), walking.distanceTo(at(12), at(7)), 0.01f);
	}

	@Test
	void aSaveKeepsAHalfDoneSearchOfTerrainThatHasChangedSince() throws IOException {
		final int size = 96;
		final short[] pathing = new short[size * size];
		final Random random = new Random(5);
		for (int i = 0; i < pathing.length; i++) {
			pathing[i] = random.nextInt(5) == 0 ? PathingFlags.UNWALKABLE : 0;
		}
		map(size, size, pathing);
		final AIWalking walking = from(40, 40);
		walking.distanceTo(at(60), at(50));
		build(44, 44, 6, 6);
		walking.distanceTo(at(70), at(60));
		for (int round = 0; round < 2; round++) {
			final float[] distances = ((float[]) TestObjects.get(walking, "distances")).clone();
			final Object heap = TestObjects.get(walking, "heap");
			walking.beginSave();
			walking.finishLoad();
			assertArrayEquals(distances, (float[]) TestObjects.get(walking, "distances"));
			final Object loaded = TestObjects.get(walking, "heap");
			final int left = (int) TestObjects.get(heap, "size");
			assertEquals(round == 0, left > 0, "still to go on from");
			assertEquals(left, TestObjects.get(loaded, "size"));
			assertArrayEquals(Arrays.copyOf((long[]) TestObjects.get(heap, "entries"), left),
					Arrays.copyOf((long[]) TestObjects.get(loaded, "entries"), left));
			TestObjects.call(walking, "settle", new Class<?>[] { int.class }, size * size);
		}
	}

	@Test
	void theWayGoesRoundAWall() throws IOException {
		map("........", //
				".######.", //
				"........");
		// Straight up would be 64: a cell left, two up and one back.
		assertEquals(128f, from(1, 0).distanceTo(at(1), at(2), 0));
	}

	@Test
	void noWayLeadsThroughTheCornerOfTwoWalls() throws IOException {
		map("..##", //
				"..##", //
				"##..", //
				"##..");
		assertEquals(-1f, from(0, 0).distanceTo(at(3), at(3), 0));
	}

	@Test
	void aBlockedPlaceCountsByTheNearestOpenCellUpToThreeCellsOff() throws IOException {
		map("..........", //
				"..........");
		final AIWalking open = from(0, 0);
		assertEquals(-1f, open.distanceTo(at(3), at(20)), "far outside the map");
		map("...####...", //
				"...####...");
		assertEquals(64f, from(0, 0).distanceTo(at(3), at(0)), 0.01f);
		assertEquals(-1f, from(0, 0).distanceTo(at(3), at(0), 0), "the cell itself");
		assertEquals(-1f, from(0, 0).distanceTo(at(9), at(0)), "behind the wall");
		map("...#########", //
				"...#########");
		assertEquals(64f, from(0, 0).distanceTo(at(5), at(0)), 0.01f, "three cells off");
		assertEquals(-1f, from(0, 0).distanceTo(at(6), at(0)), "four cells off");
	}

	@Test
	void theWalkStartsAtTheOpenCellNearestTheHall() throws IOException {
		map(24, 24, new short[24 * 24]);
		build(4, 4, 8, 8);
		// The hall has the cells 4 to 11. The open cells nearest its middle are four right of it and four above, and the
		// lower row comes first.
		assertEquals(0f, from(8, 8).distanceTo(at(12), at(8), 0));
		assertEquals(320f, from(8, 8).distanceTo(at(22), at(8)));
		assertTrue(from(8, 8).distanceTo(at(3), at(8), 0) > (9 * 32f), "the hall itself is walked round");
	}

	/** Every distance found by going over all steps until none shortens any. */
	private static float[] everyWay(final boolean[] open, final int width, final int height, final int start) {
		final float[] distances = new float[open.length];
		Arrays.fill(distances, Float.MAX_VALUE);
		distances[start] = 0;
		boolean changed = true;
		while (changed) {
			changed = false;
			for (int cell = 0; cell < open.length; cell++) {
				if (distances[cell] == Float.MAX_VALUE) {
					continue;
				}
				for (int dy = -2; dy <= 2; dy++) {
					for (int dx = -2; dx <= 2; dx++) {
						final int x = (cell % width) + dx;
						final int y = (cell / width) + dy;
						final int longer = Math.max(Math.abs(dx), Math.abs(dy));
						if ((longer == 0) || ((longer == 2) && ((Math.abs(dx) + Math.abs(dy)) != 3)) || (x < 0)
								|| (y < 0) || (x >= width) || (y >= height)
								|| !isStepOpen(open, width, cell % width, cell / width, dx, dy)) {
							continue;
						}
						final float next = distances[cell] + (32f * (float) StrictMath.hypot(dx, dy));
						if (next < distances[(y * width) + x]) {
							distances[(y * width) + x] = next;
							changed = true;
						}
					}
				}
			}
		}
		return distances;
	}

	/** All cells the line of the step runs through or along: both beside a diagonal, both halfway of a knight's move. */
	private static boolean isStepOpen(final boolean[] open, final int width, final int x, final int y, final int dx,
			final int dy) {
		boolean free = open[((y + dy) * width) + x + dx];
		if ((Math.abs(dx) == 1) && (Math.abs(dy) == 1)) {
			free &= open[(y * width) + x + dx] && open[((y + dy) * width) + x];
		}
		else if (Math.abs(dx) == 2) {
			free &= open[(y * width) + x + (dx / 2)] && open[((y + dy) * width) + x + (dx / 2)];
		}
		else if (Math.abs(dy) == 2) {
			free &= open[((y + (dy / 2)) * width) + x] && open[((y + (dy / 2)) * width) + x + dx];
		}
		return free;
	}

	@Test
	void theDistancesAreTheShortestOnesWhateverTheOrderOfTheQuestions() throws IOException {
		final Random random = new Random(5);
		int reached = 0;
		int cutOff = 0;
		for (int round = 0; round < 40; round++) {
			final int width = 12 + random.nextInt(20);
			final int height = 12 + random.nextInt(20);
			final short[] pathing = new short[width * height];
			final boolean[] open = new boolean[pathing.length];
			for (int i = 0; i < pathing.length; i++) {
				open[i] = random.nextInt(10) >= 3;
				pathing[i] = open[i] ? 0 : PathingFlags.UNWALKABLE;
			}
			final int start = random.nextInt(pathing.length);
			open[start] = true;
			pathing[start] = 0;
			map(width, height, pathing);
			tick(0);
			TestObjects.set(this.ai, "walking", null);
			final AIWalking walking = from(start % width, start / width);
			final float[] expected = everyWay(open, width, height, start);
			for (int question = 0; question < 200; question++) {
				final int cell = random.nextInt(pathing.length);
				final float distance = walking.distanceTo(at(cell % width), at(cell / width), 0);
				if (expected[cell] == Float.MAX_VALUE) {
					assertEquals(-1f, distance, "round " + round + " cell " + cell);
					cutOff++;
				}
				else {
					assertEquals(expected[cell], distance, 0.01f, "round " + round + " cell " + cell);
					reached++;
				}
			}
		}
		assertTrue((reached > 1000) && (cutOff > 1000), reached + " reached, " + cutOff + " cut off");
	}

	@Test
	void aTownThatMovedALittleKeepsItsSearch() throws IOException {
		map(40, 40, new short[1600]);
		final AIWalking first = AIWalking.of(this.ai, 300, 300);
		assertSame(first, AIWalking.of(this.ai, 300 + 256, 300 - 256));
		assertNotSame(first, AIWalking.of(this.ai, 300 + 257, 300));
		assertEquals(0f, AIWalking.of(this.ai, 300 + 257, 300).distanceTo(300 + 257, 300));
	}

	@Test
	void aSearchOverUnchangedGroundStandsAndANewStructureEndsIt() throws IOException {
		map(40, 8, new short[320]);
		tick(0);
		final AIWalking first = from(2, 2);
		// The last cell settled leaves nothing to reach: the search is complete.
		for (int cell = 0; cell < 320; cell++) {
			first.distanceTo(at(cell % 40), at(cell / 40), 0);
		}
		tick((2 * REFRESH_TICKS) + 1);
		assertSame(first, from(2, 2), "nothing was built");

		final float straight = first.distanceTo(at(30), at(2));
		build(10, 0, 2, 6);
		assertEquals(straight, from(2, 2).distanceTo(at(30), at(2)), "read again only after a while");
		tick((4 * REFRESH_TICKS) + 3);
		final float round = from(2, 2).distanceTo(at(30), at(2));
		assertTrue(round > (straight + 32f), round + " after " + straight);
	}

	@Test
	void theSearchMadeAheadTakesOverWithTheNewStructureInIt() throws IOException {
		map(40, 8, new short[320]);
		this.ai.attackCaptain.setHome(at(2), at(2));
		tick(0);
		final float straight = from(2, 2).distanceTo(at(30), at(2));
		build(10, 0, 2, 6);
		for (int tick = 1; tick <= (REFRESH_TICKS + 8); tick++) {
			tick(tick);
			this.ai.ticks++;
			AIWalking.warm(this.ai);
		}
		// One refresh only: a question by itself would still use the old search for as long again.
		final float round = from(2, 2).distanceTo(at(30), at(2));
		assertTrue(round > (straight + 32f), round + " after " + straight);

		TestObjects.set(this.ai, "walking", null);
		TestObjects.set(this.ai, "walkingNext", null);
		TestObjects.set(this.ai, "walkingSpare", null);
		assertEquals(from(2, 2).distanceTo(at(30), at(2)), round, "as a search made now");
	}

	@Test
	void aSearchFromElsewhereLeavesTheOneFromTheCaptainsHomeAlone() throws IOException {
		map(80, 80, new short[6400]);
		this.ai.attackCaptain.setHome(at(5), at(5));
		final AIWalking home = from(5, 5);
		assertEquals(64f, from(40, 40).distanceTo(at(42), at(40)), 0.01f);
		assertSame(home, from(5, 5));
		assertEquals(64f, from(5, 40).distanceTo(at(7), at(40)), 0.01f);
		assertSame(home, from(5, 5));
	}

	@Test
	void aSearchFromElsewhereSeesAStructureAtOnce() throws IOException {
		map(80, 8, new short[640]);
		this.ai.attackCaptain.setHome(at(2), at(2));
		final float straight = from(40, 2).distanceTo(at(60), at(2));
		build(50, 0, 2, 6);
		final float round = from(40, 2).distanceTo(at(60), at(2));
		assertTrue(round > (straight + 32f), round + " after " + straight);
	}

	@Test
	void aSearchFromElsewhereBeginsWithTheFirstQuestion() throws IOException {
		map(80, 80, new short[6400]);
		this.ai.attackCaptain.setHome(at(5), at(5));
		from(40, 40).distanceTo(at(60), at(40));
		build(50, 38, 2, 6);
		final float[] distances = (float[]) TestObjects.get(from(40, 40), "distances");
		assertEquals(-20 * 32f, distances[(40 * 80) + 60], 0.01f, "the arrays wait untouched");
		assertEquals(64f, from(40, 40).distanceTo(at(42), at(40)), 0.01f);
		assertEquals(Float.MAX_VALUE, distances[(40 * 80) + 60]);
		assertTrue(from(40, 40).distanceTo(at(60), at(40)) > (21 * 32f), "round the structure");
	}

	@Test
	void theSearchesFromThreePlacesAreKept() throws IOException {
		map(80, 80, new short[6400]);
		this.ai.attackCaptain.setHome(at(5), at(5));
		final AIWalking[] searches = new AIWalking[3];
		for (int i = 0; i < 3; i++) {
			searches[i] = from(40, 20 + (20 * i));
			assertEquals(64f, searches[i].distanceTo(at(42), at(20 + (20 * i))), 0.01f);
		}
		for (int i = 0; i < 3; i++) {
			assertSame(searches[i], from(40, 20 + (20 * i)));
			assertEquals(64f, searches[i].distanceTo(at(38), at(20 + (20 * i))), 0.01f);
		}
		final AIWalking fourth = from(10, 70);
		assertSame(searches[0], fourth, "the one not asked for the longest time makes room");
		assertEquals(64f, fourth.distanceTo(at(12), at(70)), 0.01f);
		build(39, 40, 2, 4);
		assertTrue(from(40, 60).distanceTo(at(42), at(36)) > (24 * 32f));
		assertEquals(64f, from(40, 20).distanceTo(at(42), at(20)), 0.01f);
	}

	@Test
	void aSaveKeepsTheSearchesFromAllPlaces() throws IOException {
		map(64, 64, new short[64 * 64]);
		this.ai.attackCaptain.setHome(at(2), at(2));
		final int[][] places = { { 30, 30 }, { 50, 10 }, { 10, 50 } };
		final float[] before = new float[places.length];
		final AIWalking[] searches = new AIWalking[places.length];
		for (int i = 0; i < places.length; i++) {
			searches[i] = from(places[i][0], places[i][1]);
			before[i] = searches[i].distanceTo(at(40), at(44));
		}
		this.ai.beginSave();
		// What a save leaves out.
		for (final AIWalking search : searches) {
			for (final String field : new String[] { "distances", "heap", "pocket", "seen" }) {
				TestObjects.set(search, field, null);
			}
		}
		this.ai.finishLoad();
		for (int i = 0; i < places.length; i++) {
			assertSame(searches[i], from(places[i][0], places[i][1]));
			assertEquals(before[i], searches[i].distanceTo(at(40), at(44)));
		}
	}

	@Test
	void aPlaceShutInByWallsDoesNotCostASearchOfTheWholeMap() throws IOException {
		map(200, 200, new short[40000]);
		for (int i = 0; i <= 10; i++) {
			this.grid.setCellPathing(20 + i, 20, PathingFlags.UNWALKABLE);
			this.grid.setCellPathing(20 + i, 30, PathingFlags.UNWALKABLE);
			this.grid.setCellPathing(20, 20 + i, PathingFlags.UNWALKABLE);
			this.grid.setCellPathing(30, 20 + i, PathingFlags.UNWALKABLE);
		}
		final AIWalking walking = from(10, 25);
		assertEquals(-1f, walking.distanceTo(at(25), at(25), 0));
		assertEquals(false, TestObjects.call(walking, "complete", new Class<?>[0]), "the rest of the map is not searched");
		this.grid.setCellPathing(20, 25, (short) 0);
		assertEquals(15 * 32f, walking.distanceTo(at(25), at(25), 0), 0.01f, "through the gap");
	}

	@Test
	void theDistancesFromOnePlaceAfterAnotherAreThoseOfNewSearches() throws IOException {
		final Random random = new Random(11);
		final int width = 60;
		final int height = 50;
		final short[] pathing = new short[width * height];
		final boolean[] open = new boolean[pathing.length];
		for (int i = 0; i < pathing.length; i++) {
			open[i] = random.nextInt(10) >= 3;
			pathing[i] = open[i] ? 0 : PathingFlags.UNWALKABLE;
		}
		map(width, height, pathing);
		// The home off the map, so that every place is elsewhere.
		this.ai.attackCaptain.setHome(-5000, -5000);
		for (int round = 0; round < 60; round++) {
			int start = random.nextInt(open.length);
			while (!open[start]) {
				start = random.nextInt(open.length);
			}
			// Something is built or felled, which begins a new search.
			final int changed = (start + 1 + random.nextInt(open.length - 1)) % open.length;
			open[changed] = !open[changed];
			this.grid.setCellPathing(changed % width, changed / width, open[changed] ? 0 : PathingFlags.UNWALKABLE);
			final float[] expected = everyWay(open, width, height, start);
			// Few questions leave the search small, many run it over the whole map.
			final int questions = (round % 3) == 0 ? 50 : 1;
			for (int question = 0; question < questions; question++) {
				final int cell = random.nextInt(open.length);
				assertEquals(expected[cell] == Float.MAX_VALUE ? -1f : expected[cell],
						from(start % width, start / width).distanceTo(at(cell % width), at(cell / width), 0), 0.01f,
						"round " + round + " cell " + cell);
			}
		}
	}

	@Test
	void twoPlacesAskedForInTurnsAreSearchedInTheSameFewArrays() throws IOException {
		map(100, 100, new short[100 * 100]);
		final AICaptain captain = (AICaptain) TestObjects.get(this.ai, "attackCaptain");
		captain.setHome(at(80), at(80));
		final Set<Object> arrays = Collections.newSetFromMap(new IdentityHashMap<>());
		for (int tick = 1; tick <= 2000; tick++) {
			tick(tick);
			this.ai.ticks++;
			AIWalking.warm(this.ai);
			if ((tick % 100) == 0) {
				assertEquals(32f, from(10, 10).distanceTo(at(11), at(10)));
			}
			for (final String search : new String[] { "walking", "walkingNext", "walkingSpare" }) {
				final Object found = TestObjects.get(this.ai, search);
				if (found != null) {
					arrays.add(TestObjects.get(found, "distances"));
				}
			}
		}
		assertTrue(arrays.size() <= 3, arrays.size() + " arrays");
	}

	@Test
	void aSearchWithALimitFindsTheSameWaysAndGoesNoFarther() throws IOException {
		final Random random = new Random(7);
		final short[] pathing = new short[128 * 128];
		for (int i = 0; i < pathing.length; i++) {
			pathing[i] = random.nextInt(4) == 0 ? (short) PathingFlags.UNWALKABLE : 0;
		}
		map(128, 128, pathing);
		final AIWalking whole = from(64, 64);
		float[] kept = null;
		for (int round = 0; round < 3; round++) {
			final AIWalking near = AIWalking.borrow(this.ai, at(64), at(64));
			for (int i = 0; i < 200; i++) {
				final float x = at(random.nextInt(128));
				final float y = at(random.nextInt(128));
				final float way = whole.distanceTo(x, y);
				assertEquals(way > 800 ? -1 : way, near.distanceWithin(x, y, 800));
			}
			final float[] distances = (float[]) TestObjects.get(near, "distances");
			int reached = 0;
			for (final float distance : distances) {
				reached += Float.floatToRawIntBits(distance) < 0 ? 1 : 0;
			}
			assertTrue(reached < 2600, reached + " cells");
			AIWalking.giveBack(this.ai, near, 800);
			for (int i = 0; i < distances.length; i++) {
				assertTrue(distances[i] == Float.MAX_VALUE, "cell " + i + " left behind");
			}
			assertTrue((kept == null) || (kept == distances), "new arrays");
			kept = distances;
		}
	}

	/** Writes the class's fields as 0.6.29 did: the arrays themselves, and nothing packed. */
	@SuppressWarnings("unchecked")
	private static void storeAsBefore(final Class<?> type, final String... arrays) throws ReflectiveOperationException {
		final List<Field> fields = new ArrayList<>();
		for (final Field field : type.getDeclaredFields()) {
			final boolean kept = Arrays.asList(arrays).contains(field.getName());
			if (!Modifier.isStatic(field.getModifiers()) && (kept || (!field.getName().startsWith("saved")
					&& (field.getAnnotation(SavedTransient.class) == null)))) {
				field.setAccessible(true);
				fields.add(field);
			}
		}
		((Map<Class<?>, Object>) savedClasses("FIELDS")).put(type, fields);
	}

	private static Map<?, ?> savedClasses(final String name) throws ReflectiveOperationException {
		final Field cache = SavedObjectGraph.class.getDeclaredField(name);
		cache.setAccessible(true);
		return (Map<?, ?>) cache.get(null);
	}

	private static void storeAsNow() throws ReflectiveOperationException {
		for (final Class<?> type : new Class<?>[] { AIWalking.class, AILand.class }) {
			savedClasses("FIELDS").remove(type);
			savedClasses("FIELD_PLANS").remove(type);
		}
	}

	@Test
	void aSaveOfTheVersionBeforeSearchesWerePackedMakesThemAnew() throws Exception {
		map(64, 64, new short[64 * 64]);
		this.ai.attackCaptain.setHome(at(10), at(10));
		assertEquals(20 * 32f, from(10, 10).distanceTo(at(30), at(10)), 0.01f);
		this.ai.walkingNext = AIWalking.borrow(this.ai, at(10), at(10));
		this.ai.land = new AILand(this.grid);
		final SavedObjectGraph.Rules rules = new SavedObjectGraph.Rules() {
			@Override
			public String externalName(final Object object) {
				return object == AIWalkingTest.this.game ? "game" : object == AIWalkingTest.this.grid ? "grid" : null;
			}

			@Override
			public boolean isInPlace(final Object object) {
				return false;
			}

			@Override
			public boolean isDropped(final Object object) {
				return false;
			}

			@Override
			public Object replace(final Object object) {
				return object;
			}

			@Override
			public Object resolveExternal(final String name) {
				return "game".equals(name) ? AIWalkingTest.this.game : AIWalkingTest.this.grid;
			}

			@Override
			public void reportDropped(final Class<?> holder, final String field, final Object object) {
				throw new IllegalStateException(holder + " " + field);
			}
		};
		final ByteArrayOutputStream bodies = new ByteArrayOutputStream();
		final byte[] table;
		storeAsNow();
		storeAsBefore(AIWalking.class, "distances", "heap");
		storeAsBefore(AILand.class, "masses", "queue");
		try (DataOutputStream out = new DataOutputStream(bodies)) {
			final SavedObjectGraph.Writer writer = new SavedObjectGraph.Writer(rules, out);
			writer.writeRoot(this.ai);
			table = writer.finishTable();
		}
		finally {
			storeAsNow();
		}
		assertTrue(new String(table, StandardCharsets.ISO_8859_1).contains("AIWalking#distances#[F"));
		SavedObjectGraph.checkClassesMatch(table);
		final AIController loaded = (AIController) new SavedObjectGraph.Reader(rules, table,
				new DataInputStream(new ByteArrayInputStream(bodies.toByteArray()))).readRoot();
		assertTrue((loaded.walking != null) && (loaded.walkingNext != null) && (loaded.land != null));
		loaded.finishLoad();
		assertNull(loaded.walkingNext);
		assertNull(loaded.land);
		assertEquals(20 * 32f, AIWalking.of(loaded, at(10), at(10)).distanceTo(at(30), at(10)), 0.01f);
	}
}
