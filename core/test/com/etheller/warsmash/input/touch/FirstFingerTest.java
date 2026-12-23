package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.FirstFinger.Pass;
import com.etheller.warsmash.input.touch.PointerEvent.Action;

/** Of several fingers on the launcher only the first one is seen, and it presses nothing once another has joined it. */
class FirstFingerTest {
	private final FirstFinger fingers = new FirstFinger();
	private final List<Pass> passed = new ArrayList<>();

	private void gesture(final Object... steps) {
		for (int i = 0; i < steps.length; i += 2) {
			this.passed.add(this.fingers.take((Action) steps[i], (Integer) steps[i + 1], i == 0));
		}
	}

	@Test
	void aSingleFingerIsPassedOnWhole() {
		gesture(Action.DOWN, 0, Action.MOVE, 0, Action.UP, 0);
		assertEquals(List.of(Pass.WHOLE, Pass.WHOLE, Pass.WHOLE), this.passed);
	}

	@Test
	void twoFingersPressNothingInWhateverOrderTheyLift() {
		gesture(Action.DOWN, 0, Action.DOWN, 1, Action.MOVE, 0, Action.UP, 0, Action.MOVE, 1, Action.UP, 1);
		assertEquals(List.of(Pass.WHOLE, Pass.NOTHING, Pass.FIRST, Pass.CANCEL, Pass.NOTHING, Pass.NOTHING), this.passed);
		this.passed.clear();
		gesture(Action.DOWN, 0, Action.DOWN, 1, Action.MOVE, 0, Action.UP, 1, Action.MOVE, 0, Action.UP, 0);
		assertEquals(List.of(Pass.WHOLE, Pass.NOTHING, Pass.FIRST, Pass.NOTHING, Pass.FIRST, Pass.CANCEL), this.passed);
	}

	@Test
	void aPalmFoundOutLaterEndsOnlyItsOwnPress() {
		gesture(Action.DOWN, 0, Action.DOWN, 1, Action.CANCEL, 1, Action.MOVE, 0, Action.UP, 0);
		assertEquals(List.of(Pass.WHOLE, Pass.NOTHING, Pass.NOTHING, Pass.FIRST, Pass.CANCEL), this.passed);
		this.passed.clear();
		gesture(Action.DOWN, 0, Action.CANCEL, 0, Action.MOVE, 1, Action.UP, 1);
		assertEquals(List.of(Pass.WHOLE, Pass.CANCEL, Pass.NOTHING, Pass.NOTHING), this.passed);
		this.passed.clear();
		gesture(Action.DOWN, 0, Action.UP, 0);
		assertEquals(List.of(Pass.WHOLE, Pass.WHOLE), this.passed);
	}
}
