package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.parsers.w3x.w3i.RandomUnitTable;
import com.google.common.io.LittleEndianDataInputStream;

/** A count of values that a damaged file gives ends at the end of the file instead of reserving memory for it. */
class ParseUtilsCountTest {
	private static LittleEndianDataInputStream ints(final int... values) {
		final ByteBuffer buffer = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
		for (final int value : values) {
			buffer.putInt(value);
		}
		return new LittleEndianDataInputStream(new ByteArrayInputStream(buffer.array()));
	}

	@Test
	void aCountWithinTheFileIsRead() throws Exception {
		final int[] values = new int[3000];
		for (int i = 0; i < values.length; i++) {
			values[i] = i * 7;
		}
		assertArrayEquals(values, ParseUtils.readInt32Array(ints(values), values.length));
	}

	@Test
	void aCountBeyondTheFileEndsAtItsEnd() {
		final EOFException error = assertThrows(EOFException.class,
				() -> ParseUtils.readInt32Array(ints(1, 2, 3), Integer.MAX_VALUE));
		assertTrue(error.getMessage().contains("after 3 of 2147483647"), error.getMessage());
		assertThrows(IOException.class, () -> ParseUtils.readUInt32Array(ints(1), -1));
	}

	/** War3MapW3i with a random unit table whose column count is 0xFFFFFFFF or huge. */
	@Test
	void aRandomUnitTableWithADamagedCountIsRefused() {
		final ByteBuffer buffer = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
		buffer.putInt(0).put((byte) 'T').put((byte) 0).putInt(0x7FFFFFFF).putInt(1).putInt(2);
		final RandomUnitTable table = new RandomUnitTable();
		assertThrows(IOException.class, () -> table
				.load(new MapFileInput("test", new ByteArrayInputStream(buffer.array(), 0, buffer.position()))));
		final ByteBuffer negative = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
		negative.putInt(0).put((byte) 'T').put((byte) 0).putInt(-1);
		assertThrows(IOException.class, () -> new RandomUnitTable().load(
				new MapFileInput("test", new ByteArrayInputStream(negative.array(), 0, negative.position()))));
	}
}
