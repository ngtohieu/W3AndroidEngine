package com.etheller.warsmash.util;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Arrays;

import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

public class ParseUtils {
	public static final Charset UTF8 = Charset.forName("utf-8");

	public static long readUInt32(final LittleEndianDataInputStream stream) throws IOException {
		return stream.readInt() & 0xFFFFFFFFL;
	}

	public static int readUInt16(final LittleEndianDataInputStream stream) throws IOException {
		return stream.readShort() & 0xFFFF;
	}

	public static short readUInt8(final LittleEndianDataInputStream stream) throws IOException {
		return (short) (stream.readByte() & (short) 0xFF);
	}

	public static void readFloatArray(final LittleEndianDataInputStream stream, final float[] array)
			throws IOException {
		for (int i = 0; i < array.length; i++) {
			array[i] = stream.readFloat();
		}
	}

	public static float[] readFloatArray(final LittleEndianDataInputStream stream, final int length)
			throws IOException {
		float[] array = new float[firstCapacity(length)];
		for (int i = 0; i < length; i++) {
			if (i == array.length) {
				array = Arrays.copyOf(array, grownCapacity(array.length, length));
			}
			try {
				array[i] = stream.readFloat();
			}
			catch (final EOFException e) {
				throw countedEnd(i, length);
			}
		}
		return array;
	}

	public static void readUInt32Array(final LittleEndianDataInputStream stream, final long[] array)
			throws IOException {
		for (int i = 0; i < array.length; i++) {
			array[i] = readUInt32(stream);
		}
	}

	public static long[] readUInt32Array(final LittleEndianDataInputStream stream, final int length)
			throws IOException {
		long[] array = new long[firstCapacity(length)];
		for (int i = 0; i < length; i++) {
			if (i == array.length) {
				array = Arrays.copyOf(array, grownCapacity(array.length, length));
			}
			try {
				array[i] = readUInt32(stream);
			}
			catch (final EOFException e) {
				throw countedEnd(i, length);
			}
		}
		return array;
	}

	public static void readInt32Array(final LittleEndianDataInputStream stream, final int[] array) throws IOException {
		for (int i = 0; i < array.length; i++) {
			array[i] = stream.readInt();
		}
	}

	public static int[] readInt32Array(final LittleEndianDataInputStream stream, final int length)
			throws IOException {
		int[] array = new int[firstCapacity(length)];
		for (int i = 0; i < length; i++) {
			if (i == array.length) {
				array = Arrays.copyOf(array, grownCapacity(array.length, length));
			}
			try {
				array[i] = stream.readInt();
			}
			catch (final EOFException e) {
				throw countedEnd(i, length);
			}
		}
		return array;
	}

	public static void readUInt16Array(final LittleEndianDataInputStream stream, final int[] array) throws IOException {
		for (int i = 0; i < array.length; i++) {
			array[i] = readUInt16(stream);
		}
	}

	public static int[] readUInt16Array(final LittleEndianDataInputStream stream, final int length)
			throws IOException {
		int[] array = new int[firstCapacity(length)];
		for (int i = 0; i < length; i++) {
			if (i == array.length) {
				array = Arrays.copyOf(array, grownCapacity(array.length, length));
			}
			try {
				array[i] = readUInt16(stream);
			}
			catch (final EOFException e) {
				throw countedEnd(i, length);
			}
		}
		return array;
	}

	public static void readUInt8Array(final LittleEndianDataInputStream stream, final short[] array)
			throws IOException {
		for (int i = 0; i < array.length; i++) {
			array[i] = readUInt8(stream);
		}
	}

	public static short[] readUInt8Array(final LittleEndianDataInputStream stream, final int length)
			throws IOException {
		short[] array = new short[firstCapacity(length)];
		final byte[] bytes = new byte[Math.min(length, 8192)];
		int read = 0;
		while (read < length) {
			final int count = stream.read(bytes, 0, Math.min(bytes.length, length - read));
			if (count < 0) {
				throw countedEnd(read, length);
			}
			while ((read + count) > array.length) {
				array = Arrays.copyOf(array, grownCapacity(array.length, length));
			}
			for (int i = 0; i < count; i++) {
				array[read + i] = (short) (bytes[i] & 0xFF);
			}
			read += count;
		}
		return array;
	}

	// An array of a count the file gives grows as its values are read, so a damaged count ends at the end of the
	// file instead of reserving memory for it.
	private static final int FIRST_CAPACITY = 1024;

	public static int firstCapacity(final int length) throws IOException {
		if (length < 0) {
			throw new IOException("a negative count of values: " + length);
		}
		return Math.min(length, FIRST_CAPACITY);
	}

	public static int grownCapacity(final int capacity, final int length) {
		return (int) Math.min(length, capacity * 2L);
	}

	private static EOFException countedEnd(final int read, final int length) {
		return new EOFException("the file ends after " + read + " of " + length + " counted values");
	}

	public static War3ID readWar3ID(final LittleEndianDataInputStream stream) throws IOException {
		return new War3ID(Integer.reverseBytes(stream.readInt()));
	}

	public static void writeWar3ID(final LittleEndianDataOutputStream stream, final War3ID id) throws IOException {
		stream.writeInt(Integer.reverseBytes(id.getValue()));
	}

	public static void writeFloatArray(final LittleEndianDataOutputStream stream, final float[] array)
			throws IOException {
		for (int i = 0; i < array.length; i++) {
			stream.writeFloat(array[i]);
		}
	}

	public static void writeUInt32(final LittleEndianDataOutputStream stream, final long uInt) throws IOException {
		stream.writeInt((int) (uInt & 0xFFFFFFFF));
	}

	public static void writeUInt16(final LittleEndianDataOutputStream stream, final int uInt) throws IOException {
		stream.writeShort((short) (uInt & 0xFFFF));
	}

	public static void writeUInt8(final LittleEndianDataOutputStream stream, final short uInt) throws IOException {
		stream.writeByte((byte) (uInt & 0xFF));
	}

	public static void writeUInt32Array(final LittleEndianDataOutputStream stream, final long[] array)
			throws IOException {
		for (int i = 0; i < array.length; i++) {
			writeUInt32(stream, array[i]);
		}
	}

	public static void writeInt32Array(final LittleEndianDataOutputStream stream, final int[] array)
			throws IOException {
		for (int i = 0; i < array.length; i++) {
			stream.writeInt(array[i]);
		}
	}

	public static void writeUInt16Array(final LittleEndianDataOutputStream stream, final int[] array)
			throws IOException {
		for (int i = 0; i < array.length; i++) {
			writeUInt16(stream, array[i]);
		}
	}

	public static void writeUInt8Array(final LittleEndianDataOutputStream stream, final short[] array)
			throws IOException {
		for (int i = 0; i < array.length; i++) {
			writeUInt8(stream, array[i]);
		}
	}

	public static String readString(final LittleEndianDataInputStream stream, final byte[] recycleByteArray)
			throws IOException {
		stream.readFully(recycleByteArray);
		int i;
		for (i = 0; (i < recycleByteArray.length) && (recycleByteArray[i] != 0); i++) {
		}
		final String name = new String(recycleByteArray, 0, i, ParseUtils.UTF8);
		return name;
	}

	public static String readUntilNull(final LittleEndianDataInputStream stream) throws IOException {

		final ByteArrayOutputStream baos = new ByteArrayOutputStream();
		int c;
		while (((c = stream.read()) != 0) && (c != -1)) {
			baos.write(c);
		}
		return new String(baos.toByteArray(), ParseUtils.UTF8);
	}

	public static void writeWithNullTerminator(final LittleEndianDataOutputStream stream, final String name)
			throws IOException {
		final byte[] nameBytes = name.getBytes(ParseUtils.UTF8);
		stream.write(nameBytes);
		stream.write(0);
	}

	public static float[] newFlippedRGB(final float[] color) {
		return new float[] { color[2], color[1], color[0] };
	}
}
