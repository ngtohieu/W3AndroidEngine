package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Measured (1.29): an Acolyte has no order any more 1.0 s after its building appears, wherever it came from. */
class AcolyteFreeAfterBuildingTest extends BuildingTestWorld {
	private void isFreeAfterASecond(final float distance) {
		final CUnit acolyte = unit(Race.UNDEAD.worker, OWNER, SITE_X - distance, SITE_Y);
		run(1);
		startSite(Race.UNDEAD, acolyte);
		int steps = 0;
		while ((acolyte.getCurrentOrderId() != 0) && (steps < (5 * SECOND))) {
			run(1);
			steps++;
		}
		assertEquals(SECOND, steps, "from " + distance);
	}

	@Test
	void fromNear() {
		isFreeAfterASecond(90);
	}

	@Test
	void fromFar() {
		isFreeAfterASecond(700);
	}

	@Test
	void anOrderThatWaitsBeginsThen() {
		final CUnit acolyte = unit(Race.UNDEAD.worker, OWNER, SITE_X - 90, SITE_Y);
		run(1);
		startSite(Race.UNDEAD, acolyte);
		acolyte.order(this.game, new COrderTargetPoint(OWNER,
				acolyte.getFirstAbilityOfType(
						CAbilityMove.class).getHandleId(),
				OrderIds.move, new AbilityPointTarget(SITE_X - 600, SITE_Y), true), true);
		run(SECOND - 1);
		assertEquals(LODGE.getValue(), acolyte.getCurrentOrderId());
		run(1);
		assertEquals(OrderIds.move, acolyte.getCurrentOrderId());
	}
}
