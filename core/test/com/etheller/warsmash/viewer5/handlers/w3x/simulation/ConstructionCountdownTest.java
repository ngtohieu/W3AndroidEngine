package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WorkerSite.Worker;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** A script that sets how far a construction is, measured on 1.29 with a building of 35 s and 500 life. */
class ConstructionCountdownTest {
	private static final double STEP = (2 * WorkerSite.STEP) + 1e-3;
	private static final float PEASANT = 0.3f;

	private final WorkerSite site = new WorkerSite(500, 35, 80, 20);
	private Worker builder;

	@BeforeEach
	void aBuildingIsStarted() {
		this.site.buildingUpdates = true;
		this.site.startConstruction();
		this.builder = this.site.human(PEASANT);
		this.builder.buildOwn(this.site.building);
	}

	private void setPercent(final int percent) {
		this.site.building.setConstructionPercent(this.site.game, percent);
	}

	private double secondsToTheEnd() {
		final double start = this.site.now();
		while (this.site.building.isConstructing()) {
			this.site.step();
			assertTrue((this.site.now() - start) < 200, "it is never finished");
		}
		return this.site.now() - start;
	}

	@Test
	void anUndisturbedBuildingTakesItsBuildTime() {
		assertEquals(35, secondsToTheEnd(), STEP);
		assertEquals(500f, this.site.building.getLife(), 0.1f);
	}

	@Test
	void aBuildingSetFarBackStopsBeforeItsEndAndStillGetsItsLife() {
		this.site.seconds(20);
		setPercent(10);
		assertEquals(100f, this.site.building.getLife(), 0.01f);
		this.site.seconds(15);
		final float before = this.site.building.getConstructionProgress();
		this.site.step();
		assertTrue(this.site.building.getConstructionProgress() > before);
		this.site.seconds(1.1);
		assertEquals(35 - 15.5, this.site.building.getConstructionProgress(), 0.01);
		this.site.seconds(100);
		assertEquals(35 - 15.5, this.site.building.getConstructionProgress(), 0.01);
		assertTrue(this.site.building.isConstructing());
		assertTrue(this.builder.isBusy());
		assertEquals(500f, this.site.building.getLife());
	}

	@Test
	void aSecondWorkerLetsAStoppedBuildingFinish() {
		this.site.seconds(20);
		setPercent(10);
		this.site.seconds(40);
		this.site.human(PEASANT).repair(this.site.building);
		assertEquals(PEASANT + (15.5 / 1.6), secondsToTheEnd(), STEP);
	}

	@Test
	void aBuilderThatLeavesAndComesBackLetsAStoppedBuildingFinish() {
		this.site.seconds(20);
		setPercent(10);
		this.site.seconds(40);
		this.builder.stop();
		this.site.seconds(1);
		this.builder.repair(this.site.building);
		assertEquals(PEASANT + 15.5, secondsToTheEnd(), STEP);
	}

	@Test
	void aBuildingSetForwardFinishesAfterTheRestOfItsTime() {
		this.site.seconds(2);
		setPercent(50);
		assertEquals(300f, this.site.building.getLife(), 0.01f);
		assertEquals(17.5, secondsToTheEnd(), STEP);
	}

	@Test
	void aBuildingSetToNinetyNinePercentFinishesAtOnceWithFullLife() {
		this.site.seconds(2);
		setPercent(99);
		assertEquals(0.35, secondsToTheEnd(), STEP);
		assertEquals(500f, this.site.building.getLife());
	}

	@Test
	void aBuildingSetToItsEndIsFinishedInTheNextStep() {
		this.site.seconds(2);
		setPercent(100);
		this.site.step();
		assertFalse(this.site.building.isConstructing());
		assertFalse(this.builder.isBusy());
	}

	@Test
	void aBuildingWithoutABuilderSetToItsEndWaitsForOne() {
		this.site.seconds(2);
		this.builder.stop();
		setPercent(100);
		this.site.seconds(10);
		assertTrue(this.site.building.isConstructing());
		this.builder.repair(this.site.building);
		assertEquals(PEASANT, secondsToTheEnd(), STEP);
	}

	@Test
	void aPercentageOutsideTheScaleIsTakenAsItsEnd() {
		this.site.seconds(2);
		setPercent(-20);
		assertEquals(0f, this.site.building.getConstructionProgress());
		assertEquals(50f, this.site.building.getLife(), 0.01f);
		setPercent(250);
		assertEquals(35f, this.site.building.getConstructionProgress());
		assertEquals(500f, this.site.building.getLife());
	}

	/** A building of a race whose buildings build themselves. */
	private void letItBuildItself() {
		this.builder.stop();
		this.site.building.setConstructingPaused(false);
		this.site.building.setConstructing(true);
	}

	@Test
	void aStoppedBuildingThatBuildsItselfFinishesAfterAPause() {
		letItBuildItself();
		this.site.seconds(20);
		setPercent(10);
		this.site.seconds(40);
		assertEquals(35 - 15.5, this.site.building.getConstructionProgress(), 0.01);
		this.site.building.setPaused(true, this.site.game);
		this.site.seconds(1);
		this.site.building.setPaused(false, this.site.game);
		assertEquals(15.5, secondsToTheEnd(), STEP);
	}

	@Test
	void anUpgradeSetFarBackStopsTooAndKeepsTheLife() {
		letItBuildItself();
		this.site.building.production.upgradeIdType = War3ID.fromString("hkee");
		this.site.building.setLife(this.site.game, 400);
		this.site.seconds(20);
		setPercent(10);
		assertEquals(400f, this.site.building.getLife());
		this.site.seconds(60);
		assertTrue(this.site.building.isUpgrading());
		assertEquals(35 - 15.5, this.site.building.getConstructionProgress(), 0.01);
		assertEquals(400f, this.site.building.getLife());
	}

	@Test
	void aBlockedBuildingSetToItsEndWaitsForItsWorkToGoOn() {
		letItBuildItself();
		final StateModBuff block = new StateModBuff(StateModBuffType.BLOCK_CONSTRUCTION, 1);
		this.site.building.addStateModBuff(block);
		this.site.building.computeUnitState(this.site.game, StateModBuffType.BLOCK_CONSTRUCTION);
		setPercent(100);
		this.site.seconds(3);
		assertTrue(this.site.building.isConstructing());
		this.site.building.removeStateModBuff(block);
		this.site.building.computeUnitState(this.site.game, StateModBuffType.BLOCK_CONSTRUCTION);
		assertEquals(0, secondsToTheEnd(), STEP);
	}
}
