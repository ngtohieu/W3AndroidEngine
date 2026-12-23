package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WorkerSite.Worker;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/** When a worker starts to repair or to help build: one cast point after it stands before its target. */
class RepairStartTest {
	private static final double STEP = WorkerSite.STEP + 1e-4;
	private static final float PEON = 0.3f;

	private static WorkerSite damaged() {
		final WorkerSite site = new WorkerSite(500, 60, 100, 50);
		site.building.setLife(site.game, 100);
		return site;
	}

	/** The time from now to the step that raises the life. */
	private static double secondsToFirstLife(final WorkerSite site) {
		final double start = site.now();
		final float life = site.building.getLife();
		while (site.building.getLife() == life) {
			site.step();
			assertTrue((site.now() - start) < 10, "the life never rises");
		}
		return site.now() - WorkerSite.STEP - start;
	}

	@Test
	void theLifeOfADamagedBuildingRisesOneCastPointAfterTheOrder() {
		for (final boolean human : new boolean[] { false, true }) {
			final WorkerSite site = damaged();
			site.steps(2);
			(human ? site.human(PEON) : site.other(PEON)).repair(site.building);
			assertEquals(0.3, secondsToFirstLife(site), STEP);
		}
	}

	@Test
	void theFirstGoldAndLumberAreNotPaidBeforeTheCastPoint() {
		final WorkerSite site = damaged();
		site.steps(2);
		site.other(PEON).repair(site.building);
		site.steps(5);
		assertEquals(0, site.goldPaid());
		assertEquals(0, site.lumberPaid());
		site.steps(2);
		assertEquals(1, site.goldPaid());
		assertEquals(1, site.lumberPaid());
	}

	@Test
	void aWorkerWithoutACastPointStartsAtOnce() {
		final WorkerSite site = damaged();
		site.other(0f).repair(site.building);
		assertEquals(0, secondsToFirstLife(site), STEP);
	}

	@Test
	void aHelperCountsAsOneOnlyOnceItWorks() {
		final WorkerSite site = new WorkerSite(500, 60, 100, 50);
		site.startConstruction();
		final Worker main = site.human(PEON);
		main.buildOwn(site.building);
		site.step();
		assertEquals(STEP, site.building.getConstructionProgress(), 2e-4, "it builds from the first step");
		final Worker helper = site.human(PEON);
		helper.repair(site.building);
		site.steps(5);
		assertEquals(0, site.building.getPowerWorkers());
		assertEquals(0, site.goldPaid());
		site.steps(3);
		assertEquals(1, site.building.getPowerWorkers());
		assertEquals(1, site.goldPaid());
		assertSame(main, site.building.getWorker());
		helper.stop();
		assertEquals(0, site.building.getPowerWorkers());
	}

	@Test
	void aWorkerCalledAwayDuringTheCastPointHasNotWorked() {
		final WorkerSite site = new WorkerSite(500, 60, 100, 50);
		site.startConstruction();
		site.human(PEON).buildOwn(site.building);
		final Worker helper = site.human(PEON);
		helper.repair(site.building);
		site.steps(3);
		helper.stop();
		site.steps(20);
		assertEquals(0, site.building.getPowerWorkers());
		assertEquals(0, site.goldPaid());
	}

	@Test
	void helpersGoOnPayingWhenTheFirstBuilderIsSentAway() {
		final WorkerSite site = new WorkerSite(500, 60, 1000, 500);
		site.startConstruction();
		final Worker main = site.human(PEON);
		main.buildOwn(site.building);
		final Worker first = site.human(PEON);
		final Worker second = site.human(PEON);
		first.repair(site.building);
		second.repair(site.building);
		site.seconds(5);
		int gold = site.goldPaid();
		int lumber = site.lumberPaid();
		site.seconds(10);
		final int goldWithBuilder = site.goldPaid() - gold;
		final int lumberWithBuilder = site.lumberPaid() - lumber;
		assertTrue((goldWithBuilder > 50) && (lumberWithBuilder > 25));
		main.stop();
		assertNull(site.building.getWorker());
		gold = site.goldPaid();
		lumber = site.lumberPaid();
		site.seconds(10);
		assertEquals(goldWithBuilder, site.goldPaid() - gold, 2);
		assertEquals(lumberWithBuilder, site.lumberPaid() - lumber, 2);
		assertTrue(first.isBusy() && second.isBusy());
		// one who comes now takes the building over and pays nothing
		main.repair(site.building);
		first.stop();
		second.stop();
		final int paid = site.goldPaid();
		site.seconds(5);
		assertSame(main, site.building.getWorker());
		assertEquals(paid, site.goldPaid());
	}

	@Test
	void aNewcomerAtAnAbandonedBuildingTakesItOverAfterItsCastPoint() {
		final WorkerSite site = new WorkerSite(500, 60, 100, 50);
		site.startConstruction();
		final Worker worker = site.human(PEON);
		worker.repair(site.building);
		site.steps(5);
		assertNull(site.building.getWorker());
		site.steps(3);
		assertSame(worker, site.building.getWorker());
		assertEquals(0, site.goldPaid());
	}

	@Test
	void theSameOrderAgainWaitsAgainAndCountsTheHelperOnce() {
		final WorkerSite site = new WorkerSite(500, 60, 100, 50);
		site.startConstruction();
		site.human(PEON).buildOwn(site.building);
		final Worker helper = site.human(PEON);
		helper.repair(site.building);
		site.steps(10);
		assertEquals(1, site.building.getPowerWorkers());
		helper.repair(site.building);
		assertEquals(0, site.building.getPowerWorkers());
		site.steps(10);
		assertEquals(1, site.building.getPowerWorkers());
	}

	private static int stepsToSecondGold(final boolean human) {
		final WorkerSite site = damaged();
		(human ? site.human(PEON) : site.other(PEON)).repair(site.building);
		int steps = 0;
		while (site.goldPaid() < 2) {
			site.step();
			assertTrue(++steps < 1000);
		}
		return steps;
	}

	@Test
	void aTargetHealedDuringTheWorkEndsItWithoutAPayment() {
		for (final boolean human : new boolean[] { false, true }) {
			final WorkerSite site = damaged();
			final Worker worker = human ? site.human(PEON) : site.other(PEON);
			worker.repair(site.building);
			site.steps(stepsToSecondGold(human) - 1);
			assertEquals(1, site.goldPaid());
			site.building.setLife(site.game, 500);
			site.steps(200);
			assertFalse(worker.isBusy());
			assertEquals(1, site.goldPaid());
			assertEquals(1, site.lumberPaid());
		}
	}

	@Test
	void aTargetHealedDuringTheCastPointIsNotPaidFor() {
		for (final boolean human : new boolean[] { false, true }) {
			final WorkerSite site = damaged();
			final Worker worker = human ? site.human(PEON) : site.other(PEON);
			worker.repair(site.building);
			site.steps(3);
			site.building.setLife(site.game, 500);
			site.steps(10);
			assertFalse(worker.isBusy());
			assertEquals(0, site.goldPaid());
			assertEquals(0, site.lumberPaid());
		}
	}

	@Test
	void anOrderOnAnUndamagedBuildingIsRefused() {
		for (final boolean human : new boolean[] { false, true }) {
			final WorkerSite site = damaged();
			final Worker worker = human ? site.human(PEON) : site.other(PEON);
			assertTrue(accepts(site, worker));
			site.building.setLife(site.game, 500);
			assertFalse(accepts(site, worker));
		}
	}

	private static boolean accepts(final WorkerSite site, final Worker worker) {
		final BooleanAbilityTargetCheckReceiver<CWidget> receiver = new BooleanAbilityTargetCheckReceiver<>();
		worker.ability.checkCanTarget(site.game, worker, 0, worker.ability.getBaseOrderId(), false, site.building,
				receiver);
		return receiver.isTargetable();
	}

	/** 35 gold and 17.5 lumber in 90 s: one every 2.571 s and one every 5.143 s. */
	@Test
	void goldAndLumberArePaidAtTheirOwnTimesFromTheStartOfTheWork() {
		for (final boolean human : new boolean[] { false, true }) {
			final WorkerSite site = new WorkerSite(500, 60, 100, 50);
			site.building.setLife(site.game, 1);
			(human ? site.human(PEON) : site.other(PEON)).repair(site.building);
			final double start = 0.3;
			while (site.goldPaid() < 30) {
				final int gold = site.goldPaid();
				final int lumber = site.lumberPaid();
				final double time = site.now();
				site.step();
				if (site.goldPaid() > gold) {
					assertEquals(start + (gold * 90 / 35.0), time, STEP);
				}
				if (site.lumberPaid() > lumber) {
					assertEquals(start + (lumber * 90 / 17.5), time, STEP);
				}
			}
			assertEquals(15, site.lumberPaid());
		}
	}

	@Test
	void aWholeRepairCostsItsWholePrice() {
		final WorkerSite site = new WorkerSite(500, 60, 100, 200);
		site.building.setLife(site.game, 1);
		final Worker worker = site.other(PEON);
		worker.repair(site.building);
		site.seconds(100);
		assertFalse(worker.isBusy());
		assertEquals(500f, site.building.getLife());
		assertEquals(35, site.goldPaid());
		assertEquals(70, site.lumberPaid());
	}

	@Test
	void workThatCostsLumberDoesNotStartWithoutAny() {
		final WorkerSite site = damaged();
		site.setResources(1000, 0);
		final Worker worker = site.other(PEON);
		worker.repair(site.building);
		site.steps(10);
		assertFalse(worker.isBusy());
		assertEquals(0, site.goldPaid());
		assertEquals(100f, site.building.getLife());
	}

	@Test
	void aPaymentOfGoldEndsTheWorkOfAPlayerWithoutLumber() {
		final WorkerSite site = damaged();
		final Worker worker = site.other(PEON);
		worker.repair(site.building);
		site.steps(10);
		site.setResources(1000, 0);
		site.seconds(2);
		assertTrue(worker.isBusy());
		site.seconds(1);
		assertFalse(worker.isBusy());
		assertEquals(0, site.goldPaid());
	}

	@Test
	void aRepairWithoutALumberPriceNeedsNoLumber() {
		final WorkerSite site = new WorkerSite(500, 60, 100, 0);
		site.building.setLife(site.game, 100);
		site.setResources(1000, 0);
		final Worker worker = site.other(PEON);
		worker.repair(site.building);
		site.steps(100);
		assertTrue(worker.isBusy());
		assertEquals(2, site.goldPaid());
	}

	@Test
	void aTargetGoneDuringTheCastPointIsNotRepaired() {
		final WorkerSite site = damaged();
		final Worker worker = site.other(PEON);
		worker.repair(site.building);
		site.steps(3);
		worker.beside = false;
		site.steps(5);
		assertFalse(worker.isBusy());
		assertEquals(0, site.goldPaid());
	}
}
