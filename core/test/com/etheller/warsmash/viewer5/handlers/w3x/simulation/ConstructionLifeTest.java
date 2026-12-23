package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/** The life of a building of 500 life and 35 s while it is built: a tenth at the start, the rest evenly. */
class ConstructionLifeTest {
	/** What a step adds. */
	private static final float STEP = 500 * 0.9f * WorkerSite.STEP / 35;

	private static WorkerSite started(final boolean byWorker) {
		final WorkerSite site = new WorkerSite(500, 35, 80, 20);
		site.buildingUpdates = true;
		site.startConstruction();
		if (byWorker) {
			site.human(0.3f).buildOwn(site.building);
		}
		else {
			site.building.setConstructingPaused(false);
		}
		return site;
	}

	private static void finish(final WorkerSite site) {
		for (int i = 0; (i < 800) && site.building.isConstructing(); i++) {
			site.step();
		}
		assertFalse(site.building.isConstructing());
	}

	@Test
	void theLifeRisesEvenlyFromATenth() {
		for (final boolean byWorker : new boolean[] { false, true }) {
			final WorkerSite site = started(byWorker);
			assertEquals(50f, site.building.getLife());
			site.seconds(10);
			assertEquals(178.6f, site.building.getLife(), 0.1f);
			site.seconds(10);
			assertEquals(307.1f, site.building.getLife(), 0.1f);
		}
	}

	@Test
	void theLifeLostToDamageStaysLost() {
		for (final boolean byWorker : new boolean[] { false, true }) {
			final WorkerSite site = started(byWorker);
			site.seconds(10);
			site.building.setLife(site.game, site.building.getLife() - 30);
			finish(site);
			assertEquals(470f, site.building.getLife(), STEP);
		}
	}

	@Test
	void theLifeRisesAsFastAsTheBuildingIsBuilt() {
		final WorkerSite site = started(true);
		site.human(0f).repair(site.building);
		site.step();
		final float life = site.building.getLife();
		site.seconds(10);
		assertEquals(life + (1.6f * 128.57f), site.building.getLife(), 0.2f);
	}

	@Test
	void theLifeStandsStillWhileNobodyBuilds() {
		final WorkerSite site = started(true);
		site.seconds(10);
		site.workers.get(0).stop();
		final float life = site.building.getLife();
		site.seconds(10);
		assertEquals(life, site.building.getLife());
	}
}
