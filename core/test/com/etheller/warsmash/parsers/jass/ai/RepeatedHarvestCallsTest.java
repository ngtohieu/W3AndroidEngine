package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A script that asks for gold and for lumber again every second, without ever taking its calls back. */
class RepeatedHarvestCallsTest {
	private static final int SECOND = 20;

	/** @return the gold brought home in each of three spans of 40 seconds after the first call */
	private static int[] mined(final String firstCall) throws Exception {
		final AIPlayersWorld world = AIPlayersWorld.withScripts("function main takes nothing returns nothing\n"
				+ "call Sleep(" + firstCall + ")\nloop\ncall HarvestGold(0, 1)\ncall HarvestWood(0, 1)\n"
				+ "call Sleep(1)\nendloop\nendfunction\n", null);
		CUnit worker = null;
		CUnit mine = null;
		for (final CUnit unit : new ArrayList<>(world.game.getUnitsIncludingNew())) {
			if ((unit.getPlayerIndex() == 0) && (unit.getFirstAbilityOfType(CAbilityHarvest.class) != null)) {
				if (worker == null) {
					worker = unit;
				}
				else {
					world.game.removeUnit(unit);
				}
			}
		}
		assertNotNull(worker);
		for (final CUnit unit : world.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().equals(War3ID.fromString("xMin"))
					&& ((mine == null) || (worker.distance(unit) < worker.distance(mine)))) {
				mine = unit;
			}
		}
		world.game.update();
		assertTrue(worker.order(world.game, OrderIds.harvest, mine));
		steps(world, 30 * SECOND);
		final int[] mined = new int[3];
		for (int i = 0; i < mined.length; i++) {
			final int before = world.game.getPlayer(0).getGold();
			steps(world, 40 * SECOND);
			mined[i] = world.game.getPlayer(0).getGold() - before;
		}
		return mined;
	}

	private static void steps(final AIPlayersWorld world, final int steps) {
		for (int i = 0; i < steps; i++) {
			world.game.update();
		}
	}

	/** The first call finds it on its way to the mine, inside or on its way home. */
	@Test
	void aWorkerThatMinesAlreadyGoesOn() throws Exception {
		for (final String firstCall : new String[] { "21", "22", "23", "24", "25", "26", "27" }) {
			final int[] mined = mined(firstCall);
			for (final int gold : mined) {
				assertTrue(gold >= 30, "called at " + firstCall + ": " + Arrays.toString(mined));
			}
			assertEquals(mined[1], mined[2], 10);
		}
	}
}
