package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** Whatever a member of a game sends, the game goes on, and it stays the same game on every machine. */
class OrdersOfAnyKindTest {
	private static final int GAMES = 10;
	private static final int ORDERS = 10_000;
	private static final int ORDERS_PER_STEP = 20;

	private static CPlayerUnitOrderListener[] players(final RandomOrdersGame game) {
		final CPlayerUnitOrderListener[] players = new CPlayerUnitOrderListener[RandomOrdersGame.PLAYERS];
		for (int i = 0; i < players.length; i++) {
			players[i] = new CPlayerUnitOrderExecutor(game.game, i);
		}
		return players;
	}

	private static void sound(final RandomOrdersGame game) {
		for (int i = 0; i < RandomOrdersGame.PLAYERS; i++) {
			assertTrue((game.game.getPlayer(i).getGold() >= 0) && (game.game.getPlayer(i).getLumber() >= 0));
		}
		for (final CUnit unit : game.game.getUnits()) {
			assertFalse(Float.isNaN(unit.getX()) || Float.isNaN(unit.getY()) || Float.isNaN(unit.getLife()));
		}
	}

	@Test
	void aHundredThousandRandomOrdersLeaveTwoMachinesWithOneGame() throws Exception {
		for (int seed = 0; seed < GAMES; seed++) {
			final RandomOrdersGame one = new RandomOrdersGame(seed);
			final RandomOrdersGame other = new RandomOrdersGame(seed);
			final CPlayerUnitOrderListener[] onOne = players(one);
			final CPlayerUnitOrderListener[] onOther = players(other);
			for (int i = 1; i <= ORDERS; i++) {
				final byte[] order = one.next();
				CPlayerCommandCodec.decode(order, onOne[one.player]);
				CPlayerCommandCodec.decode(order, onOther[one.player]);
				if ((i % ORDERS_PER_STEP) != 0) {
					continue;
				}
				one.game.update();
				other.game.update();
				if ((i % 500) == 0) {
					sound(one);
					assertEquals(SimulationChecksum.compute(one.game), SimulationChecksum.compute(other.game),
							"game " + seed + ", step " + one.game.getGameTurnTick());
				}
				one.refill(other);
			}
		}
	}

	private static void steps(final RandomOrdersGame game, final int count) {
		for (int i = 0; i < count; i++) {
			game.game.update();
		}
	}

	private static CUnit walker(final RandomOrdersGame game) {
		for (final CUnit unit : game.game.getUnits()) {
			if ((unit.getTypeId().toString().charAt(0) == 'y') && (unit.getFirstAbilityOfType(CAbilityMove.class) != null)) {
				return unit;
			}
		}
		throw new IllegalStateException();
	}

	private static void walk(final RandomOrdersGame game, final CUnit unit) {
		final int move = unit.getFirstAbilityOfType(CAbilityMove.class).getHandleId();
		executor(game, unit).issuePointOrder(unit.getHandleId(), move, OrderIds.move,
				unit.getX() > 2000 ? 300 : 3800, unit.getY(), false);
		steps(game, 2);
	}

	private static CPlayerUnitOrderExecutor executor(final RandomOrdersGame game, final CUnit unit) {
		return new CPlayerUnitOrderExecutor(game.game, unit.getPlayerIndex());
	}

	@Test
	void aStopOrHoldPositionGivenWithTheQueueKeyComesAfterTheWalk() throws Exception {
		for (final int order : new int[] { OrderIds.stop, OrderIds.holdposition }) {
			final RandomOrdersGame game = new RandomOrdersGame(1);
			final CUnit unit = walker(game);
			walk(game, unit);
			final float x = unit.getX();
			executor(game, unit).issueImmediateOrder(unit.getHandleId(), 0, order, true);
			steps(game, 20);
			assertTrue(Math.abs(unit.getX() - x) > 50, "still on its way");
		}
	}

	@Test
	void stopsWithTheQueueKeyDoNotPileUpForEver() throws Exception {
		final RandomOrdersGame game = new RandomOrdersGame(1);
		final CUnit unit = walker(game);
		walk(game, unit);
		for (int i = 0; i < 5000; i++) {
			executor(game, unit).issueImmediateOrder(unit.getHandleId(), 0, OrderIds.stop, true);
		}
		assertEquals(501, unit.getOrderQueue().size());
	}

	@Test
	void aPatrolPointOnSomethingGoneIsLeftOutAndTheirNumberEnds() throws Exception {
		final RandomOrdersGame game = new RandomOrdersGame(1);
		final CUnit unit = walker(game);
		final int move = unit.getFirstAbilityOfType(CAbilityMove.class).getHandleId();
		final CPlayerUnitOrderExecutor player = executor(game, unit);
		player.issuePointOrder(unit.getHandleId(), move, OrderIds.patrol, 2000, 2000, false);
		steps(game, 2);
		player.issueTargetOrder(unit.getHandleId(), move, OrderIds.patrol, 987654321, true);
		assertEquals(2, unit.getPatrolBehavior().getPointCount());
		for (int i = 0; i < 5000; i++) {
			player.issuePointOrder(unit.getHandleId(), move, OrderIds.patrol, 2000 + (i % 500), 2100, true);
		}
		assertEquals(501, unit.getPatrolBehavior().getPointCount());
	}

	@Test
	void aWalkToAPointNoMapHasEndsLikeAnyWalkOffTheMap() throws Exception {
		for (final float far : new float[] { 1e30f, Float.MAX_VALUE, -Float.MAX_VALUE, 1e9f, 1_000_000f }) {
			for (final float[] point : new float[][] { { far, far }, { far, 2000 }, { 2000, far } }) {
				final RandomOrdersGame game = new RandomOrdersGame(1);
				final CUnit unit = walker(game);
				final int move = unit.getFirstAbilityOfType(CAbilityMove.class).getHandleId();
				executor(game, unit).issuePointOrder(unit.getHandleId(), move, OrderIds.move, point[0], point[1], false);
				steps(game, 40);
				assertTrue((unit.getX() > 0) && (unit.getX() < 4096) && (unit.getY() > 0) && (unit.getY() < 4096));
			}
		}
	}

	@Test
	void aBuildingThatCannotAttackThePointGoesOnWithoutTheOrder() throws Exception {
		final RandomOrdersGame game = new RandomOrdersGame(1);
		CUnit tower = null;
		for (final CUnit unit : game.game.getUnits()) {
			if ((unit.getMoveBehavior() == null) && (unit.getFirstAbilityOfType(CAbilityAttack.class) != null)) {
				tower = unit;
				break;
			}
		}
		assertNotNull(tower);
		final int attack = tower.getFirstAbilityOfType(CAbilityAttack.class).getHandleId();
		for (final int order : new int[] { OrderIds.attack, OrderIds.attackground, OrderIds.smart }) {
			executor(game, tower).issuePointOrder(tower.getHandleId(), attack, order, 100, 100, false);
			executor(game, tower).issueTargetOrder(tower.getHandleId(), attack, order, walker(game).getHandleId(), false);
			steps(game, 3);
		}
	}

	@Test
	void aCargoAbilityOfAUnitThatHoldsNobodyDoesNothing() throws Exception {
		final RandomOrdersGame game = new RandomOrdersGame(1);
		for (final String code : new String[] { "Astd", "Adri" }) {
			final CUnit unit = game.casterOf(code);
			assertNull(unit.getCargoData(), code);
			for (final int order : new int[] { OrderIds.standdown, OrderIds.unloadallinstant }) {
				executor(game, unit).issueImmediateOrder(unit.getHandleId(), game.abilityOf(unit, code).getHandleId(),
						order, false);
			}
		}
		steps(game, 3);
	}

	@Test
	void aSpellForUnitsCastAtAnItemDoesNothingToIt() throws Exception {
		final RandomOrdersGame game = new RandomOrdersGame(1);
		for (final String[] spell : new String[][] { { "AOcl", "chainlightning" }, { "AHfa", "flamingarrowstarg" },
				{ "AHbn", "banish" }, { "AEsh", "shadowstrike" }, { "Aslo", "slow" } }) {
			final CUnit unit = game.casterOf(spell[0]);
			final CItem item = game.game.createItem(game.game.getItems().get(0).getTypeId(), unit.getX() + 60,
					unit.getY());
			executor(game, unit).issueTargetOrder(unit.getHandleId(), game.abilityOf(unit, spell[0]).getHandleId(),
					OrderIds.class.getDeclaredField(spell[1]).getInt(null), item.getHandleId(), false);
			steps(game, 60);
		}
	}

	@Test
	void devourMagicTakesABuffThatDoesNotKnowItsGiver() throws Exception {
		final RandomOrdersGame game = new RandomOrdersGame(1);
		final CUnit unit = game.casterOf("Advm");
		final CUnit slowed = walker(game);
		slowed.setPoint(unit.getX() + 100, unit.getY(), game.game.getWorldCollision(), game.game.getRegionManager());
		slowed.add(game.game, new CBuffSlow(game.game.getHandleIdAllocator().createId(), War3ID.fromString("BHds"),
				60f, 0.5f, 0.5f));
		assertNotNull(slowed.getFirstAbilityOfType(CBuffSlow.class));
		executor(game, unit).issuePointOrder(unit.getHandleId(), game.abilityOf(unit, "Advm").getHandleId(),
				OrderIds.devourmagic, slowed.getX(), slowed.getY(), false);
		steps(game, 60);
		assertNull(slowed.getFirstAbilityOfType(CBuffSlow.class));
	}
}
