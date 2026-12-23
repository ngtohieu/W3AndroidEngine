package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** The ground a script gives a corner stays when blight that came before it, out of sight, is seen at last. */
class GroundTypeAfterBlightTest {
	private static final int SIZE = 4;
	private static final int GRASS = 1;
	private static final int BLIGHTED = 2;
	private static final int ROCK = 3;

	private static final class Viewer extends War3MapViewer {
		private boolean sees;

		private Viewer() {
			super(null, null, null, null);
		}

		@Override
		public boolean isPointShownToViewer(final float x, final float y) {
			return this.sees;
		}
	}

	private final Terrain terrain = TestObjects.allocate(Terrain.class);
	private final Viewer viewer = TestObjects.allocate(Viewer.class);

	@BeforeEach
	void makeGround() {
		final Corner[][] corners = new Corner[SIZE][SIZE];
		for (final Corner[] row : corners) {
			for (int x = 0; x < SIZE; x++) {
				row[x] = TestObjects.allocate(Corner.class);
			}
		}
		final List<Object> textures = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			textures.add(TestObjects.allocate(GroundTexture.class));
		}
		TestObjects.set(this.terrain, "corners", new RenderCorners(corners));
		TestObjects.set(this.terrain, "columns", SIZE);
		TestObjects.set(this.terrain, "rows", SIZE);
		TestObjects.set(this.terrain, "viewer", this.viewer);
		TestObjects.set(this.terrain, "centerOffset", new float[2]);
		TestObjects.set(this.terrain, "groundTextures", textures);
		TestObjects.set(this.terrain, "groundTileIds", new ArrayList<>(Arrays.asList(GRASS, BLIGHTED, ROCK)));
		TestObjects.set(this.terrain, "blightTextureIndex", 3);
		TestObjects.set(this.terrain, "blightGroundTile", BLIGHTED);
		TestObjects.set(this.terrain, "groundTextureData", -1);
		TestObjects.set(this.terrain, "groundTextureList", new short[(SIZE - 1) * (SIZE - 1) * 4]);
		for (final String field : new String[] { "shownBlight", "blightPending", "blightGroundPending" }) {
			TestObjects.set(this.terrain, field, new boolean[SIZE * SIZE]);
		}
		TestObjects.set(this.terrain, "pendingBlight", new int[4]);
	}

	private int ground(final int column, final int row) {
		return ((RenderCorners) TestObjects.get(this.terrain, "corners")).getGroundTexture(column, row);
	}

	private void blight(final int column, final int row) {
		((RenderCorners) TestObjects.get(this.terrain, "corners")).setBlighted(column, row, true);
		this.terrain.blightGroundChanged(column * 128, row * 128);
		this.terrain.blightChanged(column * 128, row * 128);
	}

	@Test
	void theLaterGroundStays() {
		blight(1, 1);
		blight(2, 1);
		this.terrain.setGroundTypes(new int[] { 1, 1, ROCK, 0 });
		this.viewer.sees = true;
		this.terrain.updateShownBlight();
		assertEquals(2, ground(1, 1));
		assertEquals(1, ground(2, 1));
		assertTrue(this.terrain.isBlightShown(1, 1));
		assertEquals(0, (int) TestObjects.get(this.terrain, "pendingBlightCount"));
	}

	@Test
	void theLaterBlightCoversTheGround() {
		blight(1, 1);
		this.terrain.setGroundTypes(new int[] { 1, 1, ROCK, 0 });
		this.terrain.blightGroundChanged(128, 128);
		this.viewer.sees = true;
		this.terrain.updateShownBlight();
		assertEquals(1, ground(1, 1));
	}
}
