package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Attack-moves and patrols through a gate that opens and shuts and over a bridge they share. */
class OrdersInOddPlacesTest {
	private static final int MINUTE = 1200;
	private static final int GATE_BEAT = 100;

	/** A river along the map with one crossing at y 1500. */
	private static class River extends ContinuedGame.Story {
		@Override
		String units() {
			return "[x0h1]\n" + OldSaveWorld.FIGHTER + "\nacquire=600\nHP=9000\n[x0e1]\n" + OldSaveWorld.FIGHTER
					+ "\nHP=9000\nweapsOn=0\nregenHP=0\n";
		}

		@Override
		String destructables() {
			return "[xgat]\nHP=500\ntargType=wall\npathTex=own4\npathTexDeath=none\n";
		}

		int crossingTop() {
			return 1536;
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int x = 1728 + 16; x < 1856; x += 32) {
				for (int y = 16; y < 3200; y += 32) {
					if ((y < 1408) || (y > crossingTop())) {
						game.game.getPathingGrid().setTerrainFlag(x, y, PathingFlags.UNWALKABLE, true);
					}
				}
			}
		}
	}

	private static final class Gate extends River {
		@Override
		void placed(final ContinuedGame game) {
			super.placed(game);
			game.game.createDestructable(War3ID.fromString("xgat"), 1792, 1472, 0, 1, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0h1", 0, 1300, 1500);
				game.place("x0e1", 1, 2100, 1500);
			}
			if (step == 10) {
				game.order(game.unit("x0h1", 0, 0), "CAbilityAttack", OrderIds.attack, 2300, 1500, false);
			}
			if ((step % GATE_BEAT) == (GATE_BEAT / 2)) {
				final CDestructable gate = game.game.getDestructables().get(0);
				gate.setLife(game.game, gate.isDead() ? 500 : 0);
			}
		}
	}

	private static final class Bridge extends River {
		/** Wide enough for two units to pass each other wherever they meet. */
		@Override
		int crossingTop() {
			return 1600;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0h1", 0, 1300, 1450);
				game.place("x0h1", 0, 2300, 1450);
			}
			if (step == 10) {
				for (int i = 0; i < 2; i++) {
					final CUnit unit = game.unit("x0h1", 0, i);
					game.order(unit, "CAbilityMove", OrderIds.patrol, unit.getX() < 1800 ? 2300 : 1300, 1500, false);
				}
			}
		}
	}

	@Test
	void anAttackMoveComesThroughAGateThatShutsNowAndThenAndThenOnlyFights() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Gate());
		game.playTo(MINUTE / 2);
		final CUnit unit = game.unit("x0h1", 0, 0);
		final CUnit enemy = game.unit("x0e1", 1, 0);
		assertTrue(unit.getX() > 1856, "at " + unit.getX());
		final float life = enemy.getLife();
		int changes = 0;
		CBehavior now = unit.getCurrentBehavior();
		for (int step = MINUTE / 2; step <= ((MINUTE * 3) / 2); step++) {
			game.playTo(step);
			if (unit.getCurrentBehavior() != now) {
				now = unit.getCurrentBehavior();
				changes++;
			}
		}
		assertTrue(changes < 10, "changes in a minute: " + changes);
		assertTrue(enemy.getLife() < (life - 200), "life " + enemy.getLife());
		game.close();
	}

	@Test
	void twoPatrolsOverOneBridgeBothKeepComingToBothEnds() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Bridge());
		game.playTo(MINUTE);
		final int[] legs = new int[2];
		final boolean[] left = new boolean[2];
		final boolean[] right = new boolean[2];
		for (int step = MINUTE; step <= (2 * MINUTE); step++) {
			game.playTo(step);
			for (int i = 0; i < 2; i++) {
				final float x = game.unit("x0h1", 0, i).getX();
				if ((x < 1400) && !left[i]) {
					left[i] = true;
					right[i] = false;
					legs[i]++;
				}
				if ((x > 2200) && !right[i]) {
					right[i] = true;
					left[i] = false;
					legs[i]++;
				}
			}
		}
		// The way is 1000 long at 270 a second: at most 16 in a minute.
		assertTrue((legs[0] >= 10) && (legs[1] >= 10), "legs " + legs[0] + " " + legs[1]);
		game.close();
	}
}
