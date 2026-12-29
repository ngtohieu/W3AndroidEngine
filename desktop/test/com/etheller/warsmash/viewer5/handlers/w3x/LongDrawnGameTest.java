package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.Quadtree;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;

import com.etheller.warsmash.viewer5.handlers.w3x.save.ReachableObjects;

/** Sixty minutes of a game are played and drawn by the real viewer, on a driver that draws nothing. */
class LongDrawnGameTest {
	/** Three steps of the game in a frame, the most a frame plays. */
	private static final float FRAME = 0.15f;
	private static final int FRAMES_OF_TWENTY_MINUTES = 8000;

	/** Effects, lightning, weather, images, ubersplats, texts, sounds and icons of the map, units of every fate. */
	@Test
	void whatIsShownAndTakenAwayLeavesNothing() throws Exception {
		playAnHour("test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j", 880);
	}

	/** Waves of units, spells, items, buildings and trees. */
	@Test
	void aLongGameIsDrawnWithoutGrowing() throws Exception {
		playAnHour("../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j", 1700);
	}

	private static void playAnHour(final String script, final int cycles) throws Exception {
		final DrawnGame game = new DrawnGame(
				new String(Files.readAllBytes(Paths.get(script)), StandardCharsets.UTF_8));
		final List<Map<String, Integer>> counts = new ArrayList<>();
		final long[] memory = new long[3];
		for (int i = 0; i < 3; i++) {
			game.frames(FRAMES_OF_TWENTY_MINUTES, FRAME);
			memory[i] = memory();
			final ReachableObjects reachable = new ReachableObjects(game.viewer, game.scope);
			final Map<String, Integer> count = new TreeMap<>(DrawnGame.driver.counts());
			count.putAll(reachable.instances);
			count.putAll(reachable.held);
			// The trees split where many units stand just now, so their nodes come and go; the rest is counted.
			final int nodes = nodesOfTheWorld(game.viewer.simulation.getWorldCollision());
			count.merge("com.etheller.warsmash.util.Quadtree", -nodes, Integer::sum);
			count.merge("com.badlogic.gdx.utils.Array", -nodes, Integer::sum);
			counts.add(count);
		}
		final int played = game.global("cycles");
		game.dispose();
		assertTrue(played > cycles, played + " cycles");
		final Map<String, String> growing = new TreeMap<>();
		for (final Map.Entry<String, Integer> entry : counts.get(2).entrySet()) {
			final int first = counts.get(0).getOrDefault(entry.getKey(), 0);
			final int second = counts.get(1).getOrDefault(entry.getKey(), 0);
			final int third = entry.getValue();
			if ((first < second) && (second < third) && (third > ((first * 1.1f) + 12))) {
				growing.put(entry.getKey(), first + " " + second + " " + third);
			}
		}
		// Made for a part of the map when a building first stands there; there are no more than the map has parts.
		growing.keySet().removeIf((name) -> name.contains("Bucket"));
		// Weak references, swept when their number has doubled.
		growing.remove("Model.trackedInstances");
		growing.remove("BufferingRenderController.projectilesById");
		// A splat that is over is used again, so there are as many as were shown at once so far.
		growing.remove("EventObjectSpl.vertices");
		// As many as the step with the most events so far has used at once.
		growing.remove("RenderEventPool.free");
		// As long as the longest search for a way so far, in steps of twice the size.
		growing.remove("SearchGrid.heap");
		// Nodes of effects that are over, at most eight sets for a model: how many wait depends on what plays just now.
		growing.keySet().removeIf((name) -> name.startsWith("MdxSkeleton."));
		// One number is one box or many as the machine likes; what holds the numbers is counted above.
		growing.remove("java.lang.Integer");
		System.out.println(Arrays.toString(memory) + " KB after 20, 40, 60 minutes, " + counts.get(2).size() + " counts");
		assertTrue(growing.isEmpty(), growing.toString());
		assertTrue(memory[2] < (memory[1] + 4000), Arrays.toString(memory) + " KB after 20, 40, 60 minutes");
	}

	/** Each node has a list of its own. */
	private static int nodesOfTheWorld(final CWorldCollision collision) {
		int nodes = 0;
		for (final Field field : CWorldCollision.class.getDeclaredFields()) {
			if (field.getType() == Quadtree.class) {
				nodes += ((Quadtree<?>) TestObjects.get(collision, field.getName())).nodeCount();
			}
		}
		return nodes;
	}

	private static long memory() throws InterruptedException {
		for (int i = 0; i < 3; i++) {
			System.gc();
			Thread.sleep(50);
		}
		return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024;
	}
}
