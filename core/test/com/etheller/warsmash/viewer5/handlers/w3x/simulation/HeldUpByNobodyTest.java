package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** A unit shut in by others that stand is on its way itself, but that is no reason to look for a way behind others. */
class HeldUpByNobodyTest {
	private static final int CELLS = 128;

	@Test
	void aUnitShutInByStandingOnesSearchesOnceAtATime() throws Exception {
		final WalkingWorld world = new WalkingWorld(CELLS, new short[CELLS * CELLS]);
		final CUnit walker = world.unit(0, 1200f, 2016f, 0f, 270, 31f, 0.6f, 1.05f);
		world.order(walker, new AbilityPointTarget(3400f, 2016f));
		for (int i = 0; i < 20; i++) {
			world.step();
		}
		final float x = walker.getX();
		final float y = walker.getY();
		for (int i = 0; i < 10; i++) {
			final double angle = (i * Math.PI) / 5;
			world.unit(1, x + (float) (64 * StrictMath.cos(angle)), y + (float) (64 * StrictMath.sin(angle)), 0f, 0, 31f,
					0.6f, 1.05f);
		}
		final List<Object> jobs = new ArrayList<>();
		world.watch(new WalkingWorld.Watcher() {
			@Override
			public void asked(final int tick) {
				for (final Object job : (Queue<?>) TestObjects
						.get(world.simulation.getPathfindingProcessors()[0], "moveQueue")) {
					if (!jobs.contains(job)) {
						jobs.add(job);
					}
				}
			}

			@Override
			public void searched(final int player) {
			}
		});
		for (int i = 0; i < 200; i++) {
			world.step();
		}
		assertTrue(jobs.size() > 3, "searches " + jobs.size());
		for (final Object job : jobs) {
			assertEquals(1, TestObjects.get(job, "beginnings"));
			assertEquals(false, TestObjects.get(job, "throughHeldUp"));
		}
	}
}
