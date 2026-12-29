package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

public class Vp9PlaybackTest {
	/** What a phone's decoders list: profiles 0 and 2. */
	private static final List<Integer> PHONE = Arrays.asList(0x01, 0x04, 0x1000);

	@Test
	void theProfileIsReadFromTheFrameHeader() {
		assertEquals(0, Vp9Profile.of((byte) 0x82));
		assertEquals(1, Vp9Profile.of((byte) 0xA2));
		assertEquals(2, Vp9Profile.of((byte) 0x92));
		assertEquals(3, Vp9Profile.of((byte) 0xB1));
		assertEquals(-1, Vp9Profile.of((byte) 0x12));
	}

	@Test
	void onlyAProfileNoDecoderListsIsDecodedByTheLauncher() {
		assertTrue(Vp9Profile.needsOwnDecoder(3, PHONE));
		assertTrue(Vp9Profile.needsOwnDecoder(1, PHONE));
		assertFalse(Vp9Profile.needsOwnDecoder(2, PHONE));
		assertFalse(Vp9Profile.needsOwnDecoder(0, Collections.<Integer>emptyList()));
		assertFalse(Vp9Profile.needsOwnDecoder(3, Arrays.asList(0x2000)));
	}

	@Test
	void tenBitLimitedRangeSamplesBecomeFullRangeColours() {
		final int[] bt709 = YuvMatrix.factors(YuvMatrix.BT_709, false, 10);
		assertArrayEquals(new int[] { 0, 0, 0 }, rgb(bt709, 64, 512, 512));
		assertArrayEquals(new int[] { 255, 255, 255 }, rgb(bt709, 940, 512, 512));
		// pure red, green and blue as BT.709 writes them
		assertArrayEquals(new int[] { 255, 0, 0 }, rgb(bt709, 250, 409, 960));
		assertArrayEquals(new int[] { 0, 255, 0 }, rgb(bt709, 691, 167, 105));
		assertArrayEquals(new int[] { 0, 0, 255 }, rgb(bt709, 127, 960, 471));
	}

	@Test
	void theNamedMatrixAndRangeAreUsed() {
		assertArrayEquals(new int[] { 255, 0, 0 }, rgb(YuvMatrix.factors(YuvMatrix.BT_601, false, 8), 81, 90, 240));
		assertArrayEquals(new int[] { 255, 255, 255 },
				rgb(YuvMatrix.factors(YuvMatrix.BT_709, true, 8), 255, 128, 128));
	}

	/** The sum the native drawing does for a pixel, a step of rounding in the samples allowed for. */
	private static int[] rgb(final int[] k, final int y, final int u, final int v) {
		final int luma = (k[2] * (y - k[0])) + 32768;
		final int[] out = { (luma + (k[3] * (v - k[1]))) >> 16,
			(luma + (k[4] * (u - k[1])) + (k[5] * (v - k[1]))) >> 16, (luma + (k[6] * (u - k[1]))) >> 16 };
		for (int i = 0; i < 3; i++) {
			out[i] = out[i] <= 1 ? 0 : out[i] >= 254 ? 255 : out[i];
		}
		return out;
	}
}
