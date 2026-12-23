package com.etheller.warsmash.parsers.w3x.w3e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

/** The size a terrain file gives is not trusted before the corners for it were read. */
class War3MapW3eDamagedTest {
	private static byte[] terrain(final String tag, final int columns, final int rows, final int storedCorners)
			throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			out.writeBytes(tag);
			out.writeInt(11);
			out.write('L');
			out.writeInt(0);
			out.writeInt(0);
			out.writeInt(0);
			out.writeInt(columns);
			out.writeInt(rows);
			out.writeFloat(0);
			out.writeFloat(0);
			for (int i = 0; i < storedCorners; i++) {
				out.writeShort(8192 + i);
				out.writeShort(8192);
				out.write(0);
				out.write(0);
				out.write(2);
			}
		}
		return bytes.toByteArray();
	}

	private static War3MapW3e read(final byte[] file) throws IOException {
		return new War3MapW3e(new LittleEndianDataInputStream(new ByteArrayInputStream(file)));
	}

	@Test
	void sizesTheFileDoesNotHoldAreRefusedWithoutReservingThem() throws IOException {
		final com.sun.management.ThreadMXBean memory = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final int[][] sizes = { { 50_000_000, 3 }, { 3, 50_000_000 }, { Integer.MAX_VALUE, Integer.MAX_VALUE } };
		for (final int[] size : sizes) {
			final byte[] file = terrain("W3E!", size[0], size[1], 9);
			final long before = memory.getThreadAllocatedBytes(Thread.currentThread().getId());
			assertThrows(IOException.class, () -> read(file), Arrays.toString(size));
			final long used = memory.getThreadAllocatedBytes(Thread.currentThread().getId()) - before;
			assertTrue(used < 1_000_000, Arrays.toString(size) + " took " + used + " bytes");
		}
	}

	@Test
	void aSizeBelowOneIsRefused() throws IOException {
		for (final int[] size : new int[][] { { -3, 3 }, { 3, -3 }, { 0, 3 }, { 3, 0 } }) {
			final byte[] file = terrain("W3E!", size[0], size[1], 9);
			assertThrows(IOException.class, () -> read(file), Arrays.toString(size));
		}
	}

	@Test
	void aFileOfAnotherKindIsRefused() throws IOException {
		final byte[] file = terrain("XXXX", 3, 3, 9);
		assertThrows(IOException.class, () -> read(file));
	}

	/** Longer than the first capacity both ways, so that both arrays have to grow. */
	@Test
	void longTerrainsAreReadWhole() throws IOException {
		for (final int[] size : new int[][] { { 2500, 2 }, { 2, 2500 }, { 1024, 1 }, { 1, 1025 } }) {
			final Corner[][] corners = read(terrain("W3E!", size[0], size[1], size[0] * size[1])).getCorners();
			assertEquals(size[1], corners.length);
			int i = 0;
			for (final Corner[] row : corners) {
				assertEquals(size[0], row.length);
				for (final Corner corner : row) {
					assertEquals(((short) (8192 + i++) - 8192) / 512f, corner.getGroundHeight(), 0.001f);
				}
			}
		}
	}

	/** A corner is a handful of bytes, and each read of the stream takes a lock. */
	@Test
	void aRowIsReadAtOnceAndItsCornersAreTheSame() throws IOException {
		final Random random = new Random(3);
		for (final int version : new int[] { 11, 12 }) {
			final int columns = 9;
			final int rows = 40;
			final byte[] stored = new byte[columns * rows * (version >= 12 ? 8 : 7)];
			random.nextBytes(stored);
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			bytes.write(terrain("W3E!", columns, rows, 0));
			bytes.write(stored);
			final byte[] file = bytes.toByteArray();
			file[4] = (byte) version;
			final int[] reads = new int[1];
			final Corner[][] corners = new War3MapW3e(new LittleEndianDataInputStream(new ByteArrayInputStream(file) {
				@Override
				public synchronized int read() {
					reads[0]++;
					return super.read();
				}

				@Override
				public synchronized int read(final byte[] into, final int start, final int length) {
					reads[0]++;
					return super.read(into, start, length);
				}
			})).getCorners();
			assertTrue(reads[0] < 150, "reads: " + reads[0]);

			final LittleEndianDataInputStream one = new LittleEndianDataInputStream(new ByteArrayInputStream(stored));
			for (final Corner[] row : corners) {
				for (final Corner corner : row) {
					final int height = one.readUnsignedShort();
					assertEquals(((short) height - 8192) / 512f, corner.getGroundHeight());
					final int water = one.readUnsignedShort();
					assertEquals(((water & 0x3FFF) - 8192) / 512f, corner.getWaterHeight());
					assertEquals((water & 0x4000) != 0, corner.getMapEdge() != 0);
					final int flags = version >= 12 ? one.readUnsignedShort() : one.readUnsignedByte();
					final int first = version >= 12 ? 0x40 : 0x10;
					assertEquals(flags & (first - 1), corner.getGroundTexture());
					assertEquals((flags & first) != 0, corner.isRamp());
					assertEquals((flags & (first << 1)) != 0, corner.getBlight() != 0);
					assertEquals((flags & (first << 2)) != 0, corner.getWater() != 0);
					assertEquals((flags & (first << 3)) != 0, corner.getBoundary() != 0);
					final int variation = one.readUnsignedByte();
					assertEquals(variation >> 5, corner.getCliffVariation());
					assertEquals(variation & 0x1F, corner.getGroundVariation());
					final int cliff = one.readUnsignedByte();
					assertEquals(cliff >> 4, corner.getCliffTexture());
					assertEquals(cliff & 0xF, corner.getLayerHeight());
				}
			}
		}
	}
}
