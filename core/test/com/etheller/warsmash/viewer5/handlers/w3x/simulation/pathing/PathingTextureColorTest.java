package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;

/** What the colours of a pathing texture close, soft values of compressed pictures included. */
class PathingTextureColorTest {
	private static final int CELLS = 16;

	private static short pathingUnder(final int red, final int green, final int blue, final int alpha)
			throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		final int[] pixels = new int[16];
		Arrays.fill(pixels, (alpha << 24) | (red << 16) | (green << 8) | blue);
		grid.blitRemovablePathingOverlayTexture(256, 256, 270, new ArgbImage(4, 4, pixels));
		return grid.getPathing(256, 256);
	}

	private static void assertCloses(final boolean walk, final boolean fly, final boolean build, final int red,
			final int green, final int blue) throws IOException {
		final String name = red + ", " + green + ", " + blue;
		for (final int alpha : new int[] { 0, 255 }) {
			final short pathing = pathingUnder(red, green, blue, alpha);
			assertEquals(!walk, MovementType.FOOT.isPathable(pathing), "walking on " + name);
			assertEquals(!walk, MovementType.AMPHIBIOUS.isPathable(pathing), "amphibious on " + name);
			assertEquals(walk, PathingFlags.isPathingFlag(pathing, PathingFlags.UNSWIMABLE), "swimming on " + name);
			assertEquals(!fly, MovementType.FLY.isPathable(pathing), "flying on " + name);
			assertEquals(build, PathingFlags.isPathingFlag(pathing, PathingFlags.UNBUILDABLE), "building on " + name);
		}
		assertEquals(walk, PathingGrid.textureBlocksWalking((red << 16) | (green << 8) | blue), "reach of " + name);
	}

	@Test
	void redAndBlueCloseWhenOddAndGreenWhenNotZero() throws IOException {
		assertCloses(false, false, false, 0, 0, 0);
		assertCloses(true, true, true, 255, 255, 255);
		assertCloses(true, false, true, 255, 0, 255);
		assertCloses(false, false, false, 254, 0, 254);
		assertCloses(true, true, true, 1, 1, 1);
		assertCloses(false, true, false, 128, 128, 128);
	}
}
