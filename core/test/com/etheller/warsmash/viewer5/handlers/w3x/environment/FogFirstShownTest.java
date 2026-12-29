package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/** A fog of war nobody has seen yet is drawn as it is; only what changes after that fades. */
class FogFirstShownTest {
	@Test
	void theFirstUploadIsNotFadedInFromAClearMap() {
		final Runnable restore = new NoDrawing().install();
		try {
			final Terrain terrain = TestObjects.allocate(Terrain.class);
			final CPlayerFogOfWar fog = TestObjects.allocate(CPlayerFogOfWar.class);
			TestObjects.set(fog, "width", 2);
			TestObjects.set(fog, "height", 2);
			final byte[] visual = new byte[4];
			TestObjects.set(terrain, "fogOfWarData", fog);
			TestObjects.set(terrain, "visualFogArray", visual);
			TestObjects.set(terrain, "visualFogData", ByteBuffer.allocateDirect(4));
			TestObjects.set(terrain, "fogUnshown", true);
			final byte[] shades = new byte[256];
			shades[1] = (byte) 255;

			terrain.uploadFogOfWar(new byte[] { 1, 1, 0, 0 }, shades, 1);
			assertArrayEquals(new byte[] { -1, -1, 0, 0 }, visual);

			terrain.uploadFogOfWar(new byte[] { 0, 1, 1, 0 }, shades, 2);
			assertArrayEquals(new byte[] { (byte) 246, -1, 9, 0 }, visual);
		}
		finally {
			restore.run();
		}
	}
}
