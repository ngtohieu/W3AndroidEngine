package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorRepair;

/** Games saved during a repair, also by a version whose repairs had no cast point. */
class SavedRepairTest {
	@Test
	void aSaveInTheCastPointKeepsWaiting() throws Exception {
		final CBehaviorRepair saved = new CBehaviorRepair(null, null);
		TestObjects.set(saved, "waitsForWork", true);
		TestObjects.set(saved, "castPointStarted", true);
		final Object loaded = InPlaceOldSave.of(saved, "repair").loadInto(new CBehaviorRepair(null, null), "repair");
		assertEquals(true, TestObjects.get(loaded, "waitsForWork"));
		assertEquals(true, TestObjects.get(loaded, "castPointStarted"));
	}

	@Test
	void theRepairOfAnOlderSaveGoesOnWithoutAWait() throws Exception {
		for (final AbstractCBehaviorRepair[] pair : new AbstractCBehaviorRepair[][] {
				{ new CBehaviorRepair(null, null), new CBehaviorRepair(null, null) },
				{ new CBehaviorHumanRepair(null, null), new CBehaviorHumanRepair(null, null) } }) {
			TestObjects.set(pair[0], "totalGoldCharged", 2.5f);
			final Object loaded = InPlaceOldSave.of(pair[0], "repair")
					.without(pair[0].getClass(), "waitsForWork", "castPointStarted", "castPoint")
					.loadInto(pair[1], "repair");
			assertEquals(false, TestObjects.get(loaded, "waitsForWork"));
			assertNull(TestObjects.get(loaded, "castPoint"));
			assertEquals(2.5f, TestObjects.get(loaded, "totalGoldCharged"));
			assertTrue(((AbstractCBehaviorRepair) loaded).interruptable());
		}
	}

	@Test
	void theConstructionOfAnOlderSaveIsGivenItsSpeedInTheNextStep() throws Exception {
		final Class<?> type = Class
				.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitProductionState");
		final Object saved = TestObjects.allocate(type);
		TestObjects.set(saved, "constructing", true);
		TestObjects.set(saved, "constructionProgress", 12.5f);
		TestObjects.set(saved, "progressLeft", -1f);
		TestObjects.set(saved, "endWaitsForWork", true);
		final Object loaded = InPlaceOldSave.of(saved, "production").without(type, "progressLeft", "endWaitsForWork")
				.loadInto(TestObjects.allocate(type), "production");
		assertEquals(true, TestObjects.get(loaded, "constructing"));
		assertEquals(12.5f, TestObjects.get(loaded, "constructionProgress"));
		assertEquals(0f, TestObjects.get(loaded, "progressLeft"));
		assertEquals(false, TestObjects.get(loaded, "endWaitsForWork"));
	}
}
