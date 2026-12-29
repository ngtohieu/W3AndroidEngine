package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;

/** The games the tests play with frames leave no thread behind: the next test may play its game on another one. */
class ClosedGameForgetsThreadsTest {
	@ParameterizedTest
	@EnumSource(value = SimThreadMode.class, names = { "ON", "SERIAL" })
	void playedFrames(final SimThreadMode mode) throws Exception {
		new PlayedFrames(TestObjects.allocate(War3MapViewer.class), mode, null).close();
		assertNull(refusedOnAnotherThread());
	}

	@ParameterizedTest
	@EnumSource(value = SimThreadMode.class, names = { "ON", "SERIAL" })
	void skippingGame(final SimThreadMode mode) throws Exception {
		new SkippingGame(mode).close();
		assertNull(refusedOnAnotherThread());
	}

	private static Throwable refusedOnAnotherThread() throws InterruptedException {
		final AtomicReference<Throwable> refused = new AtomicReference<>();
		final Thread next = new Thread(() -> {
			SimThreadGuard.assertGl();
			SimThreadGuard.assertSim();
		}, "game");
		next.setUncaughtExceptionHandler((thread, thrown) -> refused.set(thrown));
		next.start();
		next.join();
		return refused.get();
	}
}
