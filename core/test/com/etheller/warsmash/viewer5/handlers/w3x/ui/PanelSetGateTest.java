package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PanelSetGateTest {
	private static final int A = 11;
	private static final int B = 22;
	private static final int C = 33;
	private static final float FRAME = 0.016f;

	private final PanelSetGate gate = new PanelSetGate();

	@BeforeEach
	void showA() {
		assertEquals(A, this.gate.update(A, A, A, A, FRAME));
	}

	@Test
	void theOldSetStaysUntilTheNewOneIsWhole() {
		assertEquals(A, this.gate.update(B, B, A, A, FRAME));
		assertFalse(this.gate.isShown(B));
		assertEquals(A, this.gate.update(B, A, B, B, FRAME));
		assertEquals(A, this.gate.update(B, B, B, A, FRAME));
		assertEquals(B, this.gate.update(B, B, B, B, FRAME));
		assertTrue(this.gate.isShown(B));
	}

	@Test
	void aSetNotWholeAfterTheLimitIsShownAsItIs() {
		float waited = 0;
		while ((waited + FRAME) <= PanelSetGate.HOLD_LIMIT) {
			waited += FRAME;
			assertEquals(A, this.gate.update(B, B, A, A, FRAME));
		}
		assertEquals(B, this.gate.update(B, B, A, A, FRAME));
	}

	@Test
	void noSelectionClearsAtOnce() {
		assertEquals(0, this.gate.update(0, A, A, A, FRAME));
	}

	@Test
	void quickSwitchingDoesNotHoldTheOldSetLonger() {
		assertEquals(A, this.gate.update(B, B, A, A, 0.06f));
		assertEquals(C, this.gate.update(C, C, A, A, 0.06f));
	}

	@Test
	void eachChangeHasItsOwnLimit() {
		assertEquals(A, this.gate.update(B, B, A, A, 0.09f));
		assertEquals(B, this.gate.update(B, B, B, B, FRAME));
		assertEquals(B, this.gate.update(C, C, B, B, 0.09f));
		// back to the unit still shown: nothing is held
		assertTrue(this.gate.isShown(B));
		this.gate.rest();
		assertEquals(B, this.gate.update(C, C, B, B, 0.09f));
	}
}
