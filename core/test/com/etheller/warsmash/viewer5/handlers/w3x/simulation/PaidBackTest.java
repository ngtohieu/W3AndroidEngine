package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/**
 * Measured on 1.29: what comes back, when and to whom, once a script ends or gives away a worker on its way to a site or a
 * building with something in its queue.
 */
class PaidBackTest extends BuildingTestWorld {
	private static final int OTHER = OWNER + 1;

	private int unit;
	private String at;
	private Consumer<CUnit> script;

	@Override
	void onEvent(final String name, final CUnit changed) {
		if (name.equals(this.at)) {
			this.at = null;
			this.script.accept(changed);
		}
	}

	/** Spent by the first player, his food used, and spent by the second one, his food used. */
	private String spent() {
		final StringBuilder all = new StringBuilder();
		for (int i = OWNER; i <= OTHER; i++) {
			all.append(i == OWNER ? "" : " ").append(MONEY - player(i).getGold()).append('/').append(MONEY - player(i).getLumber())
					.append('/').append(player(i).getFoodUsed());
		}
		return all.toString();
	}

	private CUnit walker() throws IOException {
		newGame();
		final CUnit worker = unit(Race.HUMAN.worker, OWNER, SITE_X - 1500, SITE_Y);
		this.unit = worker.getHandleId();
		assertTrue(worker.order(this.game, LODGE.getValue(), new AbilityPointTarget(SITE_X, SITE_Y)));
		run(SECOND);
		assertEquals("200/100/1 0/0/0", spent());
		return worker;
	}

	private CUnit hall(final War3ID... orders) throws IOException {
		newGame();
		final CUnit hall = unit(HALL, OWNER, SITE_X, SITE_Y);
		this.unit = hall.getHandleId();
		run(1);
		for (final War3ID order : orders) {
			assertTrue(hall.order(this.game, order.getValue(), null));
		}
		run(SECOND);
		return hall;
	}

	private int count(final War3ID type) {
		int count = 0;
		for (final CUnit unit : allUnits()) {
			count += unit.getTypeId().equals(type) && !isGone(unit) ? 1 : 0;
		}
		return count;
	}

	private void assertLater(final String expected) {
		for (int second = 0; second < 25; second++) {
			run(SECOND);
			assertEquals(expected, spent(), "second " + second);
			assertEquals("", accounts(), "second " + second);
		}
	}

	@Test
	void aRemovedWorkerPaysBackAtOnceAndItsOwnFoodALittleLater() throws IOException {
		final CUnit worker = walker();
		script("RemoveUnit", handle(worker));
		assertEquals("0/0/1 0/0/0", spent());
		script("RemoveUnit", handle(worker));
		assertEquals("0/0/1 0/0/0", spent());
		run(1);
		assertEquals("0/0/0 0/0/0", spent());
		assertLater("0/0/0 0/0/0");
	}

	@Test
	void aWorkerRemovedAndKilledPaysBackOnce() throws IOException {
		for (final boolean removedFirst : new boolean[] { true, false }) {
			final CUnit worker = walker();
			if (removedFirst) {
				script("RemoveUnit", handle(worker));
				worker.kill(this.game);
			}
			else {
				worker.kill(this.game);
				script("RemoveUnit", handle(worker));
			}
			assertEquals("0/0/0 0/0/0", spent());
			assertLater("0/0/0 0/0/0");
		}
	}

	@Test
	void aDeadBuildingTakesNoMoreOrders() throws IOException {
		final CUnit hall = hall(FOOTMAN);
		hall.kill(this.game);
		final String before = spent();
		hall.queueTrainingUnit(this.game, FOOTMAN);
		assertEquals(before, spent());
		assertLater(before);
	}

	@Test
	void aKilledWorkerPaysBackAtOnce() throws IOException {
		walker().kill(this.game);
		assertEquals("0/0/0 0/0/0", spent());
		assertLater("0/0/0 0/0/0");
	}

	@Test
	void aWorkerGivenAwayPaysBackItsFormerOwner() throws IOException {
		for (final boolean stunned : new boolean[] { false, true }) {
			final CUnit worker = walker();
			if (stunned) {
				stun(worker);
				run(2);
			}
			worker.changeOwner(this.game, OTHER, true);
			assertEquals("0/0/0 0/0/1", spent(), "stunned " + stunned);
			if (!stunned) {
				assertEquals(0, worker.getCurrentOrder() == null ? 0 : worker.getCurrentOrder().getOrderId());
			}
			assertLater("0/0/0 0/0/1");
			assertEquals(0, count(LODGE));
		}
	}

	/** The building has begun: what it cost stays paid. */
	@Test
	void aWorkerThatGoesAtTheStartOfItsBuildingPaysNothingBack() throws IOException {
		for (final boolean removed : new boolean[] { true, false }) {
			walker();
			this.at = "construct_start";
			this.script = site -> {
				if (removed) {
					script("RemoveUnit", handle(at(this.unit)));
				}
				else {
					at(this.unit).changeOwner(this.game, OTHER, true);
				}
			};
			for (int i = 0; (i < (20 * SECOND)) && (this.at != null); i++) {
				run(1);
			}
			assertNull(this.at);
			run(1);
			assertEquals(1, count(LODGE));
			assertLater(removed ? "200/100/0 0/0/0" : "200/100/0 0/0/1");
		}
	}

	@Test
	void aRemovedBuildingPaysItsQueueBackWhenItIsGone() throws IOException {
		final CUnit hall = hall(FOOTMAN, KNIGHT, WISH);
		final String paid = spent();
		script("RemoveUnit", handle(hall));
		assertEquals(paid, spent());
		run(1);
		assertEquals("0/0/0 0/0/0", spent());
		assertLater("0/0/0 0/0/0");
		assertEquals(0, count(FOOTMAN));
	}

	@Test
	void aBuildingRemovedAndKilledOrGivenAwayPaysBackOnce() throws IOException {
		for (final boolean killed : new boolean[] { true, false }) {
			final CUnit hall = hall(FOOTMAN, KNIGHT, WISH);
			script("RemoveUnit", handle(hall));
			if (killed) {
				hall.kill(this.game);
			}
			else {
				hall.changeOwner(this.game, OTHER, true);
			}
			assertEquals("0/0/0 0/0/0", spent());
			assertLater("0/0/0 0/0/0");
		}
	}

	/** Its next item does not begin any more, and tells no script that it did. */
	@Test
	void aBuildingRemovedWhenItsUnitComesOutPaysBackTheRest() throws IOException {
		final CUnit hall = hall(FOOTMAN, KNIGHT);
		final int food = this.types.get(FOOTMAN).getFoodUsed();
		this.at = "train_finish";
		this.script = made -> script("RemoveUnit", handle(hall));
		run(UNIT_TIME * SECOND);
		assertNull(this.at);
		assertEquals(1, count(FOOTMAN));
		assertEquals(1, this.told.stream().filter(line -> line.startsWith("train_start")).count(), this.told + "");
		assertLater(UNIT_COST + "/" + (UNIT_COST / 2) + "/" + food + " 0/0/0");
	}

	@Test
	void aKilledBuildingPaysItsQueueBackAtOnce() throws IOException {
		hall(FOOTMAN, KNIGHT, WISH).kill(this.game);
		assertEquals("0/0/0 0/0/0", spent());
		assertLater("0/0/0 0/0/0");
	}

	@Test
	void aBuildingGivenAwayPaysItsQueueBackToItsFormerOwner() throws IOException {
		final CUnit hall = hall(FOOTMAN, KNIGHT, WISH);
		hall.changeOwner(this.game, OTHER, true);
		assertEquals("0/0/0 0/0/0", spent());
		assertFalse(isQueued(hall, 0));
		assertLater("0/0/0 0/0/0");
		assertEquals(0, count(FOOTMAN));
		assertTrue(hall.order(this.game, FOOTMAN.getValue(), null));
		run((UNIT_TIME + 1) * SECOND);
		assertEquals(1, count(FOOTMAN));
	}

	@Test
	void aUnitInTrainingIsFinishedWhenNoMoreAreAllowed() throws IOException {
		hall(FOOTMAN);
		final String paid = spent();
		player(OWNER).setTechtreeMaxAllowedByScript(this.game, FOOTMAN, 0);
		this.game.flushRequirementUpdates();
		assertEquals(paid, spent());
		assertLater(paid);
		assertEquals(1, count(FOOTMAN));
	}
}
