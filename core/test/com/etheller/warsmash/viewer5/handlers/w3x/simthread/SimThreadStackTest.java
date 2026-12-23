package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The threads that play the game have room for calls nested deeper than the stack of an ordinary thread allows. */
class SimThreadStackTest {
	/** Several times what fits into 1 MB, compiled or not. */
	private static final int CALLS = 100000;

	@AfterEach
	void forgetTheThread() {
		SimThreadGuard.reset();
	}

	private static int nest(final int calls) {
		return calls == 0 ? 0 : 1 + nest(calls - 1);
	}

	private static void assertDeep(final SimThreadRunner thread) {
		final int[] reached = new int[1];
		try {
			thread.run(() -> reached[0] = nest(CALLS));
		}
		finally {
			thread.stop();
		}
		assertEquals(CALLS, reached[0]);
	}

	@Test
	void theThreadThatTakesTurnsWithTheRenderThreadHasTheStack() {
		assertDeep(new SerialSimThread());
	}

	@Test
	void theThreadOfItsOwnHasTheStack() {
		final SimThread thread = new SimThread(new SimThread.Stepper() {
			@Override
			public int step(final int pendingSteps) {
				return SimThread.BLOCKED;
			}

			@Override
			public void idle() {
			}
		});
		thread.start();
		assertDeep(thread);
	}
}
