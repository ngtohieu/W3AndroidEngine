package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** Whole small games beside the same games saved and loaded again and again while something is under way. */
class SeededGamesTest {
	private static final int STEPS = 900;

	@Test
	void aGameLoadedAtAnyMomentStaysTheSame() throws IOException {
		final Map<String, Integer> caught = new TreeMap<>();
		for (final int seed : new int[] { 3, 11, 19 }) {
			assertEquals("", SeededGame.differences(seed, STEPS, 25, caught));
		}
		for (final String moment : List.of("building", "dying", "harvest", "path search", "revival", "spell", "transport",
				"trigger")) {
			assertTrue(caught.containsKey(moment), moment + " in " + caught);
		}
	}

	/** The arrays of a search are of the whole map; what a search has touched is a part of them, so a save grows with the points visited. All of one take 532512 bytes; the parts of the map it looked up come to 120000. */
	@Test
	void aSaveInAPathSearchKeepsOnlyThePointsItTouched() throws IOException {
		final ContinuedGame game = new ContinuedGame(new SeededGame(1));
		int searches = 0;
		int between = 0;
		for (int step = 5; searches < 20; step++) {
			game.playTo(step);
			final Object graph = TestObjects.get(game.game, "pathfindingGraph");
			if ((graph == null) || (TestObjects.get(graph, "owner") == null)) {
				if ((step % 50) == 0) {
					between = game.savedBytes();
				}
			}
			else if (between != 0) {
				searches++;
				final int bytes = game.savedBytes() - between;
				final int visited = (Integer) TestObjects.get(TestObjects.get(graph, "owner"), "totalIterations");
				assertTrue(bytes < (250000 + (100 * visited)),
						"step " + step + ": " + bytes + " bytes more for " + visited + " points");
			}
		}
		game.close();
	}

	/** A search of a unit of another size can come before the saved one goes on. */
	@Test
	void theFirstSearchAfterALoadMayBeOfTheOtherKindOfPoints() throws IOException {
		final ContinuedGame game = new ContinuedGame(new SeededGame(6));
		game.playTo(49);
		final ContinuedGame loaded = game.savedAndLoaded();
		game.playTo(120);
		loaded.playTo(120);
		assertEquals(game.checksum(), loaded.checksum());
		game.close();
		loaded.close();
	}
}
