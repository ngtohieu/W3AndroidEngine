package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ExitHoldTest {
	private final ExitHold hold = new ExitHold();
	private final List<String> left = new ArrayList<>();

	@Test
	void victoryAskedForDuringAFullScreenCinematicWaitsForItsEnd() {
		this.hold.leave(true, () -> this.left.add("credits"));
		assertEquals(0, this.left.size());
		this.hold.release();
		this.hold.release();
		assertEquals(1, this.left.size());
	}

	@Test
	void withoutACinematicTheMapIsLeftAtOnce() {
		this.hold.leave(false, () -> this.left.add("next"));
		assertEquals(1, this.left.size());
	}

	@Test
	void aMapTakenDownForgetsWhatItWaitedToDo() {
		this.hold.leave(true, () -> this.left.add("credits"));
		this.hold.drop();
		this.hold.release();
		assertEquals(0, this.left.size());
	}
}
