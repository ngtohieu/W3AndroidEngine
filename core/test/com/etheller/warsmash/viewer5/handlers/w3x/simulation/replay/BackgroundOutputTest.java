package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** What fails in the thread that writes a replay ends the recording and is never taken for a whole file. */
class BackgroundOutputTest {
	@Test
	void anErrorWhileWritingIsAFailure() throws Exception {
		final BackgroundOutput output = new BackgroundOutput(bytes -> {
			throw new OutOfMemoryError("test");
		}, () -> {
		});
		output.write(new byte[1]);
		assertFalse(output.finished(10_000));
		assertThrows(IOException.class, () -> output.write(new byte[1]));
	}

	@Test
	void anErrorWhileClosingIsAFailure() {
		final BackgroundOutput output = new BackgroundOutput(bytes -> {
		}, () -> {
			throw new OutOfMemoryError("test");
		});
		output.close();
		assertFalse(output.finished(10_000));
	}

	@Test
	void whatWasWrittenAndClosedIsFinished() throws Exception {
		final BackgroundOutput output = new BackgroundOutput(bytes -> {
		}, () -> {
		});
		output.write(new byte[1]);
		output.close();
		assertTrue(output.finished(10_000));
	}
}
