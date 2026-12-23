package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorBuild;

/**
 * Computer players at war with each other and with the forces of a mission. Nothing may throw, no building may stop
 * working on its queue and no builder may stand about, at a site where nothing is built or on the way to one. Longer
 * games: -Dai.minutes=60 -Dai.seed=0 and so on; seeds 0 to 4 bring every race at every difficulty.
 */
class AIEndurancePlayTest {
	private static final int SECOND = 20;
	private static final int PATIENCE = 60 * SECOND;
	private static final int ORDER_PERIOD = 40 * SECOND;
	private static final int MINUTES = Integer.getInteger("ai.minutes", 8);
	private static final int SEED = Integer.getInteger("ai.seed", 3);

	private static final class Watched {
		private War3ID item;
		private float progress;
		private int queueSince;
		private float x;
		private float y;
		private int builderSince;
	}

	@Test
	void eightPlayersKeepWorking() throws Exception {
		assertTrue(play(new AIPlayersWorld(SEED, false)) > 200);
	}

	@Test
	void fourPlayersAndTwoForcesKeepWorking() throws Exception {
		final AIPlayersWorld world = AIPlayersWorld.withForces(SEED, 4, 2);
		assertTrue(play(world) > 100);
		assertTrue(world.said.size() >= (MINUTES / 2), "only waves " + world.said);
	}

	/** @return the number of units the players had */
	private static int play(final AIPlayersWorld world) {
		final Map<CUnit, Watched> watched = new IdentityHashMap<>();
		final List<String> findings = new ArrayList<>();
		for (int step = 0; step < (MINUTES * 60 * SECOND); step++) {
			if ((world.ai.size() < AIPlayersWorld.PLAYERS) && ((step % ORDER_PERIOD) == 0)) {
				final int order = step / ORDER_PERIOD;
				world.ai.get(4 + (order % 2)).command(1 + ((order / 2) % 4), (order / 8) % 2);
			}
			world.game.update();
			if ((step % SECOND) == 0) {
				for (final CUnit unit : world.game.getUnits()) {
					if (!unit.isDead() && (unit.getPlayerIndex() < AIPlayersWorld.PLAYERS)) {
						watch(world, unit, watched.computeIfAbsent(unit, (key) -> new Watched()), step, findings);
					}
				}
			}
		}
		assertEquals(List.of(), findings);
		for (final AIPlayersWorld.PlayerEnvironment environment : world.ai) {
			assertEquals(0, environment.errors());
		}
		return watched.size();
	}

	private static void watch(final AIPlayersWorld world, final CUnit unit, final Watched state, final int step,
			final List<String> findings) {
		final War3ID item = unit.getBuildQueue()[0];
		if ((item == null) || !item.equals(state.item) || (unit.getConstructionProgress() != state.progress)) {
			state.queueSince = step;
			state.item = item;
			state.progress = unit.getConstructionProgress();
		}
		else if ((step - state.queueSince) == PATIENCE) {
			findings.add(describe(unit, step) + " makes no progress with " + item);
		}
		final boolean builds = (unit.getCurrentBehavior() instanceof AbstractCBehaviorBuild)
				|| ((unit.getCurrentBehavior() instanceof CBehaviorMove) && (unit.getCurrentOrder() != null)
						&& (world.game.getUnitData()
								.getUnitType(new War3ID(unit.getCurrentOrder().getOrderId())) != null));
		if (!builds || unit.isHidden() || (unit.getX() != state.x) || (unit.getY() != state.y)) {
			state.builderSince = step;
			state.x = unit.getX();
			state.y = unit.getY();
		}
		else if ((step - state.builderSince) == PATIENCE) {
			findings.add(describe(unit, step) + " stands still and builds nothing");
		}
	}

	private static String describe(final CUnit unit, final int step) {
		return unit.getTypeId() + " of player " + unit.getPlayerIndex() + " in minute " + (step / (60 * SECOND));
	}
}
