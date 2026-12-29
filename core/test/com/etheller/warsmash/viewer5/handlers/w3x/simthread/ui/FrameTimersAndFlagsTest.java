package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** What a frame carries of the timer windows and of the flags of the active unit survives the copy to the reader. */
class FrameTimersAndFlagsTest {
	@Test
	void aTimerWindowIsFoundByItsHandleAfterTheCopy() {
		final PlayerPanelState written = new PlayerPanelState();
		for (int i = 0; i < 20; i++) {
			written.addTimer(100 + i, i == 3 ? -1 : 600 - i);
		}
		final PlayerPanelState read = new PlayerPanelState();
		read.copyFrom(written);
		assertEquals(20, read.timerCount);
		assertEquals(590, read.timerSecondsOf(110));
		assertEquals(-1, read.timerSecondsOf(103));
		assertEquals(-1, read.timerSecondsOf(999));
		written.clear();
		assertEquals(0, written.timerCount);
	}

	private static FlagsModel flags(final float x, final float y) {
		final FlagsModel flags = new FlagsModel();
		flags.unit = 7;
		flags.setRally(new AbilityPointTarget(x, y), 3);
		flags.addFlag(new AbilityPointTarget(1, 2));
		flags.addFlag(null);
		flags.seal();
		return flags;
	}

	@Test
	void theFlagsCopyKeepsWhatWasWrittenAndTheSignatureFollowsIt() {
		final FlagsModel written = flags(10, 20);
		final FlagsModel read = new FlagsModel();
		read.copyFrom(written);
		assertEquals(FlagsModel.KIND_POINT, read.rallyKind);
		assertEquals(10f, read.rallyX);
		assertEquals(2, read.count);
		assertEquals(FlagsModel.KIND_POINT, read.kind[0]);
		assertEquals(FlagsModel.NONE, read.kind[1]);
		assertEquals(written.signature, read.signature);
		assertEquals(written.signature, flags(10, 20).signature);
		assertNotEquals(written.signature, flags(11, 20).signature);
	}

	@Test
	void theFlagOnAFelledTreeStandsOnTheGround() {
		final CDestructable tree = TestObjects.allocate(CDestructable.class);
		TestObjects.set(tree, "life", 50f);
		final FlagsModel flags = new FlagsModel();
		flags.setRally(tree, 0);
		assertEquals(FlagsModel.KIND_DESTRUCTABLE, flags.rallyKind);
		TestObjects.set(tree, "life", 0f);
		flags.setRally(tree, 0);
		assertEquals(FlagsModel.KIND_POINT, flags.rallyKind);
	}

	@Test
	void aClearedModelHasNoFlags() {
		final FlagsModel flags = flags(1, 1);
		flags.clear();
		assertEquals(0, flags.count);
		assertEquals(FlagsModel.NONE, flags.rallyKind);
		assertEquals(0, flags.unit);
	}
}
