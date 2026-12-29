package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgTargetCheckReceiver;

class ClosedGameForgetsTargetsTest {
	/** The unit has its game behind it, which would stay through the menu and while the next map loads. */
	@Test
	void theUnitUnderTheCursorOfTheLastOrderGoesWithItsGame() {
		ExternStringMsgTargetCheckReceiver.<CUnit>getInstance().targetOk(TestObjects.allocate(CUnit.class));
		War3MapViewer.releaseSharedScratch();
		assertNull(ExternStringMsgTargetCheckReceiver.getInstance().getTarget());
	}
}
