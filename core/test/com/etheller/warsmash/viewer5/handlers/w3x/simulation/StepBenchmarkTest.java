package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ScriptBenchWorld;

/**
 * Times the simulation step in the battle of {@link StepBenchWorld}. The test only sees that the battle has all its
 * parts and is the same each time; {@link #main} measures.
 */
class StepBenchmarkTest {
	@Test
	void theBattleHasAllItsPartsAndIsTheSameEachTime() throws IOException {
		final StepBenchWorld first = new StepBenchWorld(300);
		final StepBenchWorld second = new StepBenchWorld(300);
		for (int i = 0; i < 300; i++) {
			first.step();
			second.step();
			assertEquals(SimulationChecksum.compute(first.game), SimulationChecksum.compute(second.game),
					"step " + i);
		}
		final String state = first.describe();
		assertTrue(state.matches("alive [1-9]\\d+ moving [1-9]\\d+ attacking [1-9]\\d+ buffed [1-9]\\d+"
				+ " missiles [1-9]\\d* gold [1-9]\\d* lumber [1-9]\\d*"), state);
	}

	/** Two players' machines may have made different parts of it: the heap decides how much is made while loading. */
	@Test
	void theBattleIsTheSameWithThePathSearchDataMadeAhead() throws IOException {
		for (final String map : new String[] { "", "fight", "towers" }) {
			samePrepared(200, 400, map);
		}
	}

	private static void samePrepared(final int units, final int steps, final String map) throws IOException {
		final StepBenchWorld plain = world(units, map);
		final StepBenchWorld prepared = world(units, map);
		for (final CUnit unit : prepared.game.getUnits()) {
			prepared.game.prewarmPathing(unit.getUnitType());
		}
		for (int i = 0; i < steps; i++) {
			plain.step();
			prepared.step();
			assertEquals(SimulationChecksum.compute(plain.game), SimulationChecksum.compute(prepared.game),
					map + " step " + i);
		}
		SimulationChecksum.gameClosed(plain.game);
		SimulationChecksum.gameClosed(prepared.game);
	}

	@Test
	void theMapsWithScriptsRunThemAndAreTheSameEachTime() throws IOException {
		for (final String map : new String[] { "fight", "towers", "luafight" }) {
			final StepBenchWorld first = world(60, map);
			final StepBenchWorld second = world(60, map);
			for (int i = 0; i < 300; i++) {
				first.step();
				second.step();
				assertEquals(SimulationChecksum.compute(first.game), SimulationChecksum.compute(second.game),
						map + " step " + i);
			}
			final String state = first.describe() + ScriptBenchWorld.describe(first);
			assertTrue(state.matches("alive [1-9]\\d+ .* attacking [1-9]\\d+ .* missiles [1-9].* hits [1-9]\\d+ found "
					+ (map.endsWith("fight") ? "[1-9]\\d+" : "\\d+")), map + ": " + state);
			if (first.lua != null) {
				first.lua.close();
				second.lua.close();
			}
		}
	}

	/** As in the game, where the path search's data of the units there are is made while the map loads. */
	private static StepBenchWorld loadedWorld(final int units, final String map) throws IOException {
		final StepBenchWorld world = world(units, map);
		final Set<CUnitType> types = new LinkedHashSet<>();
		for (final CUnit unit : world.game.getUnits()) {
			if (types.add(unit.getUnitType())) {
				world.game.prewarmPathing(unit.getUnitType());
			}
		}
		return world;
	}

	private static void playLong(final int units, final int steps, final int part, final String map)
			throws IOException {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final StepBenchWorld world = loadedWorld(units, map);
		final long[] times = new long[part];
		long bytes = threads.getThreadAllocatedBytes(thread);
		for (int i = 1; i <= steps; i++) {
			world.order();
			world.replaceLosses();
			final long start = System.nanoTime();
			world.game.update();
			times[(i - 1) % part] = System.nanoTime() - start;
			if ((i % part) == 0) {
				final long allocated = threads.getThreadAllocatedBytes(thread) - bytes;
				final double mean = Arrays.stream(times).average().getAsDouble() / 1000;
				Arrays.sort(times);
				System.gc();
				final long used = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
				System.out.printf(
						"%d min: mean %.0f us, median %.0f us, 99%% %.0f us, longest %.0f us, %.1f KB a step, %.1f MB held,"
								+ " %d units (%d dead heroes), replaced %d, %s%n",
						i / 1200, mean, times[part / 2] / 1000.0, times[(part * 99) / 100] / 1000.0,
						times[part - 1] / 1000.0, allocated / 1024.0 / part, used / 1048576.0,
						world.game.getUnits().size(),
						world.game.getUnits().stream().filter(unit -> unit.isDead() && unit.isHero()).count(),
						world.getReplaced(), world.describe());
				bytes = threads.getThreadAllocatedBytes(thread);
			}
		}
	}

	@Test
	void theFightScenesAreWhatTheySayAndTheSameEachTime() throws IOException {
		for (final String kind : FightScenes.KINDS) {
			final FightScenes first = new FightScenes(kind);
			final FightScenes second = new FightScenes(kind);
			for (int i = 0; i < 300; i++) {
				first.step();
				second.step();
				assertEquals(SimulationChecksum.compute(first.game), SimulationChecksum.compute(second.game),
						kind + " step " + i);
			}
			final String state = first.describe();
			assertTrue(state.matches(
					kind.equals("missiles") ? ".* missiles [4-9]\\d\\d .*" : "alive [2-9]\\d\\d .* attacking [1-9]\\d\\d .*"),
					kind + ": " + state);
			SimulationChecksum.gameClosed(first.game);
			SimulationChecksum.gameClosed(second.game);
		}
	}

	private static StepBenchWorld world(final int units, final String map) throws IOException {
		switch (map) {
		case "fight":
			return ScriptBenchWorld.fight(units);
		case "luafight":
			return ScriptBenchWorld.luaFight(units);
		case "towers":
			return ScriptBenchWorld.towers(units);
		case "timers":
			return ScriptBenchWorld.timers(units);
		case "":
			return new StepBenchWorld(units);
		default:
			return FightScenes.KINDS.contains(map) ? new FightScenes(map) : new StepBenchWorld(units);
		}
	}

	/**
	 * Run in the core folder: "time units steps rounds" plays the battle that many times and prints the time of a step,
	 * the shortest of the rounds for each (every round does the same work), and what it allocates; "sum units steps
	 * file" writes the checksum of every step, to compare two builds. A last word "fight", "towers" or "luafight" takes one of the
	 * maps of {@link ScriptBenchWorld} instead of the battle, "timers" another, and the kinds of {@link FightScenes} theirs. "long units steps part" plays once, puts new units in the
	 * place of the dead and prints each part of so many steps by itself, to see whether a long game gets slower.
	 */
	public static void main(final String[] args) throws IOException {
		final int units = Integer.parseInt(args[1]);
		final int steps = Integer.parseInt(args[2]);
		final String map = args.length > 4 ? args[4] : "";
		if (args[0].equals("long")) {
			playLong(units, steps, Integer.parseInt(args[3]), map);
			return;
		}
		if (args[0].equals("sum")) {
			final StepBenchWorld world = world(units, map);
			try (PrintWriter out = new PrintWriter(args[3])) {
				for (int i = 0; i < steps; i++) {
					world.step();
					out.println(i + " " + Integer.toHexString(SimulationChecksum.compute(world.game)));
				}
			}
			System.out.println(units + " units: " + world.describe()
					+ (map.isEmpty() || (world instanceof FightScenes) ? "" : ScriptBenchWorld.describe(world)));
			return;
		}
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final long[] best = new long[steps];
		Arrays.fill(best, Long.MAX_VALUE);
		long allocated = 0;
		final int rounds = Integer.parseInt(args[3]);
		for (int round = 0; round < rounds; round++) {
			final StepBenchWorld world = loadedWorld(units, map);
			allocated = 0;
			for (int i = 0; i < steps; i++) {
				world.order();
				final long bytes = threads.getThreadAllocatedBytes(thread);
				final long start = System.nanoTime();
				world.game.update();
				best[i] = Math.min(best[i], System.nanoTime() - start);
				allocated += threads.getThreadAllocatedBytes(thread) - bytes;
			}
		}
		final long[] sorted = best.clone();
		Arrays.sort(sorted);
		if (rounds > 1) {
			// the slowest steps, to look into one by one
			final Integer[] order = new Integer[steps];
			Arrays.setAll(order, i -> i);
			Arrays.sort(order, (a, b) -> Long.compare(best[b], best[a]));
			final int over = (int) Arrays.stream(best).filter(t -> t > (3 * sorted[steps / 2])).count();
			final StringBuilder slow = new StringBuilder("above 3 medians: " + over + "; slowest");
			for (int i = 0; i < Math.min(12, steps); i++) {
				slow.append(' ').append(order[i]).append(':').append(best[order[i]] / 1000);
			}
			System.out.println(slow);
		}
		System.out.printf("%d units: mean %.0f us, median %.0f us, 99%% %.0f us, longest %.0f us, %.1f KB a step%n",
				units, Arrays.stream(best).average().getAsDouble() / 1000, sorted[steps / 2] / 1000.0,
				sorted[(steps * 99) / 100] / 1000.0, sorted[steps - 1] / 1000.0, allocated / 1024.0 / steps);
	}
}
