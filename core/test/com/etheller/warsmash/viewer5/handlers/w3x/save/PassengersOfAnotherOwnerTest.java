package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * A transport, a burrow and an entangled mine given to the enemy with units inside: those stay inside, their owner's, and
 * come out when the enemy unloads them and when what holds them dies or is removed.
 */
class PassengersOfAnotherOwnerTest {
	private static final int GIVEN = 56;
	private static final int END = 70;

	private static final class Given extends ContinuedGameTest.Carriers {
		private final String type;
		private final String end;

		private Given(final String type, final String end) {
			this.type = type;
			this.end = end;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step < GIVEN) {
				super.before(step, game);
			}
			else if (step == GIVEN) {
				game.unit(this.type, 0, 0).changeOwner(game.game, 1, true);
			}
			else if (step == END) {
				final CUnit holder = game.unit(this.type, 1, 0);
				if (this.end.equals("kill")) {
					holder.kill(game.game);
				}
				else if (this.end.equals("remove")) {
					game.game.removeUnit(holder);
				}
				else if (this.type.equals("x0u1")) {
					game.order(holder, "Astd", OrderIds.standdown, false);
				}
				else {
					game.order(holder, "Adro", OrderIds.unloadall, 1100, 1100, false);
				}
			}
		}
	}

	private static List<CUnit> inside(final ContinuedGame game, final CUnit holder) {
		final List<CUnit> inside = new ArrayList<>();
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.getLoadedIn() == holder) {
				inside.add(unit);
			}
		}
		return inside;
	}

	@Test
	void comeOutAtEveryEnd() throws IOException {
		for (final String type : new String[] { "x0z1", "x0u1", "x0m3" }) {
			for (final String end : new String[] { "unload", "kill", "remove" }) {
				if (type.equals("x0m3") && end.equals("unload")) {
					continue;
				}
				final ContinuedGame game = new ContinuedGame(new Given(type, end));
				game.playTo(END - 1);
				final CUnit holder = game.unit(type, 1, 0);
				final List<CUnit> inside = inside(game, holder);
				assertFalse(inside.isEmpty(), type);
				assertEquals(inside.size(), holder.getCargoData().getCargoCount());
				game.playTo(END + 130);
				for (final CUnit unit : inside) {
					final String name = type + " " + end + " " + unit.getTypeId();
					assertSame(null, unit.getLoadedIn(), name);
					assertEquals(0, unit.getPlayerIndex(), name);
					assertFalse(unit.isHidden() || unit.isPaused(), name);
					assertTrue(game.game.getUnits().contains(unit) || unit.isDead(), name);
				}
				game.close();
			}
		}
	}
}
