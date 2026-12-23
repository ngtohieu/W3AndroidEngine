package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.FutureTask;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.FlyerHeightMap;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;

/** The height a destructable stands at that a script makes without one, on low ground beside a rise of 128. */
class NewDestructableHeightTest {
	private static final int CELLS = 64;
	private static final int CORNERS = (CELLS / 4) + 1;

	private final Terrain terrain = TestObjects.allocate(Terrain.class);
	private final FlyerHeightMap flyers;

	NewDestructableHeightTest() {
		final float[] corners = new float[CORNERS * CORNERS];
		for (int i = 0; i < corners.length; i++) {
			corners[i] = (i % CORNERS) > 8 ? 1f : 0f;
		}
		TestObjects.set(this.terrain, "centerOffset", new float[] { 0, 0 });
		TestObjects.set(this.terrain, "mapSize", new int[] { CORNERS, CORNERS });
		TestObjects.set(this.terrain, "columns", CORNERS);
		TestObjects.set(this.terrain, "groundCornerHeights", corners);
		final float[] cells = new float[CELLS * CELLS];
		for (int i = 0; i < cells.length; i++) {
			cells[i] = this.terrain.getGroundHeight(((i % CELLS) * 32f) + 16f, ((i / CELLS) * 32f) + 16f);
		}
		this.flyers = FlyerHeightMap.build(cells, CELLS, CELLS, 32f, 0, 0, 6, 3);
		final FutureTask<FlyerHeightMap> made = new FutureTask<>(() -> this.flyers);
		made.run();
		TestObjects.set(this.terrain, "flyerHeights", made);
	}

	private float height(final float heightForFlyers, final float walkable) {
		return MapViewerDoodads.getNewDestructableHeight(this.terrain, heightForFlyers, (x, y) -> walkable, 860f, 1000f);
	}

	@Test
	void aTypeWithoutAHeightForFlyersStandsOnTheGroundOrWhatIsWalkedOn() {
		assertEquals(0f, height(0f, Float.NEGATIVE_INFINITY));
		assertEquals(40f, height(0f, 40f));
	}

	@Test
	void anyOtherTypeStandsOnTheSmoothedSurface() {
		assertEquals(this.flyers.getLevel(0).getHeight(860f, 1000f), height(100f, 40f));
		assertEquals(this.flyers.getLevel(2).getHeight(860f, 1000f), height(256f, 400f));
		assertEquals(this.flyers.getHeight(860f, 1000f), height(5000f, 400f));
		assertTrue(height(256f, 0f) > 0f, "above the plain ground beside the rise");
	}

	@Test
	void eachLevelIsHalfAsFineAsTheOneBefore() {
		assertEquals(64, this.flyers.getLevel(0).getColumns());
		assertEquals(32, this.flyers.getLevel(1).getColumns());
		assertEquals(16, this.flyers.getLevel(2).getColumns());
		assertEquals(8, this.flyers.getLevel(3).getColumns());
		assertEquals(8, this.flyers.getLevel(9).getColumns());
	}
}
