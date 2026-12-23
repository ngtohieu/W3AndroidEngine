package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;

/** The ground types a script sets are kept for a loaded game, but not every one a later one replaced. */
class TerrainTypeChangesTest {
	private static final int CORNERS = 33 * 33;

	private static int type(final int number) {
		return War3ID.fromString("Lx" + (char) ('a' + (number / 26)) + (char) ('a' + (number % 26))).getValue();
	}

	@Test
	void groundThatKeepsChangingDoesNotFillTheMemory() throws IOException {
		final BlightTestGame played = new BlightTestGame();
		final CTerrainTypeChanges changes = played.game.getTerrainTypeChanges();
		// Types that are all replaced again still count among those the ground can take.
		for (int i = 0; i < 12; i++) {
			changes.set(played.game, 0, 0, type(i), 0, 1, CTerrainTypeChanges.SHAPE_SQUARE);
		}
		for (int i = 0; i < 2000; i++) {
			changes.set(played.game, ((i * 7) % 30 - 15) * 128f, ((i * 11) % 30 - 15) * 128f, type(i % 5), -1, 4,
					i % 2);
		}
		final List<?> kept = (List<?>) TestObjects.get(changes, "changed");
		assertTrue(kept.size() <= (2 * CORNERS), "kept " + kept.size());

		final BlightTestGame loaded = new BlightTestGame();
		changes.restore(loaded.game);
		for (int x = -2048; x <= 2048; x += 128) {
			for (int y = -2048; y <= 2048; y += 128) {
				assertEquals(played.game.getTerrainData().getTerrainType(x, y),
						loaded.game.getTerrainData().getTerrainType(x, y));
				assertEquals(played.game.getTerrainData().getTerrainVariation(x, y),
						loaded.game.getTerrainData().getTerrainVariation(x, y));
			}
		}
		assertEquals(TestObjects.<Object>get(played.game.getTerrainData(), "groundTileIds"),
				TestObjects.<Object>get(loaded.game.getTerrainData(), "groundTileIds"));
	}
}
