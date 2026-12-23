package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.parsers.jass.ai.AIController;
import com.etheller.warsmash.parsers.jass.ai.AITown;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** One order for a gold mine out of reach: the tree tears itself out, walks up to it, takes root and takes it. */
class FarGoldMineTest {
	private static final int PASSIVE = 15;
	private static final int ORDER = 5;
	private static final int SECOND = 20;
	private static final int TREE_X = 640;
	private static final int MINE_X = TREE_X + 1024;
	private static final int Y = 1024;
	/** From the range of 500, each of the two with a radius of 72. */
	private static final int REACH = 644;

	private static class Grove extends ContinuedGame.Story {
		private final int order;

		private Grove(final int order) {
			this.order = order;
		}

		@Override
		String units() {
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=1800\nnsight=1800\ntargType=structure"
					+ "\ntype=mechanical\npathTex=own4\nHP=1500\nrace=human\ndeath=2\nbldtm=1\npreventPlace=unbuildable\nabilList=";
			return "[x0t1]" + building + "Aro9,Aent\nmovetp=foot\nspd=200\nturnRate=0.5\npropWin=60\n[x0m1]" + building
					+ "Agld\n[x0m3]" + building + "Aegm\n[x0b1]" + building + "\n[x0w1]\nHP=120\nmovetp=foot\nspd=200\ncollision=16\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[Aent]", "code=Aent", "levels=1", "Rng1=500", "UnitID1=x0m3",
					"targs1=ground,structure,neutral", "[Agld]", "code=Agld", "levels=1", "DataA1=300", "DataB1=0.6",
					"DataC1=1", "[Aegm]", "code=Aegm", "levels=1", "DataA1=10", "DataB1=0.4", "[Aro9]", "code=Aroo",
					"levels=1", "DataA1=1", "DataB1=2", "DataC1=1", "DataD1=1", "Dur1=2.5", "HeroDur1=1", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0t1", 0, TREE_X, Y);
				game.place("x0m1", PASSIVE, MINE_X, Y);
			}
			if (step == ORDER) {
				game.unit("x0t1", 0, 0).order(game.game, this.order, game.unit("x0m1", PASSIVE, 0));
			}
		}
	}

	private static boolean isRooted(final ContinuedGame game) {
		return game.unit("x0t1", 0, 0).isBuilding();
	}

	private static boolean isTaken(final ContinuedGame game) {
		return game.unit("x0m1", PASSIVE, 0).isHidden();
	}

	@ParameterizedTest
	@ValueSource(ints = { OrderIds.entangle, OrderIds.entangleinstant })
	void aRootedTreeWalksToTheMineAndTakesIt(final int order) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Grove(order));
		game.playTo(ORDER + 10);
		final CUnit tree = game.unit("x0t1", 0, 0);
		assertTrue(tree.isBuilding());
		assertEquals(order, tree.getCurrentOrderId());
		assertEquals(OrderIds.entangle, tree.getCurrentBehavior().getHighlightOrderId());
		game.playTo(ORDER + (2 * SECOND));
		assertFalse(tree.isBuilding());
		assertEquals(order, tree.getCurrentOrderId());
		int step = ORDER + (2 * SECOND);
		while (!tree.isBuilding()) {
			game.playTo(++step);
			assertTrue(step < (60 * SECOND));
		}
		final double distance = Math.hypot(MINE_X - tree.getX(), Y - tree.getY());
		assertTrue((distance <= REACH) && (distance > (REACH - 100)), "from " + distance);
		final int rooted = step;
		while (!isTaken(game)) {
			game.playTo(++step);
			assertTrue(step < (rooted + (10 * SECOND)));
		}
		assertEquals(rooted + 50, step);
		game.playTo(step + 1);
		assertTrue(tree.isBuilding());
		assertTrue(game.unit("x0m3", 0, 0).isBuilding());
		game.close();
	}

	@Test
	void theTreeStaysUprootedWhenTheMineIsGoneOnTheWay() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Grove(OrderIds.entangle) {
			@Override
			void before(final int step, final ContinuedGame game) {
				super.before(step, game);
				if (step == (2 * SECOND)) {
					game.unit("x0m1", PASSIVE, 0).setHidden(true);
				}
			}
		});
		game.playTo(20 * SECOND);
		final CUnit tree = game.unit("x0t1", 0, 0);
		assertFalse(tree.isBuilding());
		// It has come to the place as near as its own radius.
		assertEquals(REACH, Math.hypot(MINE_X - tree.getX(), Y - tree.getY()), 72);
		assertEquals(0, tree.getCurrentOrderId());
		assertEquals(tree.getStopBehavior(), tree.getCurrentBehavior());
		game.close();
	}

	@Test
	void theTreeStaysRootedWhenThereIsNoPlaceByTheMine() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Grove(OrderIds.entangle) {
			@Override
			void before(final int step, final ContinuedGame game) {
				if (step == 2) {
					for (int x = -704; x <= 704; x += 128) {
						for (int y = -704; y <= 704; y += 128) {
							if ((x * x) + (y * y) > 128 * 128) {
								game.place("x0b1", 1, MINE_X + x, Y + y);
							}
						}
					}
				}
				super.before(step, game);
			}
		});
		game.playTo(10 * SECOND);
		assertTrue(isRooted(game));
		assertFalse(isTaken(game));
		assertEquals(TREE_X, game.unit("x0t1", 0, 0).getX(), 1);
		assertEquals(0, game.unit("x0t1", 0, 0).getCurrentOrderId());
		game.close();
	}

	@Test
	void anOrderOnTheWayEndsIt() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Grove(OrderIds.entangle) {
			@Override
			void before(final int step, final ContinuedGame game) {
				super.before(step, game);
				if (step == (3 * SECOND)) {
					game.unit("x0t1", 0, 0).order(game.game, OrderIds.stop, null);
				}
				if (step == (4 * SECOND)) {
					game.unit("x0t1", 0, 0).order(game.game, OrderIds.root,
							new AbilityPointTarget(MINE_X - 500, Y));
				}
			}
		});
		game.playTo(25 * SECOND);
		assertTrue(isRooted(game));
		assertFalse(isTaken(game));
		game.close();
	}

	@Test
	void aSavedGameGoesOnWithTheOrder() throws IOException {
		assertEquals("", ContinuedGame.differences(new Grove(OrderIds.entangle), ORDER + 2, 12 * SECOND, 17, 16 * SECOND));
	}

	@SuppressWarnings("unchecked")
	private static List<AITown> towns(final AIController ai) {
		return (List<AITown>) TestObjects.get(ai, "towns");
	}

	/**
	 * A computer player takes the mine by its hall. Once that one is used up it does not send the hall to another one out
	 * of its reach, though its town has that mine now; its own order for it still makes the hall go.
	 */
	@Test
	void theHallOfAComputerPlayerStaysWhenItsMineIsUsedUp() throws IOException {
		final int used = 10 * SECOND;
		final AIController[] ai = { null };
		final ContinuedGame game = new ContinuedGame(new Grove(OrderIds.entangle) {
			@Override
			void before(final int step, final ContinuedGame game) {
				if (step == 1) {
					game.place("x0t1", 0, TREE_X, Y).getClassifications().add(CUnitClassification.TOWNHALL);
					game.place("x0m1", PASSIVE, TREE_X, Y + 500);
					game.place("x0m1", PASSIVE, MINE_X, Y);
					final CUnit wisp = game.place("x0w1", 0, TREE_X - 300, Y);
					wisp.getClassifications().add(CUnitClassification.PEON);
					wisp.add(game.game, new CAbilityWispHarvest(game.game.getHandleIdAllocator().createId(),
							War3ID.fromString("Awha"), War3ID.fromString("Awha"), 5, 1f, 500f, 100f));
					ai[0] = new AIController(game.game, null, 0);
					towns(ai[0]).add(new AITown(0, TREE_X, Y, game.unit("x0m1", PASSIVE, 0)));
				}
				if (step > 1) {
					ai[0].harvestGold(0, 5);
					ai[0].update();
				}
				if (step == used) {
					game.unit("x0m3", 0, 0).kill(game.game);
					game.game.removeUnit(game.unit("x0m1", PASSIVE, 0));
				}
			}
		});
		game.playTo(used - 1);
		final CUnit hall = game.unit("x0t1", 0, 0);
		assertTrue(game.unit("x0m1", PASSIVE, 0).isHidden());
		assertTrue(hall.isBuilding());
		for (int step = used; step < (used + (40 * SECOND)); step += SECOND) {
			game.playTo(step);
			assertTrue(hall.isBuilding(), "at " + step);
		}
		final CUnit far = game.unit("x0m1", PASSIVE, 0);
		assertEquals(far, ai[0].getTown(0).getMine());
		assertFalse(far.isHidden());
		hall.order(game.game, OrderIds.entangle, far);
		game.playTo(used + (42 * SECOND));
		assertFalse(hall.isBuilding());
		game.close();
	}
}
