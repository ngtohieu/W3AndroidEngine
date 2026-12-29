package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.util.Vector4;

public class MarkViewTilesTest {
	private static final int TILES = 256;
	private static final float SIZE = 128;
	private static final float ORIGIN = -(TILES * SIZE) / 2;
	private static final float LOWEST = -256;
	private static final float HIGHEST = 512;

	private static Matrix4 camera(final float x, final float y, final float toX, final float toY) {
		final Matrix4 view = new Matrix4().setToLookAt(new Vector3(x, y, 1600), new Vector3(toX, toY, 0),
				new Vector3(0, 0, 1));
		return new Matrix4().setToProjection(16, 5000, 45, 2.2f).mul(view);
	}

	private static int[] tiles(final Matrix4 camera) {
		final Vector4[] planes = new Vector4[6];
		for (int i = 0; i < planes.length; i++) {
			planes[i] = new Vector4();
		}
		RenderMathUtils.unpackPlanes(planes, camera);
		final int[] out = new int[4];
		new MarkView().set(planes, LOWEST, HIGHEST).tilesInView(ORIGIN, ORIGIN, SIZE, TILES, TILES, out);
		return out;
	}

	@Test
	public void everyTileOnTheScreenIsDrawnAndMostOfTheMapIsNot() {
		for (final Matrix4 camera : new Matrix4[] { camera(0, -900, 0, 0), camera(5000, 3000, 6000, 4000),
				camera(ORIGIN, ORIGIN - 900, ORIGIN, ORIGIN) }) {
			final int[] tiles = tiles(camera);
			final float[] m = camera.val;
			for (int row = 0; row < TILES; row++) {
				for (int column = 0; column < TILES; column++) {
					for (int point = 0; point < 18; point++) {
						final float x = ORIGIN + ((column + ((point % 3) / 2f)) * SIZE);
						final float y = ORIGIN + ((row + (((point / 3) % 3) / 2f)) * SIZE);
						final float z = point < 9 ? LOWEST : HIGHEST;
						final float w = (m[Matrix4.M30] * x) + (m[Matrix4.M31] * y) + (m[Matrix4.M32] * z)
								+ m[Matrix4.M33];
						final float cx = (m[Matrix4.M00] * x) + (m[Matrix4.M01] * y) + (m[Matrix4.M02] * z)
								+ m[Matrix4.M03];
						final float cy = (m[Matrix4.M10] * x) + (m[Matrix4.M11] * y) + (m[Matrix4.M12] * z)
								+ m[Matrix4.M13];
						final float cz = (m[Matrix4.M20] * x) + (m[Matrix4.M21] * y) + (m[Matrix4.M22] * z)
								+ m[Matrix4.M23];
						if ((Math.abs(cx) <= w) && (Math.abs(cy) <= w) && (Math.abs(cz) <= w)) {
							assertTrue((column >= tiles[0])
									&& (column < (tiles[0] + tiles[2])) && (row >= tiles[1])
									&& (row < (tiles[1] + tiles[3])), "tile " + column + "," + row);
						}
					}
				}
			}
			assertTrue((tiles[2] * tiles[3]) < ((TILES * TILES) / 8), "tiles drawn " + (tiles[2] * tiles[3]));
		}
	}

	@Test
	public void aViewBesideTheMapDrawsNoTile() {
		assertArrayEquals(new int[4], tiles(camera(40000, 40000, 40000, 40900)));
	}

	/** What hid a box the last time is only asked first: the answer is that of all planes together. */
	@Test
	public void theHidingPlaneOfAnotherBoxChangesNoAnswer() {
		final Random random = new Random(3);
		int hidden = 0;
		int before = -1;
		for (int i = 0; i < 20000; i++) {
			final Vector4[] planes = new Vector4[6];
			Arrays.setAll(planes, plane -> new Vector4());
			if ((i % 100) == 0) {
				before = -1;
			}
			RenderMathUtils.unpackPlanes(planes, camera(random.nextInt(500), -900, 0, 0));
			final MarkView view = new MarkView().set(planes, LOWEST, HIGHEST);
			final float x = random.nextInt(6000) - 3000;
			final float y = random.nextInt(6000) - 3000;
			boolean seen = true;
			for (final Vector4 plane : planes) {
				float farthest = Float.NEGATIVE_INFINITY;
				for (int corner = 0; corner < 8; corner++) {
					farthest = Math.max(farthest, (plane.x * (x + (100 * (corner & 1))))
							+ (plane.y * (y + (100 * ((corner >> 1) & 1)))) + (plane.z * (50 * (corner >> 2))) + plane.w);
				}
				seen &= farthest >= -16;
			}
			before = view.hidingPlane(x, y, x + 100, y + 100, 0, 50, before);
			assertEquals(seen, before < 0);
			hidden += seen ? 0 : 1;
		}
		assertTrue((hidden > 5000) && (hidden < 19000), "hidden " + hidden);
	}
}
