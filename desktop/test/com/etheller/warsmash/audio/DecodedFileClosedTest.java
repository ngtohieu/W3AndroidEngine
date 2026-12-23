package com.etheller.warsmash.audio;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.GdxRuntimeException;

/** The decoders close the file they are given also when it does not decode. */
class DecodedFileClosedTest {
	private static void closes(final Function<InputStream, OggPcm> decoder) {
		// a FLAC stream under the decoder's name, cut after its first bytes
		final boolean[] closed = new boolean[1];
		final InputStream file = new ByteArrayInputStream(new byte[] { 'f', 'L', 'a', 'C', 0, 0, 0, 1 }) {
			@Override
			public void close() {
				closed[0] = true;
			}
		};
		assertThrows(GdxRuntimeException.class, () -> decoder.apply(file));
		assertTrue(closed[0]);
	}

	@Test
	void ofAnMp3() {
		closes(Mp3::decode);
	}

	@Test
	void ofAnOgg() {
		closes(Ogg::decode);
	}
}
