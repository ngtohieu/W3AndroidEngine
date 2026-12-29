package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

class ForestRallyTest {
	private static final float X = 6000;
	private static final float Y = 6000;

	@Test
	void aWorkerSentIntoAForestCutsATreeAtItsEdgeAsSoonAsItStopsThere() throws IOException {
		final StepBenchWorld world = new StepBenchWorld();
		final List<CDestructable> trees = new ArrayList<>();
		for (int column = 0; column < 9; column++) {
			for (int row = 0; row < 9; row++) {
				trees.add(world.tree(X + (column * 128), Y + ((row - 4) * 128)));
			}
		}
		final CUnit worker = world.unit(StepBenchWorld.WORKER, 0, X - 450, Y - 200);
		world.game.update();
		worker.order(world.game, OrderIds.smart, trees.get((4 * 9) + 4));

		// the walk to the edge takes under six seconds, the first chop two more
		for (int i = 0; (i < 200) && trees.stream().noneMatch((tree) -> tree.getLife() < 50); i++) {
			world.game.update();
		}

		assertTrue(trees.stream().anyMatch((tree) -> tree.getLife() < 50),
				worker.getX() + " " + worker.getY() + " " + worker.getCurrentBehavior());
	}
}
