package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;

/** One map played ten times in one process: each game ends when it is left. */
class TenGamesTest {
	private static final int GAMES = 10;
	/** Those of the process and of the test run, each started when a game first has work for it. */
	private static final Pattern HELPERS = Pattern
			.compile("(model|texture|ability)-prepare|Texture prefetch|texture-cache-writer|scene-update-[0-9]+|/.* workers.*|process reaper");

	private final Map<String, WeakReference<Object>> parts = new LinkedHashMap<>();

	@Test
	void nothingOfAGameIsLeftWhenItIsOver() throws Exception {
		playTenGames("test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j");
	}

	@Test
	void nothingOfAGameIsLeftWhenItsStepsHadTheirOwnThread() throws Exception {
		DrawnGame.installBackend();
		final SimThreadMode before = SimThreadMode.current();
		SimThreadMode.set(SimThreadMode.ON);
		try {
			playTenGames("../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j");
		}
		finally {
			SimThreadMode.set(before);
		}
	}

	private void playTenGames(final String file) throws Exception {
		final String script = new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
		final long[] memory = new long[GAMES];
		final List<Map<String, Integer>> graphics = new ArrayList<>();
		final List<List<String>> threads = new ArrayList<>();
		for (int i = 0; i < GAMES; i++) {
			play(script, i);
			memory[i] = memory();
			graphics.add(DrawnGame.driver.counts());
			threads.add(threads());
		}
		System.out.println(Arrays.toString(memory) + " KB after each game");
		System.out.println("GL " + graphics.get(0) + "\n   " + graphics.get(GAMES - 1));
		System.out.println("threads " + threads.get(0) + "\n   " + threads.get(GAMES - 1));
		final TreeMap<String, Integer> left = new TreeMap<>();
		this.parts.forEach((name, part) -> {
			if (part.get() != null) {
				left.merge(name.substring(0, name.indexOf(' ')), 1, Integer::sum);
			}
		});
		System.out.println("left " + left);
		assertTrue(left.isEmpty(), left + " of " + GAMES + " games are still held");
		assertEquals(threads.get(0), threads.get(GAMES - 1));
		assertEquals(graphics.get(0), graphics.get(GAMES - 1));
		assertTrue(memory[GAMES - 1] < (memory[2] + 1000), Arrays.toString(memory) + " KB after each game");
	}

	private void play(final String script, final int number) throws Exception {
		final DrawnGame game = new DrawnGame(script);
		game.frames(400, 0.15f);
		while (game.global("cycles") == 0) {
			// the steps have a thread of their own, which may be behind
			game.frames(1, 0.15f);
		}
		for (final Object part : new Object[] { game.viewer, game.viewer.simulation, game.viewer.terrain,
				game.viewer.worldScene, game.scope, game.viewer.allObjectData, ((List<?>) TestObjects.get(game.viewer.simulation, "units")).get(0),
				game.viewer.dataSource }) {
			this.parts.put(part.getClass().getSimpleName() + " " + number, new WeakReference<>(part));
		}
		game.dispose();
	}

	private static List<String> threads() {
		final List<String> names = new ArrayList<>();
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			if (!HELPERS.matcher(thread.getName()).matches()) {
				names.add(thread.getName().replaceAll("[0-9]+", "N"));
			}
		}
		Collections.sort(names);
		return names;
	}

	private static long memory() throws InterruptedException {
		for (int i = 0; i < 5; i++) {
			System.gc();
			Thread.sleep(50);
		}
		return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024;
	}
}
