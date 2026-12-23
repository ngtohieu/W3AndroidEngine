package com.hiveworkshop.rms.util;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

public class BinaryReader {
	ByteBuffer buffer;

	public BinaryReader(final ByteBuffer buffer) {
		buffer.order(ByteOrder.LITTLE_ENDIAN);
		buffer.position(0);

		this.buffer = buffer;
	}

	/** A count read from the data that asks for more bytes than are left: the data is cut or damaged. */
	public static final class CountBeyondEndException extends BufferUnderflowException {
		private final String message;

		CountBeyondEndException(final long count, final int elementBytes, final int offset, final int remaining) {
			this.message = "a count of " + count + " x " + elementBytes + " bytes at byte " + offset + ", but only "
					+ remaining + " bytes are left";
		}

		@Override
		public String getMessage() {
			return this.message;
		}
	}

	/**
	 * Reads an unsigned 32 bit count of items that each take at least elementBytes of the bytes after it.
	 *
	 * @throws CountBeyondEndException if the items cannot all be in the bytes that are left
	 */
	public int readCount(final int elementBytes) {
		final int offset = this.buffer.position();
		final long count = readUInt32();
		checkCount(count, elementBytes, offset);
		return (int) count;
	}

	private void checkCount(final long count, final int elementBytes, final int offset) {
		if ((count < 0) || ((count * elementBytes) > this.buffer.remaining())) {
			throw new CountBeyondEndException(count, elementBytes, offset, this.buffer.remaining());
		}
	}

	private int checkedCount(final int count, final int elementBytes) {
		checkCount(count, elementBytes, this.buffer.position());
		return count;
	}

	public int remaining() {
		return this.buffer.remaining();
	}

	public int position() {
		return this.buffer.position();
	}

	public void position(final int newPosition) {
		this.buffer.position(newPosition);
	}

	public void move(final int offset) {
		this.buffer.position(this.buffer.position() + offset);
	}

	public String read(final int count) {
		final StringBuilder value = new StringBuilder();
		boolean terminated = false;

		for (int i = 0; i < count; i++) {
			final byte b = this.buffer.get();

			// Like a C string, as the game reads these fixed size fields: models exported with leftover bytes behind
			// the terminator would otherwise get them appended to the name.
			if (b == 0) {
				terminated = true;
			}
			else if (!terminated) {
				value.append((char) (b & 0xFF));
			}
		}

		return decode(value);
	}

	/**
	 * The text of the bytes a model names something with, each given as one character: UTF-8, or left a character a byte
	 * when it is none (the code pages of older maps), so that the name of a file still has the bytes the archive has.
	 */
	public static String decode(final CharSequence bytes) {
		final String text = bytes.toString();
		for (int i = 0; i < text.length(); i++) {
			if (text.charAt(i) > 0x7F) {
				try {
					return StandardCharsets.UTF_8.newDecoder()
							.decode(ByteBuffer.wrap(text.getBytes(StandardCharsets.ISO_8859_1))).toString();
				}
				catch (final CharacterCodingException e) {
					return text;
				}
			}
		}
		return text;
	}

	public String readBytes(final int count) {
		final StringBuilder value = new StringBuilder();

		for (int i = 0; i < count; i++) {
			value.append((char) (this.buffer.get() & 0xFF));
		}

		return value.toString();
	}

	public String readUntilNull() {
		final StringBuilder value = new StringBuilder();
		byte b = this.buffer.get();

		while (b != 0) {
			value.append((char) (b & 0xFF));

			b = this.buffer.get();
		}

		return value.toString();
	}

	public byte readInt8() {
		return this.buffer.get();
	}

	public short readInt16() {
		return this.buffer.getShort();
	}

	public int readInt32() {
		return this.buffer.getInt();
	}

	public long readInt64() {
		return this.buffer.getLong();
	}

	public short readUInt8() {
		return (short) Byte.toUnsignedInt(this.buffer.get());
	}

	public int readUInt16() {
		return Short.toUnsignedInt(this.buffer.getShort());
	}

	public long readUInt32() {
		return Integer.toUnsignedLong(this.buffer.getInt());
	}

	public float readFloat32() {
		return this.buffer.getFloat();
	}

	public double readFloat64() {
		return this.buffer.getDouble();
	}

	public byte[] readInt8Array(final byte[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readInt8();
		}

		return out;
	}

	public byte[] readInt8Array(final int count) {
		return readInt8Array(new byte[checkedCount(count, 1)]);
	}

	public short[] readInt16Array(final short[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readInt16();
		}

		return out;
	}

	public short[] readInt16Array(final int count) {
		return readInt16Array(new short[checkedCount(count, 2)]);
	}

	public int[] readInt32Array(final int[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readInt32();
		}

		return out;
	}

	public int[] readInt32Array(final int count) {
		return readInt32Array(new int[checkedCount(count, 4)]);
	}

	public long[] readInt64Array(final long[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readInt64();
		}

		return out;
	}

	public long[] readInt64Array(final int count) {
		return readInt64Array(new long[checkedCount(count, 8)]);
	}

	public short[] readUInt8Array(final short[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readUInt8();
		}

		return out;
	}

	public short[] readUInt8Array(final int count) {
		return readUInt8Array(new short[checkedCount(count, 1)]);
	}

	public int[] readUInt16Array(final int[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readUInt16();
		}

		return out;
	}

	public int[] readUInt16Array(final int count) {
		return readUInt16Array(new int[checkedCount(count, 2)]);
	}

	/** Unsigned 16 bit values kept in their own width: the value is the short's bits, read back with & 0xFFFF. */
	public short[] readUInt16ShortArray(final int count) {
		final short[] out = new short[checkedCount(count, 2)];
		for (int i = 0; i < count; i++) {
			out[i] = this.buffer.getShort();
		}
		return out;
	}

	public long[] readUInt32Array(final long[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readUInt32();
		}

		return out;
	}

	public long[] readUInt32Array(final int count) {
		return readUInt32Array(new long[checkedCount(count, 4)]);
	}

	public float[] readFloat32Array(final float[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readFloat32();
		}

		return out;
	}

	public float[] readFloat32Array(final int count) {
		return readFloat32Array(new float[checkedCount(count, 4)]);
	}

	public double[] readFloat64Array(final double[] out) {
		for (int i = 0, l = out.length; i < l; i++) {
			out[i] = readFloat64();
		}

		return out;
	}

	public double[] readFloat64Array(final int count) {
		return readFloat64Array(new double[checkedCount(count, 8)]);
	}

	public int readTag() {
		return Integer.reverseBytes(readInt32());
	}
}
