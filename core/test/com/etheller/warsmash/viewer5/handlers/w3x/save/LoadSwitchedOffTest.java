package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A script takes the Load of a ship away and gives it back while units on the shore still go aboard. */
class LoadSwitchedOffTest {
	private static final War3ID LOAD = War3ID.fromString("Aloa");

	@Test
	void unitsStillOnTheirWayToTheShipDoNotStopTheGame() throws IOException {
		for (int offAt = 12; offAt <= 60; offAt += 8) {
			final ShoreTransportsTest.Trip story = new ShoreTransportsTest.Trip(ShoreTransportsTest.Where.WATER,
					ShoreTransportsTest.Event.NOTHING, ShoreTransportsTest.When.PUTTING_DOWN,
					ShoreTransportsTest.Whom.CARRIERS);
			final ContinuedGame game = new ContinuedGame(story);
			final ShoreTransportsTest.Mover mover = ShoreTransportsTest.Mover.SHIP_LOADS;
			game.playTo(9);
			final CUnit ship = story.carrier(game, mover);
			for (final int handle : story.carried.get(mover.ordinal())) {
				((CUnit) game.game.getWidget(handle)).order(game.game, OrderIds.smart, ship);
			}
			game.playTo(offAt);
			game.game.getPlayer(0).setAbilityEnabled(game.game, LOAD, false);
			game.game.flushRequirementUpdates();
			game.playTo(offAt + 2);
			game.game.getPlayer(0).setAbilityEnabled(game.game, LOAD, true);
			game.game.flushRequirementUpdates();
			game.playTo(offAt + 80);
			assertTrue(!ship.isDead());
		}
	}
}
