package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.OutsideQuestions;

/**
 * Two players' machines run the same steps, but only one of them shows a building preview, a pointer, a minimap and
 * panels. What that one asks must not be seen in the game.
 */
class OutsideQuestionsTest {
	private static final int SEEDS = 20;
	private static final int STEPS = 160;
	private static final int ROUND = 40;
	private static final int UNITS = 40;
	private static final int WALLS = 6;
	private static final int WALL_PARTS = 96;

	/**
	 * A crowd that is sent through walls of buildings and trees again and again. Parts of the walls come and go, also
	 * while the whole crowd stands and waits for its searches, when nothing else in the game asks where one can walk.
	 */
	private static final class World {
		private final StepBenchWorld world = new StepBenchWorld();
		private final CSimulation game = this.world.game;
		private final Random random;
		private final List<CUnit> walkers = new ArrayList<>();
		private final List<CWidget> walls = new ArrayList<>();
		private boolean east;
		private int searchedLong;

		World(final int seed) throws IOException {
			this.random = new Random(seed);
			for (int wall = 0; wall < WALLS; wall++) {
				final int gap = this.random.nextInt(WALL_PARTS);
				for (int part = 0; part < WALL_PARTS; part++) {
					if (part != gap) {
						build(wall, part);
					}
				}
			}
			for (int i = 0; i < UNITS; i++) {
				this.walkers.add(this.world.unit((i % 5) == 0 ? StepBenchWorld.ARCHER : StepBenchWorld.RUNNER, 0,
						500 + ((i % 8) * 80), 5000 + ((i / 8) * 80)));
			}
			this.game.update();
		}

		private static float wallX(final int wall) {
			return 1984 + (wall * 1536);
		}

		private void build(final int wall, final int part) {
			final float x = wallX(wall);
			final float y = 64 + (part * 128);
			this.walls.add(this.random.nextInt(3) == 0 ? this.world.tree(x, y)
					: this.world.unit(StepBenchWorld.HALL, 0, x, y));
		}

		/** What a player orders and a script does before the coming step, the same on both machines. */
		void play(final int step) {
			final int inRound = step % ROUND;
			if (inRound == 0) {
				this.east = !this.east;
				// every second time into a wall: such a search is not led by the parts of the map it has to cross
				final float x = (step % (2 * ROUND)) == 0 ? wallX(this.east ? WALLS - 1 : 0)
						: this.east ? StepBenchWorld.SIZE - 700 : 700;
				final float y = 1000 + this.random.nextInt(10000);
				for (final CUnit unit : this.walkers) {
					final CAbilityMove move = unit.getFirstAbilityOfType(CAbilityMove.class);
					unit.order(this.game, new COrderTargetPoint(0, move.getHandleId(), OrderIds.move,
							new AbilityPointTarget(x, y), false), false);
				}
			}
			else if (inRound == (ROUND - 5)) {
				for (final CUnit unit : this.walkers) {
					unit.order(this.game, new COrderNoTarget(0, 0, OrderIds.stop, false), false);
				}
			}
			if ((inRound < 6) || (this.random.nextInt(4) == 0)) {
				for (int i = this.random.nextInt(inRound < 6 ? 40 : 4); i > 0; i--) {
					final CWidget gone = this.walls.remove(this.random.nextInt(this.walls.size()));
					if (gone instanceof CUnit) {
						((CUnit) gone).kill(this.game);
					}
					else {
						gone.setLife(this.game, 0);
					}
				}
			}
			else if (this.walls.size() < (WALLS * WALL_PARTS)) {
				for (int i = 0; i < 6; i++) {
					build(this.random.nextInt(WALLS), this.random.nextInt(WALL_PARTS));
				}
			}
		}

		void step() {
			this.game.update();
			for (final CPathfindingProcessor processor : processors()) {
				this.searchedLong += (processor != null) && (processor.queueLength() > 0) ? 1 : 0;
			}
		}

		private CPathfindingProcessor[] processors() {
			return (CPathfindingProcessor[]) TestObjects.get(this.game, "pathfindingProcessors");
		}

		/** The way of every unit and the points the searches looked at. */
		long searches() {
			long sum = 1;
			final float[] points = new float[64];
			for (final CUnit unit : this.walkers) {
				final int count = unit.copyPathPoints(points, 0, points.length / 2);
				sum = (sum * 1_000_003L) ^ count;
				for (int i = 0; i < (count * 2); i++) {
					sum = (sum * 1_000_003L) ^ Float.floatToIntBits(points[i]);
				}
			}
			for (final CPathfindingProcessor processor : processors()) {
				if (processor != null) {
					sum = (sum * 1_000_003L) ^ (Integer) TestObjects.get(processor, "totalIterations");
					sum = (sum * 1_000_003L) ^ processor.queueLength();
				}
			}
			return sum;
		}
	}

	@Test
	void theQuestionsOfOnePlayersScreenChangeNothingInTheGame() throws IOException {
		int searchedLong = 0;
		final List<String> apart = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			final World asked = new World(seed);
			final World alone = new World(seed);
			final OutsideQuestions questions = new OutsideQuestions(0, StepBenchWorld.HALL, seed);
			boolean sameSearches = true;
			for (int step = 0; step < STEPS; step++) {
				asked.play(step);
				alone.play(step);
				questions.askAll(asked.game);
				asked.step();
				alone.step();
				if (sameSearches && (asked.searches() != alone.searches())) {
					sameSearches = false;
					apart.add("seed " + seed + " searches from step " + step);
				}
				if (SimulationChecksum.compute(asked.game) != SimulationChecksum.compute(alone.game)) {
					apart.add("seed " + seed + " checksum from step " + step);
					break;
				}
			}
			searchedLong += alone.searchedLong;
			SimulationChecksum.gameClosed(asked.game);
			SimulationChecksum.gameClosed(alone.game);
		}
		assertEquals(new ArrayList<>(), apart);
		assertTrue(searchedLong > (SEEDS * 10), "steps that ended with a search under way: " + searchedLong);
	}
}
