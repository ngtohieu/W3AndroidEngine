package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

/**
 * Measures the path searches of {@link PathBenchWorld}. The test only sees that every scene searches and is the same
 * each time; {@link #main} measures.
 */
class PathBenchmarkTest {
	@Test
	void everySceneSearchesAndIsTheSameEachTime() throws IOException {
		for (final String scene : PathBenchWorld.SCENES) {
			final PathBenchWorld first = new PathBenchWorld(scene);
			final PathBenchWorld second = new PathBenchWorld(scene);
			for (int i = 0; i < 80; i++) {
				first.step();
				second.step();
			}
			assertTrue(first.costs.size() > 0, scene + " made only " + first.costs.size() + " searches");
			assertEquals(first.fingerprint, second.fingerprint, scene);
		}
	}

	private static long percentile(final long[] sorted, final int percent) {
		return sorted[Math.min(sorted.length - 1, (sorted.length * percent) / 100)];
	}

	/**
	 * Run in the core folder with "steps rounds scene...", all scenes without a name. Every round makes the same
	 * searches, so of each search and step the shortest time of the rounds counts. The last number stands for all the
	 * answers and when they came, to compare two builds.
	 */
	public static void main(final String[] args) throws IOException {
		final int steps = Integer.parseInt(args[0]);
		final int rounds = Integer.parseInt(args[1]);
		final String[] scenes = args.length > 2 ? Arrays.copyOfRange(args, 2, args.length) : PathBenchWorld.SCENES;
		for (final String scene : scenes) {
			final long[] stepNanos = new long[steps];
			Arrays.fill(stepNanos, Long.MAX_VALUE);
			long[] nanos = null;
			PathBenchWorld world = null;
			for (int round = 0; round < rounds; round++) {
				world = new PathBenchWorld(scene);
				for (int i = 0; i < steps; i++) {
					stepNanos[i] = Math.min(stepNanos[i], world.step());
				}
				if (nanos == null) {
					nanos = new long[world.costs.size()];
					Arrays.fill(nanos, Long.MAX_VALUE);
				}
				for (int i = 0; i < nanos.length; i++) {
					nanos[i] = Math.min(nanos[i], world.costs.get(i).nanos);
				}
			}
			final long[] cells = world.costs.stream().mapToLong(cost -> cost.cells).sorted().toArray();
			final long[] bytes = world.costs.stream().mapToLong(cost -> cost.bytes).sorted().toArray();
			Arrays.sort(nanos);
			int longest = 0;
			for (int i = 1; i < steps; i++) {
				longest = stepNanos[i] > stepNanos[longest] ? i : longest;
			}
			System.out.printf(
					"%-8s %5d searches | cells mean %.0f 99%% %d max %d | time mean %.1f us 99%% %.0f max %.0f"
							+ " | mean %.2f KB max %.1f | longest step %.0f us (step %d), all steps %.1f ms | last answer %d | %016x%n",
					scene, nanos.length, Arrays.stream(cells).average().orElse(0), percentile(cells, 99),
					cells[cells.length - 1], Arrays.stream(nanos).average().orElse(0) / 1000,
					percentile(nanos, 99) / 1000.0, nanos[nanos.length - 1] / 1000.0,
					Arrays.stream(bytes).average().orElse(0) / 1024, bytes[bytes.length - 1] / 1024.0,
					stepNanos[longest] / 1000.0, longest, Arrays.stream(stepNanos).sum() / 1e6, world.lastAnswerTick,
					world.fingerprint);
		}
	}
}
