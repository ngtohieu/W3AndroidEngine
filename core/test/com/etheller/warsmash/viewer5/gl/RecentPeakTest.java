package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.NoDrawing;

/** The buffers of the particles after a fight that had many more of them than the rest of the game. */
class RecentPeakTest {
	private static final int SMALL = 5000;
	private static final int BATTLE = 3_000_000;

	private static final class Buffers extends NoDrawing {
		private final Map<Integer, Integer> sizes = new TreeMap<>();
		private int names;
		private int bound;

		@Override
		public int glGenBuffer() {
			this.sizes.put(++this.names, 0);
			return this.names;
		}

		@Override
		public void glDeleteBuffer(final int buffer) {
			assertTrue(this.sizes.remove(buffer) != null, "deleted twice");
		}

		@Override
		public void glBindBuffer(final int target, final int buffer) {
			assertTrue(this.sizes.containsKey(buffer), "a buffer that is gone");
			this.bound = buffer;
		}

		@Override
		public void glBufferData(final int target, final int size, final Buffer data, final int usage) {
			this.sizes.put(this.bound, size);
		}

		@Override
		public void glBufferSubData(final int target, final int offset, final int size, final Buffer data) {
			assertTrue((offset + size) <= this.sizes.get(this.bound));
		}

		private int total() {
			return this.sizes.values().stream().mapToInt(Integer::intValue).sum();
		}
	}

	@Test
	void theParticlesOfABattleLongOverHoldNoMemory() {
		final Buffers gl = new Buffers();
		final StreamBuffer stream = new StreamBuffer(gl);
		final ByteBuffer data = ByteBuffer.allocateDirect(BATTLE);
		for (int frame = 0; frame < 100; frame++) {
			stream.write(data, BATTLE, frame);
			stream.write(data, SMALL, frame);
		}
		final int battle = gl.total();
		assertTrue(battle >= (3 * BATTLE));
		for (int frame = 100; frame < ((3 * RecentPeak.FRAMES) + 10); frame++) {
			stream.write(data, SMALL, frame);
			stream.write(data, SMALL, frame);
		}
		assertEquals(3 * 2 * SMALL, gl.total(), "of " + battle);
		stream.dispose();
		assertTrue(gl.sizes.isEmpty(), gl.sizes.toString());
	}

	@Test
	void aFightNowAndThenKeepsItsBuffers() {
		final Buffers gl = new Buffers();
		final StreamBuffer stream = new StreamBuffer(gl);
		final ByteBuffer data = ByteBuffer.allocateDirect(BATTLE);
		for (int frame = 0; frame < (5 * RecentPeak.FRAMES); frame++) {
			stream.write(data, (frame % RecentPeak.FRAMES) < 10 ? BATTLE : SMALL, frame);
		}
		assertTrue(gl.total() >= (3 * BATTLE));
		assertEquals(3 * 16, gl.names);
	}

	@Test
	void theSharedBufferGivesTheRoomOfABattleBack() {
		final ClientBuffer buffer = new ClientBuffer(new Buffers());
		buffer.reserve(BATTLE);
		final float[] battle = buffer.staging;
		buffer.frame();
		for (int frame = 1; frame < RecentPeak.FRAMES; frame++) {
			buffer.reserve(SMALL);
			assertSame(battle, buffer.staging);
			buffer.frame();
		}
		// the while the battle was in is over, and two after it
		for (int frame = 0; frame < (2 * RecentPeak.FRAMES); frame++) {
			buffer.reserve(SMALL);
			buffer.frame();
		}
		assertEquals((1 << 16) / 4, buffer.staging.length);
		assertEquals(1 << 16, buffer.byteView.capacity());
		buffer.reserve(BATTLE);
		assertEquals(BATTLE / 4, buffer.staging.length);
	}
}
