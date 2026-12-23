package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.ClosingStream;

/** The baked shadows of a map; a file that does not read leaves the map without them. */
class MapShadowFileTest {
	@Test
	void aFileOfTheTerrainsSizeIsRead() {
		final byte[] file = { 0, (byte) 255, 0, 2, 9 };
		assertArrayEquals(new byte[] { 0, 127, 0, 1 }, Terrain.readMapShadows(ClosingStream.of(file).everyFile(), 4));
	}

	@Test
	void aShortFileLeavesTheRestWithoutShadows() {
		final byte[] file = { 0, (byte) 255, 64 };
		assertArrayEquals(new byte[] { 0, 127, 32, 0 }, Terrain.readMapShadows(ClosingStream.of(file).everyFile(), 4));
	}

	/** The edges are those of a pass along the rows and then one along the columns, each texel read before it is set. */
	@Test
	void theEdgesAreSoftenedBothWays() {
		final Random random = new Random(3);
		for (final int[] size : new int[][] { { 1, 1 }, { 1, 5 }, { 5, 1 }, { 2, 2 }, { 8, 12 }, { 64, 48 } }) {
			final byte[] data = new byte[size[0] * size[1]];
			for (int i = 0; i < data.length; i++) {
				data[i] = (byte) (random.nextInt(3) == 0 ? 127 : random.nextInt(128));
			}
			byte[] expected = data;
			for (final int[] step : new int[][] { { 1, 0 }, { 0, 1 } }) {
				final byte[] pass = new byte[data.length];
				for (int y = 0; y < size[1]; y++) {
					for (int x = 0; x < size[0]; x++) {
						pass[(y * size[0]) + x] = (byte) ((texel(expected, size, x - step[0], y - step[1])
								+ (2 * texel(expected, size, x, y)) + texel(expected, size, x + step[0], y + step[1]) + 2) / 4);
					}
				}
				expected = pass;
			}
			Terrain.softenShadowEdges(data, size[0], size[1]);
			assertArrayEquals(expected, data);
		}
	}

	private static int texel(final byte[] data, final int[] size, final int x, final int y) {
		return data[(Math.max(0, Math.min(y, size[1] - 1)) * size[0]) + Math.max(0, Math.min(x, size[0] - 1))] & 0xFF;
	}

	@Test
	void aBrokenFileIsLeftOut() {
		assertNull(Terrain.readMapShadows(ClosingStream.breakingAfter(new byte[8]).everyFile(), 4));
	}
}
