package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;

/** What an instance is drawn with is what it was packed with, whichever rows of the bone texture are sent. */
class BoneAtlasTest {
	private static final int ROW = BoneAtlas.WIDTH * 4;

	/** Holds what the textures were sent. */
	private static final class Textures extends NoDrawing {
		private final Map<Integer, float[]> texels = new HashMap<>();
		private int names;
		private int bound;
		private int uploads;
		private int rows;

		@Override
		public int glGenTexture() {
			return ++this.names;
		}

		@Override
		public void glBindTexture(final int target, final int texture) {
			this.bound = texture;
		}

		@Override
		public void glTexImage2D(final int target, final int level, final int internalformat, final int width,
				final int height, final int border, final int format, final int type, final Buffer pixels) {
			this.texels.put(this.bound, new float[width * height * 4]);
		}

		@Override
		public void glTexSubImage2D(final int target, final int level, final int xoffset, final int yoffset,
				final int width, final int height, final int format, final int type, final Buffer pixels) {
			assertEquals(BoneAtlas.WIDTH, width);
			assertEquals(height * ROW, pixels.remaining());
			((FloatBuffer) pixels).get(this.texels.get(this.bound), yoffset * ROW, height * ROW);
			this.uploads++;
			this.rows += height;
		}
	}

	private static final class Packed {
		private final BoneAtlas.Place place = new BoneAtlas.Place(null);
		private final float[] matrices;
		private boolean changed = true;

		private Packed(final int bones) {
			this.matrices = new float[bones * 16];
		}

		private void pose(final Random random) {
			for (int i = 0; i < this.matrices.length; i++) {
				this.matrices[i] = random.nextFloat();
			}
			this.changed = true;
		}

		private void pack(final BoneAtlas atlas) {
			if (!atlas.keeps(this.place, this.matrices.length, this.changed)) {
				atlas.add(this.place, this.matrices);
			}
			this.changed = false;
		}
	}

	private static float[] drawnFrom(final Textures gl, final BoneAtlas atlas) {
		return gl.texels.get((Integer) TestObjects.get(atlas.getTexture(), "texture"));
	}

	private static void assertPacked(final Packed packed, final float[] texels) {
		final int base = packed.place.getBase();
		if (packed.matrices.length <= ROW) {
			assertEquals(base / BoneAtlas.WIDTH, ((base + (packed.matrices.length / 4)) - 1) / BoneAtlas.WIDTH);
		}
		else {
			assertEquals(0, base % BoneAtlas.WIDTH);
		}
		for (int i = 0; i < packed.matrices.length; i++) {
			assertEquals(packed.matrices[i], texels[(base * 4) + i]);
		}
	}

	@Test
	void everythingIsDrawnWithWhatItWasPackedWith() {
		final Textures gl = new Textures();
		final BoneAtlas atlas = new BoneAtlas(gl);
		final Random random = new Random(5);
		final Packed[] all = new Packed[120];
		for (int i = 0; i < all.length; i++) {
			all[i] = new Packed(1 + random.nextInt(i % 40 == 0 ? 600 : 60));
			all[i].pose(random);
		}
		for (int frame = 0; frame < 4000; frame++) {
			atlas.begin();
			// the stretches of the frames differ in how much moves and how much is in view
			final int moving = new int[] { 1, 0, 40, 3 }[(frame / 250) % 4];
			final int shown = new int[] { 120, 120, 60, 4, 90 }[(frame / 400) % 5];
			for (int i = 0; i < shown; i++) {
				if (random.nextInt(400) < moving) {
					all[i].pose(random);
				}
				if (random.nextInt(4000) == 0) {
					all[i] = new Packed(1 + random.nextInt(60));
				}
				if ((moving != 40) || (random.nextInt(100) != 0)) {
					all[i].pack(atlas);
				}
				else {
					all[i].changed = true;
				}
			}
			atlas.upload();
			final float[] texels = drawnFrom(gl, atlas);
			final int stamp = atlas.getStamp();
			for (int i = 0; i < shown; i++) {
				if ((Integer) TestObjects.get(all[i].place, "stamp") == stamp) {
					assertPacked(all[i], texels);
				}
			}
		}
	}

	@Test
	void whatStandsStillIsNotSentAgain() {
		final Textures gl = new Textures();
		final BoneAtlas atlas = new BoneAtlas(gl);
		final Random random = new Random(6);
		final Packed[] all = new Packed[100];
		for (int i = 0; i < all.length; i++) {
			all[i] = new Packed(30);
			all[i].pose(random);
		}
		for (int frame = 0; frame < 100; frame++) {
			if (frame == 60) {
				gl.uploads = 0;
				gl.rows = 0;
			}
			atlas.begin();
			for (int i = 0; i < all.length; i++) {
				if (i < 5) {
					all[i].pose(random);
				}
				all[i].pack(atlas);
			}
			atlas.upload();
		}
		assertEquals(40, gl.uploads);
		assertEquals(40, gl.rows);
		gl.uploads = 0;
		for (int frame = 0; frame < 50; frame++) {
			atlas.begin();
			for (final Packed packed : all) {
				packed.pack(atlas);
			}
			atlas.upload();
		}
		// until the last five were found to stand still too
		assertTrue(gl.uploads < 40);
	}

	@Test
	void theRoomOfAGreatBattleIsGivenBackWhenItIsLongOver() {
		final Textures gl = new Textures();
		final BoneAtlas atlas = new BoneAtlas(gl);
		final Random random = new Random(7);
		final Packed[] all = new Packed[2000];
		for (int i = 0; i < all.length; i++) {
			all[i] = new Packed(30);
			all[i].pose(random);
		}
		for (int frame = 0; frame < ((3 * RecentPeak.FRAMES) + 10); frame++) {
			atlas.begin();
			// a third moves in the battle, the rest stands
			final int shown = frame < 100 ? all.length : 40;
			for (int i = 0; i < shown; i++) {
				if (((i % 3) == 0) && ((i < 40) || (frame < 100))) {
					all[i].pose(random);
				}
				all[i].pack(atlas);
			}
			atlas.upload();
			final float[] texels = drawnFrom(gl, atlas);
			assertEquals(texels.length, atlas.getTexture().getHeight() * ROW);
			for (int i = 0; i < shown; i++) {
				assertPacked(all[i], texels);
			}
			if (frame == 99) {
				assertTrue(texels.length > (200 * ROW), "rows " + (texels.length / ROW));
			}
		}
		for (final float[] texels : gl.texels.values()) {
			assertEquals(32 * ROW, texels.length);
		}
		assertTrue(((float[]) TestObjects.get(atlas, "data")).length <= (32 * ROW));
		assertTrue(((float[]) TestObjects.get(atlas, "keptData")).length <= (32 * ROW));
		assertTrue(((FloatBuffer) TestObjects.get(atlas, "heap")).capacity() <= (32 * ROW));
	}

	@Test
	void whatIsNeededNowAndThenIsKept() {
		final Textures gl = new Textures();
		final BoneAtlas atlas = new BoneAtlas(gl);
		final Random random = new Random(8);
		final Packed[] all = new Packed[1000];
		for (int i = 0; i < all.length; i++) {
			all[i] = new Packed(30);
			all[i].pose(random);
		}
		int height = 0;
		for (int frame = 0; frame < (4 * RecentPeak.FRAMES); frame++) {
			atlas.begin();
			for (int i = 0; i < (((frame / 200) % 8) == 0 ? all.length : 20); i++) {
				all[i].pose(random);
				all[i].pack(atlas);
			}
			atlas.upload();
			if (frame == 10) {
				height = atlas.getTexture().getHeight();
			}
			assertTrue((frame <= 10) || (atlas.getTexture().getHeight() >= height));
		}
	}
}
