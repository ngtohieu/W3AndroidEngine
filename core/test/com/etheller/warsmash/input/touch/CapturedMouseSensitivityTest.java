package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CapturedMouseSensitivityTest {
	@Test
	void stepsAreParsedAndClamped() {
		assertEquals(1, CapturedMouse.parseSensitivityStep("1"));
		assertEquals(5, CapturedMouse.parseSensitivityStep(" 5 "));
		assertEquals(10, CapturedMouse.parseSensitivityStep("11"));
		assertEquals(1, CapturedMouse.parseSensitivityStep("0"));
	}

	@Test
	void missingOrBrokenValueKeepsTheDefault() {
		assertEquals(CapturedMouse.DEFAULT_SENSITIVITY_STEP, CapturedMouse.parseSensitivityStep(null));
		assertEquals(CapturedMouse.DEFAULT_SENSITIVITY_STEP, CapturedMouse.parseSensitivityStep(""));
		assertEquals(CapturedMouse.DEFAULT_SENSITIVITY_STEP, CapturedMouse.parseSensitivityStep("fast"));
	}

	@Test
	void theThirdStepFollowsTheMouseAndEachOneAfterItIsFaster() {
		assertEquals(1f, CapturedMouse.sensitivityFactor(CapturedMouse.DEFAULT_SENSITIVITY_STEP));
		assertEquals(4f, CapturedMouse.sensitivityFactor(5));
		assertEquals(16f, CapturedMouse.sensitivityFactor(CapturedMouse.SENSITIVITY_STEPS));
		for (int step = 2; step <= CapturedMouse.SENSITIVITY_STEPS; step++) {
			assertTrue(CapturedMouse.sensitivityFactor(step) > CapturedMouse.sensitivityFactor(step - 1));
		}
	}
}
