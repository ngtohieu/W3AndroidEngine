package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.ClosingStream;

class MeleeUIMinimapFileTest {
	@Test
	void aDamagedMinimapPictureIsLeftOutAndItsFileClosed() {
		for (final byte[] damaged : new byte[][] { new byte[0], new byte[5], new byte[40] }) {
			final ClosingStream stream = ClosingStream.of(damaged);
			assertNull(MeleeUIMinimapPanel.mapPicture(stream.everyFile()));
			assertTrue(stream.closed);
		}
	}
}
