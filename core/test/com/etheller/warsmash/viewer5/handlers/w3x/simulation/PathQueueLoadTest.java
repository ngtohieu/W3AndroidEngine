package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** How long the units of many computer sides wait for their ways. */
class PathQueueLoadTest {
	@Test
	@EnabledIfEnvironmentVariable(named = "WARSMASH_PATH_LOAD", matches = ".*")
	void report() throws IOException {
		for (final int[] load : new int[][] { { 4, 40 }, { 4, 100 }, { 8, 70 }, { 12, 40 }, { 12, 100 } }) {
			report(load[0], load[1], 2400);
		}
	}

	private static void report(final int sides, final int units, final int steps) throws IOException {
		final PathQueueLoad load = new PathQueueLoad(sides, units);
		final long start = System.nanoTime();
		for (int i = 0; i < steps; i++) {
			load.step();
		}
		final double ms = (System.nanoTime() - start) / 1e6;
		int asked = 0;
		int answered = 0;
		int dropped = 0;
		int nearby = 0;
		long nodes = 0;
		final StringBuilder medians = new StringBuilder();
		final StringBuilder worst = new StringBuilder();
		final List<Integer> all = new ArrayList<>();
		for (final PathQueueLoad.Side side : load.sides) {
			asked += side.asked;
			answered += side.answered;
			dropped += side.dropped;
			nearby += side.sameGoalNearby;
			nodes += side.nodes;
			Collections.sort(side.waits);
			all.addAll(side.waits);
			medians.append(' ').append(at(side.waits, 0.5));
			worst.append(' ').append(at(side.waits, 1));
		}
		Collections.sort(all);
		double x = 0;
		for (final List<CUnit> own : load.units()) {
			for (final CUnit unit : own) {
				x = (x * 1.0001) + unit.getX() + unit.getY();
			}
		}
		System.out.println(String.format(Locale.ROOT, "LOAD %d sides x %d units: asked %.2f/tick answered %.2f/tick "
				+ "dropped %d no way %d (%.0f%%) same goal nearby %d%%; nodes %.0f/tick %.0f/search; wait median %d p90 %d "
				+ "p99 %d worst %d, left %d (longest %d); %.2f ms/step hash %.3f%n  medians%s%n  worst  %s", sides, units,
				(double) asked / steps, (double) answered / steps, dropped, load.noWay, (100.0 * load.noWay) / answered,
				(100 * nearby) / asked, (double) nodes / steps, (double) nodes / (answered + dropped), at(all, 0.5),
				at(all, 0.9), at(all, 0.99), at(all, 1), load.waiting(), load.longestWaiting(), ms / steps, x, medians,
				worst));
	}

	private static int at(final List<Integer> sorted, final double share) {
		return sorted.isEmpty() ? -1 : sorted.get((int) Math.min(sorted.size() - 1, sorted.size() * share));
	}
}
