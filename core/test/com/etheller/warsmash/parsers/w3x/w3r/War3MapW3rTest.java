package com.etheller.warsmash.parsers.w3x.w3r;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.google.common.io.LittleEndianDataInputStream;

/** A region file whose count a map protector overwrote keeps the regions that are there and names the problem. */
class War3MapW3rTest {
	private static LittleEndianDataInputStream stream(final int count, final int regions) {
		final ByteBuffer buffer = ByteBuffer.allocate(8 + (regions * 33)).order(ByteOrder.LITTLE_ENDIAN);
		buffer.putInt(5).putInt(count);
		for (int i = 0; i < regions; i++) {
			buffer.putFloat(-64).putFloat(-64).putFloat(64).putFloat(64);
			buffer.put((byte) 'r').put((byte) 0);
			buffer.putInt(i);
			buffer.put("\0\0\0\0".getBytes(StandardCharsets.ISO_8859_1));
			buffer.put((byte) 0);
			buffer.put(new byte[4]);
		}
		return new LittleEndianDataInputStream(new ByteArrayInputStream(buffer.array()));
	}

	@Test
	void anIntactFileReads() throws Exception {
		final War3MapW3r file = new War3MapW3r(stream(2, 2));
		assertEquals(2, file.getRegions().size());
	}

	/** Version 7 (the Reforged editor) has two more ints at the end of every region. */
	@Test
	void version7RegionsHaveTwoMoreInts() throws Exception {
		final ByteBuffer buffer = ByteBuffer.allocate(8 + (3 * 39)).order(ByteOrder.LITTLE_ENDIAN);
		buffer.putInt(7).putInt(3);
		for (int i = 0; i < 3; i++) {
			buffer.putFloat(-64).putFloat(-64).putFloat(64).putFloat(64);
			buffer.put((byte) 'r').put((byte) 0);
			buffer.putInt(i);
			buffer.put("\0\0\0\0".getBytes(StandardCharsets.ISO_8859_1));
			buffer.put((byte) 0);
			buffer.put(new byte[4]);
			buffer.putInt(1).putInt(0xFF0000FF);
		}
		final War3MapW3r file = new War3MapW3r(
				new LittleEndianDataInputStream(new ByteArrayInputStream(buffer.array())));
		assertEquals(3, file.getRegions().size());
		final java.io.ByteArrayOutputStream saved = new java.io.ByteArrayOutputStream();
		final com.google.common.io.LittleEndianDataOutputStream out = new com.google.common.io.LittleEndianDataOutputStream(
				saved);
		file.save(out);
		out.flush();
		org.junit.jupiter.api.Assertions.assertArrayEquals(buffer.array(), saved.toByteArray());
	}

	@Test
	void aCountBeyondTheFileKeepsTheRegionsThereAre() throws Exception {
		final War3MapW3r file = new War3MapW3r(stream(0x4B434546, 1));
		assertEquals(1, file.getRegions().size());
		assertTrue(file.getProblem().contains("in region 1,"), file.getProblem());
	}

	@Test
	void aNegativeCountIsNoRegions() throws Exception {
		final War3MapW3r file = new War3MapW3r(stream(-1, 0));
		assertTrue(file.getRegions().isEmpty());
		assertTrue(file.getProblem().contains("-1 regions"), file.getProblem());
	}
}
