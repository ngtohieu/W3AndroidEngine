package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Orders given one after another with the queue key: each waits, runs in its turn and leaves those behind it alone. */
class QueuedOrdersTest {
	private static final int UNIT_ISSUED_ORDER = 38;
	private static final int UNIT_ISSUED_TARGET_ORDER = 40;

	private static class Orders extends ContinuedGame.Story {
		/** What the players order at the start of the next step. */
		final List<Runnable> next = new ArrayList<>();

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String fighter = "\n" + OldSaveWorld.FIGHTER + "\nregenHP=0\nacquire=0\n";
			return "[x0h1]" + fighter + "HP=900\nmanaN=900\nmana0=900\nabilList=Abrf\n" //
					+ "[x0h2]" + fighter + "HP=900\nmanaN=900\nmana0=900\nabilList=Abrf\n" //
					+ "[x0e1]" + fighter + "HP=60\nweapsOn=0\n" //
					+ "[x0t1]\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=900\ntargType=structure\n"
					+ "pathTex=own4\nHP=1500\nrace=human\nweapsOn=1\nacquire=0\nrangeN1=700\nweapTp1=instant\n"
					+ "targs1=ground\ncool1=1\ndice1=1\nsides1=1\ndmgplus1=20\n";
		}

		@Override
		String abilities() {
			return "[Abrf]\ncode=Abrf\nlevels=1\nDataA1=x0h1\nUnitID1=x0h2\nDur1=1\nHeroDur1=0\nCost1=1\nBuffID1=Bbrf\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0h1", 0, 1500, 1500);
				game.place("x0t1", 0, 1200, 1200);
				game.place("x0e1", 1, 1500, 1200);
			}
			this.next.forEach(Runnable::run);
			this.next.clear();
		}
	}

	private final Orders story = new Orders();

	private ContinuedGame begun() throws Exception {
		final ContinuedGame game = new ContinuedGame(this.story);
		game.playTo(5);
		return game;
	}

	private static CUnit walker(final ContinuedGame game) {
		return game.unit("x0h1", 0, 0);
	}

	private void move(final ContinuedGame game, final int orderId, final float x, final float y,
			final boolean queue) {
		this.story.next.add(() -> game.order(walker(game), "CAbilityMove", orderId, x, y, queue));
	}

	private void immediate(final ContinuedGame game, final CUnit unit, final int orderId, final boolean queue) {
		this.story.next.add(() -> game.command(0,
				player -> player.issueImmediateOrder(unit.getHandleId(), 0, orderId, queue)));
	}

	/** The orders the unit's events named since the start. */
	private static List<Integer> orders(final ContinuedGame game, final CUnit unit) {
		final List<Integer> orders = new ArrayList<>();
		for (final String line : game.said) {
			if (line.contains("unit " + unit.getHandleId() + " ")) {
				final int event = Integer.parseInt(line.split("event ")[1].split(" ")[0]);
				if ((event >= UNIT_ISSUED_ORDER) && (event <= UNIT_ISSUED_TARGET_ORDER)) {
					orders.add(Integer.parseInt(line.split("order ")[1]));
				}
			}
		}
		return orders;
	}

	private static void assertAt(final CUnit unit, final float x, final float y) {
		assertTrue(Math.hypot(unit.getX() - x, unit.getY() - y) < 32, unit.getX() + "," + unit.getY());
	}

	@Test
	void aStopGivenBehindAMoveWaitsForItsTurnAndTheNextOrderFollows() throws Exception {
		final ContinuedGame game = begun();
		move(game, OrderIds.move, 1700, 1500, false);
		immediate(game, walker(game), OrderIds.stop, true);
		move(game, OrderIds.move, 1700, 1700, true);
		game.playTo(8);
		assertEquals(Arrays.asList(OrderIds.move), orders(game, walker(game)));
		assertEquals(2, walker(game).getOrderQueue().size());
		game.playTo(100);
		assertEquals(Arrays.asList(OrderIds.move, OrderIds.stop, OrderIds.move), orders(game, walker(game)));
		assertAt(walker(game), 1700, 1700);
		game.close();
	}

	@Test
	void aHoldPositionGivenBehindTheAttackOfATowerWaitsForItsTurn() throws Exception {
		final ContinuedGame game = begun();
		final CUnit tower = game.unit("x0t1", 0, 0);
		this.story.next.add(() -> game.order(tower, "CAbilityAttack", OrderIds.attack,
				game.unit("x0e1", 1, 0).getHandleId(), false));
		immediate(game, tower, OrderIds.holdposition, true);
		game.playTo(8);
		assertEquals(1, tower.getOrderQueue().size());
		game.playTo(150);
		assertTrue(tower.getOrderQueue().isEmpty());
		game.close();
	}

	@Test
	void everyOrderGivenBehindAMorphRunsAfterIt() throws Exception {
		final ContinuedGame game = begun();
		final CUnit unit = walker(game);
		this.story.next.add(() -> game.order(unit, "Abrf", OrderIds.bearform, false));
		move(game, OrderIds.move, 1700, 1500, true);
		move(game, OrderIds.move, 1700, 1700, true);
		move(game, OrderIds.move, 1500, 1700, true);
		game.playTo(200);
		assertEquals("x0h2", unit.getTypeId().toString());
		assertEquals(Arrays.asList(OrderIds.bearform, OrderIds.move, OrderIds.move, OrderIds.move), orders(game, unit));
		assertAt(unit, 1500, 1700);
		game.close();
	}

	@Test
	void anOrderWhoseAbilityWasReplacedOnTheWayStillRunsInItsTurn() throws Exception {
		final ContinuedGame game = begun();
		final CUnit unit = walker(game);
		final int gone = 0x7000000;
		move(game, OrderIds.move, 1700, 1500, false);
		game.playTo(7);
		unit.order(game.game, new COrderTargetPoint(0, gone, OrderIds.move, new AbilityPointTarget(1700, 1700), true), true);
		unit.order(game.game, new COrderTargetWidget(0, gone, OrderIds.move, gone, true), true);
		unit.order(game.game, new COrderTargetPoint(0, gone, OrderIds.move, new AbilityPointTarget(1500, 1700), true), true);
		game.playTo(150);
		assertEquals(Arrays.asList(OrderIds.move, OrderIds.move, OrderIds.move), orders(game, unit));
		assertAt(unit, 1500, 1700);
		game.close();
	}

	@Test
	void theSameRightClickAgainForgetsTheOrdersWaitingBehindIt() throws Exception {
		final ContinuedGame game = begun();
		move(game, OrderIds.smart, 1900, 1500, false);
		move(game, OrderIds.smart, 1900, 1900, true);
		game.playTo(8);
		assertEquals(1, walker(game).getOrderQueue().size());
		move(game, OrderIds.smart, 1900, 1500, false);
		game.playTo(120);
		assertAt(walker(game), 1900, 1500);
		game.close();
	}

	@Test
	void aQueuedRightClickOnTheSpotTheUnitIsWalkingToIsKeptWhenOthersWaitBeforeIt() throws Exception {
		final ContinuedGame game = begun();
		move(game, OrderIds.move, 1520, 1500, false);
		move(game, OrderIds.smart, 1700, 1500, true);
		move(game, OrderIds.smart, 1700, 1700, true);
		game.playTo(15);
		assertEquals(1, walker(game).getOrderQueue().size());
		move(game, OrderIds.smart, 1700, 1500, true);
		game.playTo(150);
		assertAt(walker(game), 1700, 1500);
		assertEquals(4, orders(game, walker(game)).size());
		game.close();
	}

	@Test
	void aPatrolPointOnAUnitThatLeftTheGameIsNoPoint() throws Exception {
		final ContinuedGame game = begun();
		final CUnit unit = walker(game);
		move(game, OrderIds.patrol, 1700, 1500, false);
		game.playTo(8);
		final int gone = game.unit("x0e1", 1, 0).getHandleId();
		game.game.removeUnit(game.unit("x0e1", 1, 0));
		game.playTo(10);
		unit.order(game.game, new COrderTargetWidget(0, moveHandle(unit), OrderIds.patrol, gone, true), true);
		game.playTo(100);
		assertEquals(OrderIds.patrol, unit.getCurrentOrderId());
		game.close();
	}

	private static int moveHandle(final CUnit unit) {
		return unit.getFirstAbilityOfType(CAbilityMove.class).getHandleId();
	}
}
