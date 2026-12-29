package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Where a unit goes after a fight when a script moved it there from its place. */
class PostKeptTest {
	private static final class Place extends ContinuedGame.Story {
		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\n[x005]\n" + OldSaveWorld.FIGHTER + "\nweapsOn=0\nacquire=0\n";
		}

		@Override
		String script() {
			return "native SetUnitX takes unit u, real x returns nothing\nnative SetUnitY takes unit u, real y returns nothing\n"
					+ "native SetUnitPosition takes unit u, real x, real y returns nothing\n"
					+ "native KillUnit takes unit u returns nothing\n";
		}
	}

	private interface Way {
		void bring(ContinuedGame game, CUnit unit);
	}

	/** How far from its first place the unit stands in the end: it was taken 700 away from it to an enemy, who dies. */
	private static double left(final int saveAt, final int wait, final Way way) throws IOException {
		final Place story = new Place();
		ContinuedGame game = new ContinuedGame(story);
		game.playTo(1);
		game.place("x001", 0, 1000, 1000);
		game.playTo(20);
		way.bring(game, game.unit("x001", 0, 0));
		game.playTo(100 + wait);
		assertEquals(700, game.unit("x001", 0, 0).getX() - 1000, 20);
		if (saveAt > 0) {
			final ContinuedGame loaded = ContinuedGame.load(story, game.save());
			game.close();
			game = loaded;
		}
		final CUnit enemy = game.place("x005", 1, 1800, 1000);
		game.playTo(140 + wait);
		final CUnit unit = game.unit("x001", 0, 0);
		assertTrue(unit.isAttackingByItself(), "it fights");
		game.call("KillUnit", enemy);
		game.playTo(400 + wait);
		final double distance = Math.hypot(unit.getX() - 1000, unit.getY() - 1000);
		game.close();
		return distance;
	}

	@Test
	void aUnitMovedByItsCoordinatesGoesBackAfterTheFight() throws IOException {
		final Way byX = (game, unit) -> game.call("SetUnitX", unit, 1700f);
		assertEquals(48, left(0, 0, byX), 3);
		assertEquals(48, left(1, 0, byX), 3);
		assertEquals(48, left(0, 400, byX), 3);
		assertEquals(48, left(0, 0, (game, unit) -> {
			game.call("SetUnitX", unit, 1300f);
			game.playTo(30);
			game.call("SetUnitY", unit, 1010f);
			game.call("SetUnitX", unit, 1700f);
			game.playTo(40);
			game.call("SetUnitY", unit, 1000f);
		}), 3);
	}

	@Test
	void aUnitPlacedOrOrderedStaysWhereTheFightEnds() throws IOException {
		assertEquals(700, left(0, 0, (game, unit) -> game.call("SetUnitPosition", unit, 1700f, 1000f)), 60);
		assertEquals(700, left(0, 0,
				(game, unit) -> unit.order(game.game, OrderIds.move, new AbilityPointTarget(1700, 1000))), 60);
		assertEquals(700, left(0, 0, (game, unit) -> {
			game.call("SetUnitX", unit, 1700f);
			game.playTo(30);
			game.call("SetUnitPosition", unit, 1700f, 1000f);
		}), 60);
		assertEquals(700, left(0, 0, (game, unit) -> {
			game.call("SetUnitX", unit, 1700f);
			game.playTo(30);
			unit.order(game.game, OrderIds.stop, null);
		}), 60);
	}
}
